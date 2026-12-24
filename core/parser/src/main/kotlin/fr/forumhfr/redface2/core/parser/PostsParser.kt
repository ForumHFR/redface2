package fr.forumhfr.redface2.core.parser

import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.parser.common.HfrDateParser
import fr.forumhfr.redface2.core.parser.common.HfrSelectors
import java.time.Instant
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Top-pager pagination of a `forum2.php` page. Shared by topic and MP-thread pages.
 */
data class PageInfo(
    val current: Int,
    val total: Int,
)

/**
 * Shared extraction of the post list + pagination from a HFR `forum2.php` page.
 *
 * A topic page and a private-message thread page (`cat=prive`) have the **identical** post
 * DOM (`table.messagetable` rows, the same toolbar, the same `Posté le …` date), so both
 * [TopicPageParser] and [fr.forumhfr.redface2.core.parser.messages.PrivateMessageThreadParser]
 * delegate the per-post and pagination work here instead of duplicating it. The page-level
 * differences (category id for a topic, subject + correspondent for an MP) stay in the
 * respective callers.
 *
 * Contract: [CryptlinkDecoder.materialize] must have already run on the [Document] — the
 * toolbar edit/quote links are recovered from their `md_*cryptlink` spans there, and
 * [parsePosts] relies on the materialized anchors.
 */
class PostsParser(
    private val postContentParser: PostContentParser = PostContentParser(),
    private val dateParser: HfrDateParser = HfrDateParser(),
) {
    fun parsePosts(
        document: Document,
    ): List<Post> {
        val quotePage = parseQuotePage(document)
        val postTables = document
            .select(HfrSelectors.POST_TABLE)
            .filter { postTable -> postTable.selectFirst(HfrSelectors.POST_ANCHOR) != null }

        return postTables.map { postTable ->
            parsePost(
                postTable = postTable,
                quotePage = quotePage,
            )
        }
    }

    private fun parsePost(
        postTable: Element,
        quotePage: QuotePage?,
    ): Post {
        val numreponse = postTable.selectFirst(HfrSelectors.POST_ANCHOR)
            ?.attr("name")
            ?.removePrefix("t")
            ?.toIntOrNull()
            ?: error("Post anchor not found")
        val content = postContentParser.parse(postTable.selectFirst(HfrSelectors.POST_CONTENT))
        // Phase 2D (#147) : the toolbar exposes an `<a href="…message.php?…
        // &numreponse=…">` only when HFR considers the post editable by the
        // current authenticated user (i.e. it is their own post and the
        // topic is not locked). We treat both flags as equivalent for now —
        // HFR does not distinguish « own but not editable » from « editable »
        // at the topic-page level. Quote (#146) uses `numrep` instead, so
        // these two scopes never collide. Compute once : a 40-post topic page
        // would otherwise re-run the Jsoup selector 80 times for the two
        // identical fields.
        val hasEditLink = parseHasEditLink(postTable)
        return Post(
            numreponse = numreponse,
            author = postTable.selectFirst(HfrSelectors.POST_AUTHOR)?.text()?.trim()
                ?: error("Post author not found"),
            date = dateParser.parsePostedAt(
                postTable.selectFirst(HfrSelectors.POST_TOOLBAR_LEFT)?.text().orEmpty(),
            ),
            content = content.ast,
            avatarUrl = postTable.selectFirst(HfrSelectors.POST_AVATAR)?.attr("src"),
            isEditable = hasEditLink,
            isOwnPost = hasEditLink,
            quotedAuthors = content.quotedAuthors,
            // #1055 — reserved legacy field: HFR exposes no proven stable global index here.
            postIndex = null,
            quoteRef = parseQuoteRef(postTable, numreponse, quotePage),
            profileId = parseProfileId(postTable),
            editedAt = parseEditedAt(postTable),
            citedCount = parseCitedCount(postTable),
            // #330 — parsed from the same content element as `content` (the signature span is a
            // descendant of `div[id^=para]`, stripped from the body but surfaced here).
            signature = content.signature,
            // #1112 — structural marker, scoped to THIS post table. The combined class selector is
            // token-based in Jsoup and deliberately requires both `messCase1` and `messageModo`.
            isModerationPost = postTable.selectFirst(HfrSelectors.POST_MODERATION_CELL) != null,
            msgIcon = parseMsgIcon(postTable),
        )
    }

    /**
     * #340 — HFR renders the message tone on the linked post-number icon. Icon 1 is the neutral
     * default and stays `null` in the domain so ordinary posts do not acquire presentation noise.
     * The selector deliberately follows the `href="#t…"` link and never relies on `alt=mood`:
     * advertisement rows also contain that alt text, without a post anchor.
     */
    private fun parseMsgIcon(postTable: Element): Int? =
        postTable.selectFirst(HfrSelectors.POST_MSG_ICON)
            ?.attr("src")
            ?.let { src -> MSG_ICON_REGEX.find(src)?.groupValues?.getOrNull(1)?.toIntOrNull() }
            ?.takeIf { it >= 2 }

    /**
     * #362 — last-edit timestamp from the post's `div.edited` trailer, or `null` when the
     * post was never edited. The lookup is **scoped to the current post's table** so the
     * `div.edited` of another post on the page can never bleed in. The trailer may carry
     * only the « Message cité N fois » citation link (cited-but-never-edited post) — the
     * date parser returns `null` for that text. Reading the live DOM here is safe even
     * though [PostContentParser] strips `div.edited` from the rendered content: it clones
     * the content element before its `remove()`, so the original document is not mutated.
     */
    private fun parseEditedAt(postTable: Element): Instant? =
        postTable.selectFirst(HfrSelectors.POST_EDITED)
            ?.text()
            ?.let(dateParser::parseEditedAtOrNull)

    /**
     * #863 — HFR's server-side citation counter, read from the SAME `div.edited` trailer as
     * [parseEditedAt] : « Message cité N fois » (a `quote_only=1` link on the web). It counts the
     * citations across the WHOLE topic — the authoritative value the page-scoped client scan could
     * never produce. `null` when the trailer is absent or only carries the edit line. Tolerates
     * NBSP between the words (HFR mixes `&nbsp;` and plain spaces in trailers).
     */
    private fun parseCitedCount(postTable: Element): Int? =
        postTable.selectFirst(HfrSelectors.POST_EDITED)
            ?.text()
            ?.let { trailer -> CITED_COUNT_REGEX.find(trailer)?.groupValues?.get(1)?.toIntOrNull() }

    /**
     * Phase 2D (#147) / #227 — returns `true` when the post's left toolbar exposes an
     * edit link, i.e. HFR considers the post editable by the current session (own post,
     * unlocked topic). HFR ships this link in **two URL shapes** depending on the render:
     * - legacy / `message.php` form: `…message.php?…&numreponse={N}…` (the quote link is at
     *   the same place but uses `numrep`, not `numreponse`).
     * - **pretty form (authenticated pages, observed live 2026-05-31):**
     *   `/hfr/<cat>/editer-<a>-<numreponse>-<page>.htm`.
     *
     * Both forms are obfuscated as `md_*cryptlink` spans and turned back into anchors by
     * [CryptlinkDecoder.materialize] (called by the caller) before this runs. The lookup
     * stays scoped to `POST_TOOLBAR_LEFT` so an inline `numreponse=`/`editer-` link a user
     * pasted in the post body never promotes the host post to editable.
     */
    private fun parseHasEditLink(postTable: Element): Boolean {
        val toolbar = postTable.selectFirst(HfrSelectors.POST_TOOLBAR_LEFT) ?: return false
        return toolbar.select("a[href]").any { anchor ->
            val href = anchor.attr("href")
            EDIT_PRETTY_REGEX.containsMatchIn(href) ||
                ("message.php" in href && EDIT_NUMREPONSE_REGEX.containsMatchIn(href))
        }
    }

    /**
     * Phase 2 finish (#208) — extracts the HFR numeric user id from the profile link
     * `<a href="/hfr/profil-{userId}.htm">` in the post's left toolbar. The profile
     * icon link is rendered adjacent to the timestamp and quote/edit links.
     *
     * Returns null when no such link is found (« Publicité » rows, anonymous reads, or
     * future HFR changes). The profile tap is hidden in that case — no magic default.
     */
    private fun parseProfileId(postTable: Element): Int? =
        postTable.selectFirst(HfrSelectors.POST_TOOLBAR_LEFT)
            ?.select("a[href*=/hfr/profil-]")
            ?.firstOrNull()
            ?.attr("href")
            ?.let { PROFILE_ID_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }

    // #146 / #297 — the materialized quote link in the left toolbar carries the page rank
    // as ref in the legacy URL or as the last component of the rewritten citer- path.
    // HFR uses rank 0 for the recap row. Post bodies can contain links to other posts.
    // All valid links of the preferred form must agree on the rank.
    private fun parseQuoteRef(postTable: Element, numreponse: Int, quotePage: QuotePage?): Int? {
        val toolbar = postTable.selectFirst(HfrSelectors.POST_TOOLBAR_LEFT) ?: return null
        val legacyRanks = toolbar.select("a[href*=numrep=]").mapNotNull { anchor ->
            QUOTE_REF_REGEX.find(anchor.attr("href"))?.groupValues?.get(1)?.toIntOrNull()
        }
        return if (legacyRanks.isNotEmpty()) {
            legacyRanks.distinct().singleOrNull()
        } else if (quotePage != null) {
            toolbar.select("a[href*=/citer-]")
                .mapNotNull { anchor -> parseRewrittenQuoteRef(anchor.attr("href"), numreponse, quotePage) }
                .distinct()
                .singleOrNull()
        } else {
            null
        }
    }

    private fun parseRewrittenQuoteRef(href: String, numreponse: Int, quotePage: QuotePage): Int? {
        val groups = REWRITTEN_QUOTE_REGEX.matchEntire(href)?.groups ?: return null
        return groups["rank"]?.value?.toIntOrNull()?.takeIf {
            groups["topic"]?.value?.toIntOrNull() == quotePage.topicId &&
                groups["post"]?.value?.toIntOrNull() == numreponse &&
                groups["page"]?.value?.toIntOrNull() == quotePage.page
        }
    }

    private data class QuotePage(val topicId: Int, val page: Int)

    private fun parseQuotePage(document: Document): QuotePage? {
        val pager = document.selectFirst(HfrSelectors.TOP_PAGER) ?: return null
        // The post input also carries the conversation id on private-message pages.
        val topicId = document.selectFirst(HfrSelectors.TOPIC_ID_INPUT)
            ?.attr("value")
            ?.toIntOrNull()
            ?.takeIf { it > 0 }
        // A single-page thread has a top pager row without a pagination block.
        val pagerLeft = pager.selectFirst(HfrSelectors.TOP_PAGER_LEFT)
        val page = if (pagerLeft == null) 1 else parseCurrentPage(pagerLeft)?.takeIf { it > 0 }
        return if (topicId != null && page != null) QuotePage(topicId, page) else null
    }

    fun parsePageInfo(document: Document): PageInfo {
        val pagerLeft = document.selectFirst(HfrSelectors.TOP_PAGER)
            ?.selectFirst(HfrSelectors.TOP_PAGER_LEFT)
        val current = parseCurrentPage(pagerLeft) ?: 1
        val linkedPages = pagerLeft
            ?.select(HfrSelectors.TOP_PAGER_LINK)
            ?.mapNotNull { it.text().trim().toIntOrNull() }
            .orEmpty()
        val total = maxOf(current, linkedPages.maxOrNull() ?: current)

        return PageInfo(current = current, total = total)
    }

    private fun parseCurrentPage(pagerLeft: Element?): Int? = pagerLeft
        ?.select(HfrSelectors.TOP_PAGER_CURRENT)
        ?.mapNotNull { it.text().trim().toIntOrNull() }
        ?.lastOrNull()

    private companion object {
        // #863 — « Message cité N fois » in the div.edited trailer. `[\s ]+` : Jsoup's
        // text() keeps HFR's non-breaking spaces, which are NOT matched by a plain space.
        val CITED_COUNT_REGEX: Regex = Regex("""Message[\s ]+cité[\s ]+(\d+)[\s ]+fois""")
        val QUOTE_REF_REGEX: Regex = Regex("""[?&]ref=(\d+)""")
        val REWRITTEN_QUOTE_REGEX: Regex = Regex(
            """(?i:https://forum\.hardware\.fr(?::443)?|http://forum\.hardware\.fr(?::80)?)?""" +
                """/hfr/[a-zA-Z0-9_-]+/citer-""" +
                """(?<topic>\d+)-(?<post>\d+)-(?<page>\d+)-(?<rank>\d+)\.htm(?:#formulaire)?""",
        )
        val EDIT_NUMREPONSE_REGEX: Regex = Regex("""[?&]numreponse=(\d+)""")
        // #227 — authenticated pages serve the toolbar edit link as a pretty URL
        // `/hfr/<cat>/editer-<a>-<numreponse>-<page>.htm` instead of `message.php?numreponse=…`.
        // `/editer-\d` is distinctive (does NOT match `/user/editprofil.php`). The link is
        // recovered from its `md_*cryptlink` span by CryptlinkDecoder.materialize() beforehand.
        val EDIT_PRETTY_REGEX: Regex = Regex("""/editer-\d""")
        // Matches `/hfr/profil-{userId}.htm` — the `\d+` captures the numeric user id.
        val PROFILE_ID_REGEX: Regex = Regex("""/hfr/profil-(\d+)\.htm""")
        val MSG_ICON_REGEX: Regex = Regex("""icon(\d+)\.gif""")
    }
}
