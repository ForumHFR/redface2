package fr.forumhfr.redface2.core.parser.profile

import fr.forumhfr.redface2.core.model.AuthorRole
import fr.forumhfr.redface2.core.model.UserProfile
import fr.forumhfr.redface2.core.parser.authorRoleFromLabel
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

/**
 * Phase 2 finish (#208) — parses `/hfr/profil-{userId}.htm` into a [UserProfile].
 *
 * The page layout is a single `<table class="main">` with rows structured as:
 *
 * ```html
 * <tr class="profil">
 *   <td class="profilCase2">Pseudo&nbsp;: </td>
 *   <td class="profilCase3"> XaTriX </td>
 *   <td class="profilCase4"> <!-- avatar cell (rowspan=6) --> </td>
 * </tr>
 * ```
 *
 * Once the profile body is identified, missing rows return `null` instead of
 * throwing, because HFR's profile page structure has changed over time and may
 * differ between authenticated/anonymous sessions, user privacy settings, and
 * account types.
 *
 * Known verified fixtures:
 * - `profile_xatrix_authenticated.html` (userId=54596, authenticated)
 * - `profile_ezzz_anonymous.html` (userId=15867, anonymous)
 *
 * Contrat HFR (docs/specs/protocol-hfr.md § Profil public):
 * - Endpoint: `GET /hfr/profil-{userId}.htm` — requires a session (#1689).
 * - Emails are obfuscated by HFR: `Vous n'avez pas accès à cette information`.
 */
class ProfileParser {

    /**
     * Parses the HTML of a HFR user profile page into a [UserProfile].
     *
     * @param html  Raw HTML from `GET /hfr/profil-{userId}.htm`.
     * @param userId  The user id used to fetch the page, pre-known from the URL.
     *                Used as a fallback when the id cannot be recovered from the page
     *                itself (e.g. no `contactlist.php?adduser=N` link available).
     */
    fun parse(html: String, userId: Int): UserProfile {
        val document = Jsoup.parse(html)
        require(document.body().id() == "unique__user_page__view_user_profile") { "Expected an HFR profile page" }

        // Collect all key/value rows from the profile table.
        val rows = mutableMapOf<String, String>()
        document.select("tr.profil").forEach { row ->
            val key = row.selectFirst("td.profilCase2")?.text()?.trimLabel() ?: return@forEach
            val value = row.selectFirst("td.profilCase3")?.text()?.trim() ?: return@forEach
            if (key.isNotEmpty() && value.isNotEmpty()) {
                rows[key] = value
            }
        }

        // Pseudo: from the page title `h4.Ext` ("Informations sur : XaTriX") or row.
        val pseudo = parsePseudo(document, rows)

        // Avatar: the `<img>` inside `div.avatar_center` on the profile page.
        val avatarUrl = parseAvatarUrl(document)

        // Signature: plain text extracted from the profilCase3 cell for the signature row.
        // HFR renders the signature as inline HTML (`<br>`, `<div>`, occasional styling) ;
        // we flatten to text at parse time so the UI can `Text(...)` it directly instead of
        // showing literal tag characters. Full BBCode round-trip is deferred.
        val signatureText = parseSignatureText(document)

        // Post count: the value for « Nombre de messages postés ».
        val postCount = rows[KEY_POST_COUNT]?.trim()?.toIntOrNull()

        // Registered at: value for « Date d'arrivée sur le forum ».
        val registeredAt = rows[KEY_REGISTERED_AT]?.trim()?.takeIf(String::isNotEmpty)

        // Location: value for « Ville ».
        val location = rows[KEY_LOCATION]?.trim()?.takeIf(String::isNotEmpty)

        // Untyped fields: preserve everything the parser understood but didn't promote.
        val rawFields = rows.filter { (key, _) -> key !in PROMOTED_KEYS }

        return UserProfile(
            userId = userId,
            pseudo = pseudo,
            avatarUrl = avatarUrl,
            registeredAt = registeredAt,
            postCount = postCount,
            location = location,
            signatureText = signatureText,
            rawFields = rawFields,
            hasHardwareConfiguration = hasHardwareConfiguration(document),
        )
    }

    private fun hasHardwareConfiguration(document: Element): Boolean =
        document.select("tr.profil").any { row ->
            val isConfiguration = row.selectFirst("td.profilCase2")?.text()?.trimLabel() == KEY_CONFIGURATION
            val links = row.select("td.profilCase3 a[href]")
            isConfiguration && links.any { link ->
                // Accept both relative HFR links and absolute URLs; match the target path, not a query value.
                val path = link.attr("href").substringBefore('?').substringBefore('#')
                path == "configuration.php" || path.endsWith("/configuration.php")
            }
        }

    /**
     * #1467 — parses the separate, anonymous `configuration.php` page.
     * An empty cell is valid; a missing page marker, table or content row is a parse failure.
     */
    fun parseConfiguration(html: String): List<String> {
        val document = Jsoup.parse(html)
        require(document.select("h4.Ext").any { it.text().contains("Configuration matérielle") }) {
            "Missing hardware configuration heading"
        }
        val table = requireNotNull(document.selectFirst("table.main")) {
            "Missing hardware configuration table"
        }
        val labelRow = requireNotNull(table.select("tr.profil").firstOrNull { row ->
            row.selectFirst("td.cBackTab2")?.text()?.trimLabel() == "Configuration matérielle"
        }) { "Missing hardware configuration label" }
        val contentRow = requireNotNull(labelRow.nextElementSibling()?.takeIf { it.hasClass("profil") }) {
            "Missing hardware configuration row"
        }
        val cell = requireNotNull(contentRow.selectFirst("td")) { "Missing hardware configuration cell" }
        cell.select("br").forEach { it.replaceWith(TextNode("\n")) }
        return cell.wholeText().lineSequence()
            .map { it.replace('\u00a0', ' ').trim().replace(CONFIGURATION_WHITESPACE, " ") }
            .filter(String::isNotEmpty)
            .toList()
    }

    /**
     * Rôle HFR (#1112, #221) — source **secondaire** : lit le champ « Statut » de la page profil
     * (`/hfr/profil-{userId}.htm`) et le mappe en [AuthorRole] via le mapping **partagé**
     * [authorRoleFromLabel] (le même que l'annuaire staff, aucune divergence).
     *
     * Le rôle vit dans la `tr.profil` dont le `td.profilCase2` normalisé vaut « Statut », valeur
     * dans le `td.profilCase3` associé. Aucune heuristique (pas de pseudo, de CSS ni de contenu de
     * post). Libellé absent, cellule vide ou valeur non reconnue → `null`.
     *
     * `null` est un résultat HTTP **valide** (page servie, statut non reconnu), à distinguer
     * d'un échec réseau — cette distinction est portée par le repository, pas par le parser.
     */
    fun parseAuthorRole(html: String): AuthorRole? {
        val document = Jsoup.parse(html)
        val status = document.select("tr.profil")
            .firstOrNull { row ->
                row.selectFirst("td.profilCase2")?.text()?.trimLabel() == KEY_STATUS
            }
            ?.selectFirst("td.profilCase3")
            ?.text()
            ?.trim()
            ?: return null
        return authorRoleFromLabel(status)
    }

    /**
     * Extracts the pseudo from the profile page.
     *
     * Tries three strategies in order, returning the first non-empty match:
     * 1. the « Pseudo : » row in the main table ;
     * 2. the `<h4 class="Ext">Informations sur : XaTriX</h4>` page header ;
     * 3. the HTML document `<title>` (everything before ` - FORUM HardWare.fr`).
     *
     * **Sentinel fallback** (review feedback M3): when none of the three sources
     * yields a value (extremely defensive case — only happens on a fully empty /
     * placeholder HTML page), we return the literal `"?"` so [UserProfile.pseudo]
     * can stay non-null. The contract is documented on the data class field. The
     * alternative — promoting `pseudo` to `String?` — would force every UI call
     * site to handle null even though in practice an HFR profile page always
     * exposes the pseudo somewhere.
     */
    private fun parsePseudo(document: org.jsoup.nodes.Document, rows: Map<String, String>): String {
        // Preferred: from the row « Pseudo : »
        val fromRow = rows[KEY_PSEUDO]?.trim()?.takeIf(String::isNotEmpty)

        // Fallback: from the page title `<h4 class="Ext">Informations sur : XaTriX</h4>`
        val title = document.selectFirst("h4.Ext")?.text()?.trim().orEmpty()
        val fromTitle = TITLE_PSEUDO_REGEX.find(title)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf(String::isNotEmpty)

        // Last fallback: from the HTML `<title>XaTriX - FORUM HardWare.fr</title>`.
        // The literal `"?"` is the documented sentinel value when even the HTML title
        // is empty (see KDoc on this function and on [UserProfile.pseudo]).
        val fromPageTitle = document.title().trim().substringBefore(" - ").trim().ifEmpty { "?" }

        return fromRow ?: fromTitle ?: fromPageTitle
    }

    /**
     * Extracts the avatar absolute URL from `div.avatar_center img[src]`.
     * The `src` attribute in the fixture HTML is a relative path like
     * `XaTriX - FORUM HardWare.fr_files/mesdiscussions-54596.png` (due to
     * the browser-save origin). In a live fetch, HFR serves the real URL
     * `https://forum-images.hardware.fr/images/perso/{userId}/mesdiscussions-{userId}.png`.
     * We normalise to the canonical HFR CDN URL when the src contains the pattern
     * `mesdiscussions-{N}.png`, otherwise return the src as-is.
     */
    private fun parseAvatarUrl(document: org.jsoup.nodes.Document): String? {
        val imgSrc = document.selectFirst("div.avatar_center img[src]")
            ?.attr("src")
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return null

        // If the src already looks like an absolute URL, use it as-is.
        val isAbsolute = imgSrc.startsWith("https://") || imgSrc.startsWith("http://")

        // Try to extract the userId from the filename `mesdiscussions-{N}.png`.
        val id = AVATAR_FILENAME_REGEX.find(imgSrc)?.groupValues?.getOrNull(1)?.toIntOrNull()

        return when {
            isAbsolute -> imgSrc
            id != null -> "https://forum-images.hardware.fr/images/perso/$id/mesdiscussions-$id.png"
            // Cannot reconstruct — return the local src as-is. A live fetch will have
            // the real absolute URL so this only affects fixture-based tests.
            else -> imgSrc
        }
    }

    /**
     * Returns the plain-text content of the `profilCase3` cell for the « Signature »
     * row, trimmed and null when blank or absent.
     *
     * HFR renders the signature as a styled HTML fragment (`<br>`, `<div>`, inline
     * styling — BBCode interpreted server-side). We flatten to plain text via
     * `Element.text()` so the UI can render it through a simple `Text(...)`
     * composable without raw `<br>` / `<div>` tag characters leaking into the view.
     * A full BBCode round-trip / styled rendering is out of scope for Phase 2 finish.
     */
    private fun parseSignatureText(document: org.jsoup.nodes.Document): String? {
        // Locate the row whose profilCase2 cell contains the signature label.
        return document.select("tr.profil").firstOrNull { row ->
            val label = row.selectFirst("td.profilCase2")?.text()?.trimLabel()
            label == KEY_SIGNATURE
        }
            ?.selectFirst("td.profilCase3")
            ?.text()
            ?.trim()
            ?.takeIf(String::isNotEmpty)
    }

    /**
     * Strips trailing `&nbsp;: ` / `: ` / ` ` decoration from row header cells.
     *
     * Two distinct space characters are stripped explicitly to avoid visual
     * confusion (review feedback M6): a regular ASCII space (U+0020) and a
     * non-breaking space (U+00A0 — what Jsoup decodes `&nbsp;` to). Both occur
     * in HFR's profil HTML headers.
     */
    private fun String.trimLabel(): String =
        this.trim().trimEnd(':', ' ', ' ').trim()

    private companion object {
        private val CONFIGURATION_WHITESPACE = Regex("\\s+")
        private const val KEY_PSEUDO = "Pseudo"
        private const val KEY_POST_COUNT = "Nombre de messages postés"
        private const val KEY_REGISTERED_AT = "Date d'arrivée sur le forum"
        private const val KEY_LOCATION = "Ville"
        private const val KEY_SIGNATURE = "Signature des messages"
        private const val KEY_STATUS = "Statut"
        private const val KEY_CONFIGURATION = "Configuration matérielle"

        private val PROMOTED_KEYS = setOf(
            KEY_PSEUDO,
            KEY_POST_COUNT,
            KEY_REGISTERED_AT,
            KEY_LOCATION,
            KEY_SIGNATURE,
        )

        private val TITLE_PSEUDO_REGEX = Regex("""Informations sur\s*:\s*(.+)""")
        private val AVATAR_FILENAME_REGEX = Regex("""mesdiscussions-(\d+)\.png""")
    }
}
