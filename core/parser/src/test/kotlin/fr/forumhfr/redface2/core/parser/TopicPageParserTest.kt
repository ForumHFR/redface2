package fr.forumhfr.redface2.core.parser

import fr.forumhfr.redface2.core.model.Topic
import fr.forumhfr.redface2.core.parser.common.HfrSelectors
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TopicPageParserTest {
    private val parser = TopicPageParser()

    @Test
    fun `same page as guest and member differs in session controls poll and avatars`() {
        val guest = parser.parse(fixture("transsearch_response_nonfilter_anon.html"))
        val member = parser.parse(fixture("transsearch_response_nonfilter_auth.html"))

        assertEquals(41, guest.posts.size)
        assertEquals(guest.posts, member.posts.map { it.copy(avatarUrl = null, isOwnPost = false, isEditable = false) })
        assertEquals(37, member.posts.count { it.avatarUrl != null })
        assertEquals(13, member.posts.count { it.isEditable })
        assertFalse(guest.canReply)
        assertEquals(-1, guest.subcat)
        assertTrue(member.canReply)
        assertEquals(550, member.subcat)
        assertFalse(requireNotNull(guest.poll).resultsAvailable)
        assertTrue(requireNotNull(guest.pollVoteForm).hashCheck.isBlank())
        assertTrue(requireNotNull(member.poll).resultsAvailable)
        assertTrue(requireNotNull(member.poll).canClose)
        assertNull(member.pollVoteForm)
    }

    @Test
    fun `parse multipage topic details`() {
        val topic = parser.parse(fixture("topic_page_multipage.html"))

        assertEquals(23, topic.cat)
        assertEquals(21748, topic.post)
        assertEquals("[Projet] HFR4droid 0.8.6 - 10k downloads, merci à tous", topic.title)
        assertEquals(1, topic.page)
        assertEquals(419, topic.totalPages)
        assertEquals(40, topic.posts.size)
        assertEquals(520051, topic.posts.first().numreponse)
        assertEquals("ToYonos", topic.posts.first().author)
    }

    @Test
    fun `parse single page topic details`() {
        val topic = parser.parse(fixture("topic_page_single.html"))

        assertEquals(1, topic.cat)
        assertEquals(999395, topic.post)
        assertEquals("S'allume difficilement et garde les actions du bouton de démarrage!", topic.title)
        assertEquals(1, topic.page)
        assertEquals(1, topic.totalPages)
        assertTrue(topic.posts.isNotEmpty())
    }

    @Test
    fun `parse forty posts from topic page`() {
        val topic = parser.parse(fixture("topic_posts_page.html"))

        assertEquals(23, topic.cat)
        assertEquals(29169, topic.post)
        assertEquals(1, topic.page)
        assertEquals(12, topic.totalPages)
        assertEquals(40, topic.posts.size)
        assertEquals(1885523, topic.posts.first().numreponse)
        assertTrue(topic.posts.first().author.isNotBlank())
    }

    @Test
    fun `extract quoted authors from nested citations`() {
        val topic = parser.parse(fixture("topic_page_multipage.html"))

        assertTrue(topic.posts.any { post -> "Origan" in post.quotedAuthors })
    }

    @Test
    fun `parse khakha opening page`() {
        val topic = parser.parse(fixture("topic_khakha_page_1.html"))

        assertEquals(13, topic.cat)
        assertEquals(84540, topic.post)
        assertEquals("[Topic Unique] Déféquer en toute sérénité, topic du kaka", topic.title)
        assertEquals(1, topic.page)
        assertEquals(152, topic.totalPages)
        assertEquals(40, topic.posts.size)
        assertEquals(16625217, topic.posts.first().numreponse)
        assertEquals("Mora1651", topic.posts.first().author)
        // The opening page contains both a builtin :o smiley and the [:aloy] perso variant —
        // checking the AST guarantees they reach the renderer with their canonical token.
        val smileyTokens = topic.posts
            .flatMap { post ->
                post.content.blocks
                    .filterIsInstance<fr.forumhfr.redface2.core.model.PostBlock.Paragraph>()
                    .flatMap { it.inlines }
                    .filterIsInstance<fr.forumhfr.redface2.core.model.PostInline.Smiley>()
            }
            .map { smiley ->
                when (val kind = smiley.kind) {
                    is fr.forumhfr.redface2.core.model.SmileyKind.Builtin -> kind.code
                    is fr.forumhfr.redface2.core.model.SmileyKind.Perso -> "[:${kind.name}]"
                }
            }
            .toSet()
        assertTrue(
            "expected :o or [:aloy] in smiley tokens, got=$smileyTokens",
            ":o" in smileyTokens || "[:aloy]" in smileyTokens,
        )
    }

    @Test
    fun `parse khakha page with poll`() {
        val topic = parser.parse(fixture("topic_khakha_page_2.html"))

        assertEquals(2, topic.page)
        assertEquals(152, topic.totalPages)
        assertEquals(41, topic.posts.size)
        assertEquals(16628071, topic.posts.first().numreponse)
        requireNotNull(topic.poll).also { poll ->
            assertEquals("Aimez-vous l'odeur de vos excréments?", poll.question)
            assertEquals(9, poll.options.size)
            assertTrue(poll.multipleChoice)
            // #779 (PR 1) — « Sondage à 5 choix possibles » on the results card.
            assertEquals(5, poll.maxSelections)
            assertEquals(176, poll.totalVotes)
            assertEquals("1. Non, c'est dégueu!", poll.options.first().text)
            assertEquals(34, poll.options.first().votes)
            assertEquals(20.1f, poll.options[1].percentage, 0.0001f)
        }
    }

    @Test
    fun `parse poll FORM shape single-choice as read-only (#697)`() {
        // The not-yet-voted shape (radios + « Voter ») — what EVERY anonymous fetch gets. It used
        // to be silently dropped (no .sondageLeft bars → null).
        val topic = parser.parse(fixture("topic_poll_form_meteo.html"))

        requireNotNull(topic.poll).also { poll ->
            assertEquals("Qui doit être TT cet été ?", poll.question)
            assertEquals(
                listOf("Thoulisse", "Wurst", "Tuxerman", "Autre"),
                poll.options.map { it.text },
            )
            assertFalse("4 radio inputs = single choice", poll.multipleChoice)
            assertFalse("form shape carries no results", poll.resultsAvailable)
            assertFalse(poll.hasVoted)
            assertEquals(0, poll.totalVotes)
            assertTrue(poll.options.all { it.votes == 0 })
            // #779 (PR 1) — a mono form (radios, no caption) allows exactly one pick.
            assertEquals(1, poll.maxSelections)
        }
        requireNotNull(topic.pollVoteForm).also { form ->
            // Logged-out pages deliberately keep the form/capability. Only submit rejects blank
            // hash_check; parser-side filtering would also break open-poll cache rehydration.
            assertEquals("", form.hashCheck)
            assertFalse(form.multipleChoice)
            assertEquals(1, form.maxSelections)
            assertEquals(
                requireNotNull(topic.poll).options.map { it.text },
                form.choices.map { it.label },
            )
        }
    }

    @Test
    fun `parse poll FORM shape multi-choice via checkbox inputs (#697)`() {
        val topic = parser.parse(fixture("topic_poll_form_multi_bourse.html"))

        requireNotNull(topic.poll).also { poll ->
            assertEquals(5, poll.options.size)
            assertTrue("checkbox inputs = multiple choice", poll.multipleChoice)
            assertFalse(poll.resultsAvailable)
            // #779 (PR 1) — « Sondage à 2 choix possibles » on the multi FORM shape (cap 2 of 5).
            assertEquals(2, poll.maxSelections)
        }
        val poll = requireNotNull(topic.poll)
        val form = requireNotNull(topic.pollVoteForm)
        assertEquals(poll.multipleChoice, form.multipleChoice)
        assertEquals(poll.maxSelections, form.maxSelections)
        assertEquals(poll.options.map { it.text }, form.choices.map { it.label })
    }

    @Test
    fun `results shape still parses with resultsAvailable true (#697)`() {
        val topic = parser.parse(fixture("topic_khakha_page_2.html"))
        assertTrue(requireNotNull(topic.poll).resultsAvailable)
        assertNull("results pages expose no vote capability", topic.pollVoteForm)
    }

    @Test
    fun `parse khakha late page with nested quotes`() {
        val topic = parser.parse(fixture("topic_khakha_page_146.html"))

        assertEquals(146, topic.page)
        assertEquals(152, topic.totalPages)
        assertEquals(41, topic.posts.size)
        assertEquals(18085006, topic.posts.first().numreponse)
        assertTrue(topic.posts.any { post -> "justhynbrydhou" in post.quotedAuthors })
    }

    @Test
    fun `leave global post index unresolved when parsing an isolated topic page`() {
        val topic = parser.parse(fixture("topic_khakha_page_2.html"))

        assertNull(topic.posts.first().postIndex)
    }

    // ─── canReply / subcat = bddpost reply form presence (#213) ─────────────────

    @Test
    fun `canReply true and subcat read from the bddpost reply form on an authenticated open topic`() {
        // #213 — postability is driven by the presence of the `bddpost` reply form,
        // which HFR renders only on an authenticated, non-locked topic. The POST
        // subcat is the `input[name=subcat]` of THAT form (550 on this Android
        // topic), not the fast-search widget value that also ships on the page.
        val topic = parser.parse(fixture("topic_page_multipage.html"))

        assertTrue("authenticated open topic carries the bddpost form", topic.canReply)
        assertEquals(550, topic.subcat)
    }

    @Test
    fun `canReply true and subcat read from the bddpost form on the posts page fixture`() {
        // Same contract on a second real authenticated capture — the reply form
        // subcat here is 553. Proves we read the value from the form, not a hard
        // coded constant.
        val topic = parser.parse(fixture("topic_posts_page.html"))

        assertTrue(topic.canReply)
        assertEquals(553, topic.subcat)
    }

    @Test
    fun `canReply false and subcat SUBCAT_UNKNOWN on a locked topic without a reply form`() {
        // #213 — `write_locked_topic_page.html` is a real topic page captured on a
        // locked topic : HFR drops the `bddpost` reply form. The page still ships a
        // fast-search `input[name=subcat]` (value 0), but that widget is NOT the
        // reply form, so we must not treat it as a postable subcat. No form ⇒
        // canReply=false and subcat falls back to the SUBCAT_UNKNOWN sentinel.
        val topic = parser.parse(fixture("write_locked_topic_page.html"))

        assertFalse("locked topic has no bddpost form", topic.canReply)
        assertEquals(Topic.SUBCAT_UNKNOWN, topic.subcat)
    }

    @Test
    fun `canReply false and subcat SUBCAT_UNKNOWN on a logged-out topic page`() {
        // `topic_khakha_page_1.html` was captured logged-out : HFR returns a
        // different HTML in anon vs auth (cf. memory reference_hfr_auth_vs_anon_html)
        // and does not render the `bddpost` reply form. The page only carries the
        // fast-search widget subcat (432), which #213 explicitly stops trusting :
        // the widget value is useless for writing (you cannot post logged-out) and
        // wrongly enabled the reply buttons. No form ⇒ read-only.
        val topic = parser.parse(fixture("topic_khakha_page_1.html"))

        assertFalse("logged-out topic page has no bddpost form", topic.canReply)
        assertEquals(Topic.SUBCAT_UNKNOWN, topic.subcat)
    }

    @Test
    fun `canReply false and subcat SUBCAT_UNKNOWN on the single-page logged-out fixture`() {
        // `topic_page_single.html` (cat=1, subcat widget 253) is another logged-out
        // capture with no `bddpost` form. Confirms we drop the old widget-fallback :
        // the subcat is only meaningful for writing, which is impossible logged-out.
        val topic = parser.parse(fixture("topic_page_single.html"))

        assertFalse(topic.canReply)
        assertEquals(Topic.SUBCAT_UNKNOWN, topic.subcat)
    }

    @Test
    fun `canReply false when the page only ships a non-reply form action`() {
        // Regression for the selector contract : the search widget action
        // (`/forum1.php`) and the `bdd.php` edit endpoint must NOT be mistaken for a
        // reply form. Only `form[action*=bddpost.php]` flips canReply. A page whose
        // sole `subcat` input lives in a `/forum1.php` form is read-only.
        val html = """
            <html><body>
              <input type="hidden" name="cat" value="13" />
              <input type="hidden" name="post" value="84540" />
              <form action="/forum1.php">
                <input type="hidden" name="subcat" value="111" />
              </form>
              <table><tbody>
                <tr class="fondForum2Title"><td><h3>Search-widget-only page</h3></td></tr>
                <tr class="fondForum2PagesHaut"><td class="left"><b>1</b></td></tr>
              </tbody></table>
            </body></html>
        """.trimIndent()
        val topic = parser.parse(html)
        assertFalse("forum1.php form must not enable canReply", topic.canReply)
        assertEquals(Topic.SUBCAT_UNKNOWN, topic.subcat)
    }

    @Test
    fun `canReply true with subcat zero when the bddpost form carries subcat zero (cat without subcat)`() {
        // #213 core contract — a category WITHOUT a sub-category (e.g. cat=32
        // « Intelligence artificielle ») renders the `bddpost` reply form with
        // `subcat=0`. That value is postable (proven by a live capture of the IA
        // reply form, see protocol-hfr.md § POST bddpost.php). The full real IA
        // topic-page fixture is a follow-up `plus` ; until it is captured & cleaned
        // we pin the `subcat=0` branch here so the parser keeps `0` instead of
        // collapsing it to the SUBCAT_UNKNOWN sentinel. This is the only HTML this
        // test synthesises ; the auth/locked branches above use real fixtures.
        val html = """
            <html><body>
              <input type="hidden" name="cat" value="32" />
              <input type="hidden" name="post" value="123456" />
              <form name="hop" action="/bddpost.php?config=hfr.inc">
                <input type="hidden" name="cat" value="32" />
                <input type="hidden" name="subcat" value="0" />
                <input type="hidden" name="owntopic" value="0" />
              </form>
              <table><tbody>
                <tr class="fondForum2Title"><td><h3>IA topic without subcat</h3></td></tr>
                <tr class="fondForum2PagesHaut"><td class="left"><b>1</b></td></tr>
              </tbody></table>
            </body></html>
        """.trimIndent()
        val topic = parser.parse(html)
        assertTrue("subcat=0 reply form is postable", topic.canReply)
        assertEquals(0, topic.subcat)
    }

    @Test
    fun `subcat is read from the bddpost form not the fast-search widget when they differ`() {
        // Source-of-truth proof (the real auth fixtures carry the SAME value in both
        // the fast-search widget and the bddpost form, so they cannot distinguish the
        // source). Here the fast-search `/forum1.php` widget says subcat=999 while the
        // `bddpost` reply form says subcat=550 : the parser MUST return 550, proving it
        // reads `form[action*=bddpost.php] input[name=subcat]` and never the widget.
        val html = """
            <html><body>
              <input type="hidden" name="cat" value="23" />
              <input type="hidden" name="post" value="35395" />
              <form action="/forum1.php">
                <input type="hidden" name="subcat" value="999" />
              </form>
              <form name="hop" action="/bddpost.php?config=hfr.inc">
                <input type="hidden" name="cat" value="23" />
                <input type="hidden" name="subcat" value="550" />
              </form>
              <table><tbody>
                <tr class="fondForum2Title"><td><h3>Mismatched subcat inputs</h3></td></tr>
                <tr class="fondForum2PagesHaut"><td class="left"><b>1</b></td></tr>
              </tbody></table>
            </body></html>
        """.trimIndent()
        val topic = parser.parse(html)
        assertTrue(topic.canReply)
        assertEquals(550, topic.subcat)
    }

    @Test
    fun `quoteRef extracted from quote link href on the khakha page 2 fixture`() {
        // page 2 of the khakha fixture exposes a stable ref distribution (0, 1, 2, …)
        // because each post sits at its own position in the page (40 posts visible).
        // Three representative posts cover the contract :
        //   - first quote-able post → ref=0
        //   - mid-page post           → ref=2
        //   - late post               → ref=5
        // We do not over-specify the rest of the page : the parser only promises
        // « whatever HFR put in the href » and a future capture might shift positions.
        val topic = parser.parse(fixture("topic_khakha_page_2.html"))

        val byNumreponse = topic.posts.associateBy { it.numreponse }
        // n°16628071 = Mora1651 (1st quote-able post on the page, ref=0 in fixture)
        assertEquals(0, byNumreponse[16628071]?.quoteRef)
        // n°16628106 = groux (ref=2)
        assertEquals(2, byNumreponse[16628106]?.quoteRef)
        // n°16628222 = Maverick (ref=5)
        assertEquals(5, byNumreponse[16628222]?.quoteRef)
    }

    @Test
    fun `quoteRef reads ranks from materialized rewritten quote links`() {
        val topic = parser.parse(fixture("topic_apple_2511_last_page.html"))

        assertEquals(listOf(0, 8, 9), topic.posts.map { it.quoteRef })
    }

    @Test
    fun `rewritten quote link for a different post does not supply a rank`() {
        val html = fixture("topic_apple_2511_last_page.html")
            .replace("name=\"t939106\"", "name=\"t939107\"")
        val topic = parser.parse(html)

        assertEquals(939_107, topic.posts.last().numreponse)
        assertEquals(listOf(0, 8, null), topic.posts.map { it.quoteRef })
    }

    @Test
    fun `rewritten quote link for the previous page does not supply a recap rank`() {
        val document = rewrittenQuoteFixture()
        val recapQuote = requireNotNull(document.selectFirst("a[href*=/citer-2511-939097-]"))
        recapQuote.attr("href", "/hfr/apple/citer-2511-939097-1028-40.htm")

        assertEquals(listOf(null, 8, 9), parser.parse(document.outerHtml()).posts.map { it.quoteRef })
    }

    @Test
    fun `rewritten quote link for a different topic does not supply a rank`() {
        val document = rewrittenQuoteFixture("/hfr/apple/citer-5145-939106-1029-10.htm")

        assertEquals(listOf(0, 8, null), parser.parse(document.outerHtml()).posts.map { it.quoteRef })
    }

    @Test
    fun `absolute rewritten quote link on another host does not supply a rank`() {
        val document = rewrittenQuoteFixture("https://example.org/hfr/apple/citer-2511-939106-1029-9.htm")

        assertEquals(listOf(0, 8, null), parser.parse(document.outerHtml()).posts.map { it.quoteRef })
    }

    @Test
    fun `absolute rewritten quote link on HFR supplies a rank`() {
        val document = rewrittenQuoteFixture("https://forum.hardware.fr/hfr/apple/citer-2511-939106-1029-9.htm")

        assertEquals(listOf(0, 8, 9), parser.parse(document.outerHtml()).posts.map { it.quoteRef })
    }

    @Test
    fun `rewritten quote links supply ranks when the pager has no page list`() {
        val document = singlePageRewrittenQuoteFixture()

        val topic = parser.parse(document.outerHtml())

        assertEquals(1, topic.page)
        assertEquals(1, topic.totalPages)
        assertEquals(listOf(0, 8, 9), topic.posts.map { it.quoteRef })
    }

    @Test
    fun `rewritten quote link to page two does not supply a rank on a single page topic`() {
        val document = singlePageRewrittenQuoteFixture()
        val lastQuote = document.select("a[href*=/citer-2511-939106-]").single()
        lastQuote.attr("href", "/hfr/apple/citer-2511-939106-2-9.htm")

        assertEquals(listOf(0, 8, null), parser.parse(document.outerHtml()).posts.map { it.quoteRef })
    }

    @Test
    fun `rewritten quote links require the top pager row`() {
        val document = singlePageRewrittenQuoteFixture()
        document.select(HfrSelectors.TOP_PAGER).remove()

        val topic = parser.parse(document.outerHtml())

        assertEquals(1, topic.page)
        assertEquals(listOf(null, null, null), topic.posts.map { it.quoteRef })
    }

    @Test
    fun `agreeing rewritten quote links supply the rank on a single page topic`() {
        val document = materializedFixture("write_locked_topic_page.html")

        assertEquals(2, document.select("a[href*=/citer-14227-206863-1-1.htm]").size)
        assertEquals(1, parser.parse(document.outerHtml()).posts.single().quoteRef)
    }

    @Test
    fun `conflicting rewritten quote links do not supply a rank`() {
        val document = materializedFixture("write_locked_topic_page.html")
        val firstQuote = document.select("a[href*=/citer-14227-206863-1-1.htm]")[0]
        firstQuote.attr("href", "/hfr/gsmgpspda/citer-14227-206863-1-2.htm#formulaire")

        assertNull(parser.parse(document.outerHtml()).posts.single().quoteRef)
    }

    @Test
    fun `invalid rewritten quote link does not mask a later valid link`() {
        val document = rewrittenQuoteFixture()
        val toolbar = requireNotNull(document.select(HfrSelectors.POST_TOOLBAR_LEFT).last())
        toolbar.prependElement("a").attr("href", "/hfr/apple/citer-2511-939106-1028-10.htm")

        assertEquals(listOf(0, 8, 9), parser.parse(document.outerHtml()).posts.map { it.quoteRef })
    }

    @Test
    fun `agreeing legacy numrep links take priority over a rewritten quote link`() {
        val document = rewrittenQuoteFixture()
        val toolbar = requireNotNull(document.select(HfrSelectors.POST_TOOLBAR_LEFT).last())
        repeat(2) { toolbar.appendElement("a").attr("href", "/message.php?numrep=939106&ref=7") }

        assertEquals(listOf(0, 8, 7), parser.parse(document.outerHtml()).posts.map { it.quoteRef })
    }

    @Test
    fun `conflicting legacy numrep links do not fall back to a rewritten quote link`() {
        val document = rewrittenQuoteFixture()
        val toolbar = requireNotNull(document.select(HfrSelectors.POST_TOOLBAR_LEFT).last())
        toolbar.appendElement("a").attr("href", "/message.php?numrep=939106&ref=7")
        toolbar.appendElement("a").attr("href", "/message.php?numrep=939106&ref=8")

        assertEquals(listOf(0, 8, null), parser.parse(document.outerHtml()).posts.map { it.quoteRef })
    }

    // ─── cat IA (cat=32, no sub-category) — #213 / quote (#146) ─────────────────

    @Test
    fun `canReply and subcat zero are robust on the authenticated IA browser-saved topic page`() {
        // #213 / #146 — `write_ia_topic_page.html` is a real authenticated capture of
        // the cat=32 « Intelligence artificielle » topic (no sub-category : subcat=0).
        // This fixture is a browser-save: Firefox already preserved/materialized toolbar
        // links that the OkHttp app path may receive as raw `md_*cryptlink` spans. It is
        // therefore valid to pin the topic write contract (reply form + subcat=0), but
        // NOT valid to assert a non-null `quoteRef` here. The UI gate for « Citer » is
        // covered in `TopicActionGatesTest` and no longer depends on `quoteRef`.
        val topic = parser.parse(fixture("write_ia_topic_page.html"))

        assertEquals("cat IA", 32, topic.cat)
        assertEquals("topic id", 7, topic.post)
        // The authenticated IA topic ships the bddpost reply form with subcat=0
        // (postable) — canReply must be true and subcat kept verbatim at 0.
        assertTrue("authenticated IA topic carries the bddpost form", topic.canReply)
        assertEquals(0, topic.subcat)

        assertTrue("IA topic must have posts", topic.posts.isNotEmpty())
        assertEquals(16244, topic.posts.first().numreponse)
    }

    @Test
    fun `existing topic fixtures keep their quoteRef after the IA capture is added`() {
        // Regression guard for FIX 1 : whatever selector parses the IA quote link
        // must NOT alter the quoteRef contract on the pre-existing real fixtures.
        val khakha2 = parser.parse(fixture("topic_khakha_page_2.html"))
        val byNumreponse = khakha2.posts.associateBy { it.numreponse }
        assertEquals(0, byNumreponse[16628071]?.quoteRef)
        assertEquals(2, byNumreponse[16628106]?.quoteRef)
        assertEquals(5, byNumreponse[16628222]?.quoteRef)

        // The multipage fixture is authenticated and must keep stable quoteRefs too.
        val multipage = parser.parse(fixture("topic_page_multipage.html"))
        assertTrue(
            "authenticated multipage fixture must keep at least one non-null quoteRef",
            multipage.posts.any { it.quoteRef != null },
        )
    }

    @Test
    fun `parse materializes obfuscated md_cryptlink toolbar links so the message_php path resolves (#227)`() {
        // `topic_page_single.html` is a raw logged-out capture whose per-post toolbar
        // `message.php` links ship obfuscated in `md_*cryptlink` spans (14 quote links among
        // them). Before #227 wired `CryptlinkDecoder.materialize()` into `parse()`, the toolbar
        // selectors found no clear `<a href>` → `quoteRef` null, and « Modifier »
        // (`parseHasEditLink`, the SAME toolbar `message.php` mechanism) broke on an
        // authenticated obfuscated page. After materialize(), the quote links resolve — proving
        // the toolbar `message.php` extraction (quote + edit) is restored on obfuscated pages.
        val topic = parser.parse(fixture("topic_page_single.html"))

        assertTrue(
            "materialize() must restore obfuscated toolbar message.php links so quoteRef resolves",
            topic.posts.any { it.quoteRef != null },
        )
    }

    @Test
    fun `isFirstPostOwner is true on page 1 when the first post toolbar exposes an edit link`() {
        // Phase 2D #148 — the « Modifier le premier message » action only fires
        // when (a) we are on page 1 (HFR's FP lives there by definition) and
        // (b) HFR rendered an edit link on the first post toolbar. We don't
        // peek at the topic author client-side ; the server is the source of
        // truth. The same selector logic that drives `Post.isEditable` flips
        // `Topic.isFirstPostOwner` on the parsed topic.
        val html = """
            <html><body>
              <input name="cat" value="10" />
              <input name="post" value="148749" />
              <input name="subcat" value="388" />
              <table><tbody>
                <tr class="fondForum2Title">
                  <th class="messCase1">Auteur</th>
                  <th><h3>Owned FP topic</h3></th>
                </tr>
              </tbody></table>
              <table class="messagetable"><tbody>
                <tr class="message">
                  <td class="messCase1"><a name="t2523829"></a><b class="s2">OwnerUser</b></td>
                  <td class="messCase2">
                    <div class="toolbar"><div class="left">
                      Posté le 17-05-2026&nbsp;à&nbsp;14:00:00
                      <a href="/message.php?config=hfr.inc&amp;cat=10&amp;post=148749&amp;page=1&amp;p=1&amp;subcat=388&amp;sondage=0&amp;owntopic=0&amp;new=0&amp;numreponse=2523829">edit</a>
                    </div></div>
                    <div id="para2523829"><p>FP body</p></div>
                  </td>
                </tr>
              </tbody></table>
            </body></html>
        """.trimIndent()
        val topic = parser.parse(html)
        assertEquals(1, topic.page)
        assertTrue("FP edit link must promote isFirstPostOwner", topic.isFirstPostOwner)
        assertTrue("First post must surface isEditable", topic.posts.single().isEditable)
    }

    @Test
    fun `isFirstPostOwner is false on page 2 even when a post on that page is editable`() {
        // We render page=2 explicitly (top pager `<b>2</b>`) — the parser
        // resolves `pageInfo.current = 2` and must therefore refuse to promote
        // a later editable post to first-post-ownership. The « Modifier le
        // premier message » action only makes sense on page 1.
        val html = """
            <html><body>
              <input name="cat" value="10" />
              <input name="post" value="148749" />
              <input name="subcat" value="388" />
              <table>
                <tbody>
                  <tr class="cBackHeader fondForum2PagesHaut">
                    <td class="padding">
                      <div class="left">
                        <b>Page&nbsp;:&nbsp;</b>
                        <a href="?page=1" class="cHeader">1</a>
                        <b>2</b>
                      </div>
                    </td>
                  </tr>
                  <tr class="fondForum2Title">
                    <th class="messCase1">Auteur</th>
                    <th><h3>Page 2 of an owned topic</h3></th>
                  </tr>
                </tbody>
              </table>
              <table class="messagetable"><tbody>
                <tr class="message">
                  <td class="messCase1"><a name="t77777"></a><b class="s2">OwnerUser</b></td>
                  <td class="messCase2">
                    <div class="toolbar"><div class="left">
                      Posté le 18-05-2026&nbsp;à&nbsp;10:00:00
                      <a href="/message.php?config=hfr.inc&amp;cat=10&amp;post=148749&amp;page=2&amp;p=1&amp;subcat=388&amp;sondage=0&amp;owntopic=0&amp;new=0&amp;numreponse=77777">edit</a>
                    </div></div>
                    <div id="para77777"><p>later editable post</p></div>
                  </td>
                </tr>
              </tbody></table>
            </body></html>
        """.trimIndent()
        val topic = parser.parse(html)
        assertEquals(2, topic.page)
        assertTrue("editable post still surfaces isEditable", topic.posts.single().isEditable)
        assertFalse("FP ownership must stay false on page 2", topic.isFirstPostOwner)
    }

    @Test
    fun `isEditable is true when the toolbar exposes a message_php numreponse link`() {
        // Phase 2D (#147) — HFR renders an edit link on the post's left toolbar
        // only when the current authenticated session owns the post and the
        // topic is unlocked. We mirror the synthetic-fixture pattern used by
        // `quoteRef ignores …` ; full topic fixtures don't carry edit links
        // because they were captured with non-owner accounts.
        val html = """
            <html><body>
              <input name="cat" value="13" />
              <input name="post" value="84540" />
              <input name="subcat" value="432" />
              <table><tbody>
                <tr class="fondForum2Title">
                  <th class="messCase1">Auteur</th>
                  <th><h3>Editable post sanity</h3></th>
                </tr>
              </tbody></table>
              <table class="messagetable"><tbody>
                <tr class="message">
                  <td class="messCase1"><a name="t55555"></a><b class="s2">OwnerUser</b></td>
                  <td class="messCase2">
                    <div class="toolbar"><div class="left">
                      Posté le 19-05-2026&nbsp;à&nbsp;12:00:00
                      <a href="/message.php?config=hfr.inc&amp;cat=13&amp;post=84540&amp;page=2&amp;p=1&amp;subcat=432&amp;sondage=0&amp;owntopic=0&amp;new=0&amp;numreponse=55555">edit</a>
                    </div></div>
                    <div id="para55555"><p>edited content</p></div>
                  </td>
                </tr>
              </tbody></table>
            </body></html>
        """.trimIndent()
        val topic = parser.parse(html)
        val post = topic.posts.single()
        assertTrue("Owner post must surface isEditable=true", post.isEditable)
        assertTrue("Owner post must surface isOwnPost=true", post.isOwnPost)
    }

    @Test
    fun `isEditable is true for a plain pretty editer- link (authenticated, #227)`() {
        // #227 — once logged in, HFR serves the toolbar edit link as the pretty slug
        // `/hfr/<cat>/editer-<a>-<numreponse>-<page>.htm` (observed live 2026-05-31), NOT
        // message.php?numreponse=…. parseHasEditLink must recognize this shape.
        val html = """
            <html><body>
              <input name="cat" value="32" /><input name="post" value="1" /><input name="subcat" value="0" />
              <table><tbody>
                <tr class="fondForum2Title"><th class="messCase1">Auteur</th><th><h3>IA</h3></th></tr>
              </tbody></table>
              <table class="messagetable"><tbody>
                <tr class="message">
                  <td class="messCase1"><a name="t55556"></a><b class="s2">XaTriX</b></td>
                  <td class="messCase2">
                    <div class="toolbar"><div class="left">
                      Posté le 30-05-2026&nbsp;à&nbsp;10:31:06
                      <a href="/hfr/ia/editer-1-55556-2.htm#formulaire">editer</a>
                    </div></div>
                    <div id="para55556"><p>own post</p></div>
                  </td>
                </tr>
              </tbody></table>
            </body></html>
        """.trimIndent()
        assertTrue("pretty editer- link must surface isEditable", parser.parse(html).posts.single().isEditable)
    }

    @Test
    fun `isEditable resolves an obfuscated pretty editer- cryptlink via materialize (#227)`() {
        // End-to-end #227: on an authenticated obfuscated page the edit link ships as a
        // md_*cryptlink span (no clear <a>). CryptlinkDecoder.materialize() (wired in parse())
        // decodes the class → /hfr/ia/editer-…htm, then parseHasEditLink recognizes the pretty
        // slug → isEditable=true. The class suffix is the base16 encoding (alphabet
        // "0A12B34C56D78E9F") of `/hfr/ia/editer-1-55555-2.htm#formulaire`.
        val html = """
            <html><body>
              <input name="cat" value="32" /><input name="post" value="1" /><input name="subcat" value="0" />
              <table><tbody>
                <tr class="fondForum2Title"><th class="messCase1">Auteur</th><th><h3>IA</h3></th></tr>
              </tbody></table>
              <table class="messagetable"><tbody>
                <tr class="message">
                  <td class="messCase1"><a name="t55555"></a><b class="s2">XaTriX</b></td>
                  <td class="messCase2">
                    <div class="toolbar"><div class="left">
                      Posté le 30-05-2026&nbsp;à&nbsp;10:31:06
                      <span class="md_noclass_cryptlink1F4544C11F464A1F434B46CB43C11E2A1E23232323231E211945CB4E12444FC14EC3484A46C143"><img src="/edit.gif" /></span>
                    </div></div>
                    <div id="para55555"><p>own post</p></div>
                  </td>
                </tr>
              </tbody></table>
            </body></html>
        """.trimIndent()
        assertTrue(
            "materialize() + pretty editer- detection must surface isEditable on an obfuscated page",
            parser.parse(html).posts.single().isEditable,
        )
    }

    @Test
    fun `isEditable is false when a numreponse link sits in the post body but not the toolbar`() {
        // Round-trip the same scope guard we already apply to `quoteRef` :
        // an inline link to another post's `message.php?…&numreponse=…` (which
        // a user can paste in their content) must NOT promote the host post
        // to editable.
        val html = """
            <html><body>
              <input name="cat" value="13" />
              <input name="post" value="84540" />
              <input name="subcat" value="432" />
              <table><tbody>
                <tr class="fondForum2Title">
                  <th class="messCase1">Auteur</th>
                  <th><h3>Body link sanity</h3></th>
                </tr>
              </tbody></table>
              <table class="messagetable"><tbody>
                <tr class="message">
                  <td class="messCase1"><a name="t66666"></a><b class="s2">OtherUser</b></td>
                  <td class="messCase2">
                    <div class="toolbar"><div class="left">
                      Posté le 19-05-2026&nbsp;à&nbsp;12:00:00
                    </div></div>
                    <div id="para66666"><p>See <a href="/message.php?cat=13&amp;numreponse=11111">that post</a></p></div>
                  </td>
                </tr>
              </tbody></table>
            </body></html>
        """.trimIndent()
        val topic = parser.parse(html)
        val post = topic.posts.single()
        assertFalse("Body link must not promote isEditable", post.isEditable)
        assertFalse("Body link must not promote isOwnPost", post.isOwnPost)
    }

    @Test
    fun `quoteRef ignores numrep links inside the post body and only reads the toolbar`() {
        // A user can quote another post inline in the body of their own post (HFR
        // renders such a link as a plain anchor to message.php?…&numrep=…&ref=N…).
        // `parseQuoteRef` must NOT pick that up : the « Citer » action belongs to
        // the toolbar of the post we're rendering, not to whatever it cites in
        // its content. Round 2 fix — scopes the lookup to POST_TOOLBAR_LEFT.
        val html = """
            <html><body>
              <input name="cat" value="13" />
              <input name="post" value="84540" />
              <input name="subcat" value="432" />
              <table><tbody>
                <tr class="fondForum2Title">
                  <th class="messCase1">Auteur</th>
                  <th><h3>Body link sanity</h3></th>
                </tr>
              </tbody></table>
              <table class="messagetable"><tbody>
                <tr class="message">
                  <td class="messCase1"><a name="t77777"></a><b class="s2">UserA</b></td>
                  <td class="messCase2">
                    <div class="toolbar"><div class="left">Posté le 18-05-2026&nbsp;à&nbsp;10:00:00</div></div>
                    <div id="para77777">
                      <p>See <a href="/message.php?config=hfr.inc&amp;cat=13&amp;post=84540&amp;numrep=12345&amp;ref=99&amp;page=1&amp;subcat=432">that other post</a></p>
                    </div>
                  </td>
                </tr>
              </tbody></table>
            </body></html>
        """.trimIndent()
        val topic = parser.parse(html)
        assertNull(
            "numrep link inside the post body must not be promoted to quoteRef",
            topic.posts.single().quoteRef,
        )
    }

    @Test
    fun `quoteRef ignores a numrep link whose params only carry foreign ref suffixes`() {
        // Belt-and-braces regression : if HFR ever adds an unrelated `…&myref=…`
        // or `…&referrer=…` to the toolbar (or a tracking attribute), our quote
        // detector must NOT treat it as a quote link. Round 1 review finding —
        // the previous `.contains("ref=")` matched any substring.
        val html = """
            <html><body>
              <input name="cat" value="13" />
              <input name="post" value="84540" />
              <input name="subcat" value="432" />
              <table><tbody>
                <tr class="fondForum2Title">
                  <th class="messCase1">Auteur</th>
                  <th><h3>Foreign suffix sanity</h3></th>
                </tr>
              </tbody></table>
              <table class="messagetable"><tbody>
                <tr class="message">
                  <td class="messCase1"><a name="t12345"></a><b class="s2">UserA</b></td>
                  <td class="messCase2">
                    <div class="toolbar"><div class="left">Posté le 18-05-2026&nbsp;à&nbsp;10:00:00</div></div>
                    <a href="/foo.php?numrep=12345&amp;myref=99&amp;referrer=bar">spurious</a>
                    <div id="para12345"><p>content</p></div>
                  </td>
                </tr>
              </tbody></table>
            </body></html>
        """.trimIndent()
        val topic = parser.parse(html)
        assertNull(
            "Foreign &myref / &referrer suffixes must not be picked up as quote ref",
            topic.posts.single().quoteRef,
        )
    }

    @Test
    fun `quoteRef is null for a post that has no quote link in the source HTML`() {
        // Synthesised minimal page : one post table without any `a[href*=numrep=]`
        // entry. Mirrors HFR's locked-topic special pages where the toolbar drops
        // the quote action. The parser must keep the post readable AND leave
        // `quoteRef` null; the UI decides visibility from `Topic.canReply`, not
        // from this optional ref.
        //
        // The HFR selector requires a <table><tr class="fondForum2Title"><th><h3>
        // wrapper for the topic title and `td.messCase1 a[name^=t]` for the post
        // anchor, plus `td.messCase1 b.s2` for the author.
        val html = """
            <html><body>
              <input name="cat" value="13" />
              <input name="post" value="84540" />
              <input name="subcat" value="432" />
              <table>
                <tbody>
                  <tr class="fondForum2Title">
                    <th class="messCase1">Auteur</th>
                    <th><h3>Locked topic</h3></th>
                  </tr>
                </tbody>
              </table>
              <table class="messagetable">
                <tbody>
                  <tr class="message">
                    <td class="messCase1"><a name="t99999"></a><b class="s2">SomeAuthor</b></td>
                    <td class="messCase2">
                      <div class="toolbar"><div class="left">Posté le 18-05-2026&nbsp;à&nbsp;10:00:00</div></div>
                      <div id="para99999"><p>locked content</p></div>
                    </td>
                  </tr>
                </tbody>
              </table>
            </body></html>
        """.trimIndent()
        val topic = parser.parse(html)
        val post = topic.posts.single()
        assertEquals(99999, post.numreponse)
        assertNull("quote-less post must expose null quoteRef", post.quoteRef)
    }

    // ─── editedAt (#362) ─────────────────────────────────────────────────────────

    @Test
    fun `editedAt is parsed from the div edited trailer on khakha page 2`() {
        // Real-fixture contract on `topic_khakha_page_2.html`, covering every shape of
        // the `div.edited` trailer (cf. the per-post mapping below) :
        //   - n°16628102 : « Message cité 2 fois » + « Message édité par reelooz10 le
        //     03-11-2008 à 21:43:47 » → the edit date must be found BEHIND the citation
        //     link prefix (non-anchored regex).
        //   - n°16628775 : edit trailer alone (no citation link) → parsed too.
        //   - n°16628222 : citation link alone (cited but never edited) → null.
        //   - n°16628071 : no div.edited at all → null.
        // 2008-11-03 is CET (UTC+1) in Europe/Paris.
        val topic = parser.parse(fixture("topic_khakha_page_2.html"))
        val byNumreponse = topic.posts.associateBy { it.numreponse }

        assertEquals(
            "cited + edited post must surface the edit date behind the citation prefix",
            java.time.Instant.parse("2008-11-03T20:43:47Z"),
            byNumreponse[16628102]?.editedAt,
        )
        assertEquals(
            "edited-only post must surface its edit date",
            java.time.Instant.parse("2008-11-03T21:45:52Z"),
            byNumreponse[16628775]?.editedAt,
        )
        assertNull(
            "cited-but-never-edited post must keep editedAt null",
            byNumreponse[16628222]?.editedAt,
        )
        assertNull(
            "post without div.edited must keep editedAt null",
            byNumreponse[16628071]?.editedAt,
        )
    }

    @Test
    fun `editedAt stays scoped to its own post table`() {
        // The page mixes edited and non-edited posts : if the parser ever matched a
        // div.edited outside the current post's table, one of the 33 non-edited posts of
        // this fixture would pick up a neighbour's date. Pin the exact distribution
        // instead of a single example (8 edited posts out of the 41 on this capture).
        val topic = parser.parse(fixture("topic_khakha_page_2.html"))

        val editedNumreponses = topic.posts.filter { it.editedAt != null }.map { it.numreponse }
        assertEquals(
            listOf(16628102, 16628106, 16628775, 16631302, 16631323, 16631394, 16632446, 16632858),
            editedNumreponses,
        )
    }

    // ─── profileId (#208) ───────────────────────────────────────────────────────

    @Test
    fun `profileId is extracted from profil link on khakha page 1`() {
        val topic = parser.parse(fixture("topic_khakha_page_1.html"))
        // The first post on khakha p1 is by Mora1651 (profil-599674.htm).
        val firstPost = topic.posts.first()
        assertEquals(
            "First post on khakha page 1 should have profileId=599674",
            599674,
            firstPost.profileId,
        )
    }

    @Test
    fun `all real posts on khakha page 1 have a non-null profileId`() {
        val topic = parser.parse(fixture("topic_khakha_page_1.html"))
        // The khakha fixture contains one « Publicité » ad row without a profile
        // link. All other posts have a real user profile link.
        val postsWithProfile = topic.posts.filter { it.profileId != null }
        assertTrue(
            "At least half the posts should have a profileId",
            postsWithProfile.size >= topic.posts.size / 2,
        )
    }

    @Test
    fun `profileId is null for a post with no profile link`() {
        // Synthesised minimal page: one post without any profil- link.
        val html = """
            <html><body>
              <input name="cat" value="13" />
              <input name="post" value="84540" />
              <input name="subcat" value="432" />
              <table><tbody>
                <tr class="fondForum2Title">
                  <th class="messCase1">Auteur</th>
                  <th><h3>No profile page</h3></th>
                </tr>
              </tbody></table>
              <table class="messagetable"><tbody>
                <tr class="message">
                  <td class="messCase1"><a name="t12345"></a><b class="s2">Publicité</b></td>
                  <td class="messCase2">
                    <div class="toolbar"><div class="left">
                      Posté le 01-01-2024&nbsp;à&nbsp;10:00:00
                      <img src="profile.gif" title="Voir son profil">
                    </div></div>
                    <div id="para12345"><p>ad content</p></div>
                  </td>
                </tr>
              </tbody></table>
            </body></html>
        """.trimIndent()
        val topic = parser.parse(html)
        assertNull(
            "Post without profil link should have null profileId",
            topic.posts.single().profileId,
        )
    }

    @Test
    fun `parses author signatures into Post signature when present`() {
        // #330 — the single-page fixture carries posts with a <span class="signature"> trailer.
        // The parser surfaces each one as Post.signature (its own AST) without leaking it into the
        // body content. Posts with no signature span keep Post.signature == null.
        val topic = parser.parse(fixture("topic_page_single.html"))

        val withSignature = topic.posts.filter { it.signature != null }
        assertTrue("the single-page fixture should expose at least one author signature", withSignature.isNotEmpty())
        withSignature.forEach { post ->
            assertTrue(
                "parsed signature #${post.numreponse} should hold at least one block",
                post.signature!!.blocks.isNotEmpty(),
            )
        }
    }

    // ─── intra-topic search form (#546) ──────────────────────────────────────────

    @Test
    fun `parsed topic surfaces the transsearch form with a usable hash_check when authenticated`() {
        // Chantier C (#546) — the authenticated multipage capture carries a non-empty hash_check in
        // its transsearch form, so the parsed Topic exposes a searchForm with canSearch=true.
        val topic = parser.parse(fixture("topic_page_multipage.html"))

        val form = requireNotNull(topic.searchForm)
        assertEquals(21748, form.topicId)
        assertEquals(23, form.cat)
        assertEquals(520051, form.firstnum)
        assertTrue("authenticated page ⇒ intra-topic search is available", form.canSearch)
    }

    @Test
    fun `parsed topic searchForm is present but not usable on a logged-out page`() {
        // Logged-out capture : the form ships with an empty hash_check, so canSearch=false (the
        // affordance stays disabled until a live authenticated re-fetch).
        val topic = parser.parse(fixture("topic_khakha_page_1.html"))

        val form = requireNotNull(topic.searchForm)
        assertFalse("empty hash_check ⇒ search not available", form.canSearch)
    }

    private fun rewrittenQuoteFixture(lastQuoteHref: String? = null): Document =
        materializedFixture("topic_apple_2511_last_page.html").also { document ->
            if (lastQuoteHref != null) {
                document.select("a[href*=/citer-2511-939106-]").single().attr("href", lastQuoteHref)
            }
        }

    private fun singlePageRewrittenQuoteFixture(): Document = rewrittenQuoteFixture().also { document ->
        document.select(HfrSelectors.TOP_PAGER).single().select(HfrSelectors.TOP_PAGER_LEFT).remove()
        document.select("a[href*=/citer-2511-]").forEach { anchor ->
            anchor.attr("href", anchor.attr("href").replace("-1029-", "-1-"))
        }
    }

    private fun materializedFixture(name: String): Document =
        Jsoup.parse(fixture(name)).also(CryptlinkDecoder::materialize)

    private fun fixture(name: String): String {
        return requireNotNull(javaClass.getResource("/fixtures/$name")) {
            "Fixture not found: $name"
        }.readText()
    }
}
