package fr.forumhfr.redface2.core.parser.topic

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser

/** Parses the anonymous HTML response from `viewbbcode.php`. */
class ViewBbcodeParser {

    sealed interface Result {
        data class Found(val bbcode: String) : Result
        data object NotFound : Result
        data object AccessDenied : Result
        data object UnexpectedPage : Result
    }

    fun parse(html: String): Result {
        val document = Jsoup.parse(html, "", Parser.htmlParser().setTrackPosition(true))
        val body = document.body()
        val textareas = document.select("textarea")
        val error = body.selectFirst(".mesdiscussions > .hop")
        val textarea = textareas.singleOrNull()

        return when {
            body.selectFirst("form") != null -> Result.UnexpectedPage
            error != null -> {
                if (textareas.isEmpty() && error.ownText() == ACCESS_DENIED) Result.AccessDenied
                else Result.UnexpectedPage
            }
            document.title() != PAGE_TITLE -> Result.UnexpectedPage
            textareas.isEmpty() && body.isEmptySourcePage() -> Result.NotFound
            textarea != null && textarea.isSourceField() -> {
                // Jsoup has already decoded HTML entities. Preserve the original spacing.
                Result.Found(textarea.wholeText().replace("\r\n", "\n"))
            }
            else -> Result.UnexpectedPage
        }
    }

    private fun Element.isEmptySourcePage(): Boolean =
        sourceRange().isTracked && ownText().isEmpty() && children().all { child ->
            child.normalName() in BODY_DECORATION_TAGS || child.id() == "hfr-beta"
        }

    private fun Element.isSourceField(): Boolean {
        val table = closest("#mesdiscussions > table.main") ?: return false
        val endTag = endSourceRange()
        val isClosed = endTag.isTracked && !endTag.isImplicit
        return isClosed &&
            table.selectFirst("tr.cBackHeader > th")?.text() == SOURCE_HEADER &&
            table.selectFirst("tr.message > td.messCase2 > textarea") === this
    }

    private companion object {
        const val PAGE_TITLE = "FORUM HardWare.fr -"
        const val SOURCE_HEADER = "BBCode du message"
        const val ACCESS_DENIED = "Vous n'avez pas les droits nécessaires"
        val BODY_DECORATION_TAGS = setOf("style", "script")
    }
}
