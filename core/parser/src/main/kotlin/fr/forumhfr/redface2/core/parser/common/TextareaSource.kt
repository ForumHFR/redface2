package fr.forumhfr.redface2.core.parser.common

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser

internal fun parseTextareaPage(html: String): Document =
    Jsoup.parse(html, "", Parser.htmlParser().setTrackPosition(true))

internal fun Element.textareaValue(html: String): Result<String> {
    // Without an explicit end tag, jsoup can include the rest of the page in the message.
    val endTag = endSourceRange()
    if (!endTag.isTracked || endTag.isImplicit) {
        return Result.failure(IllegalStateException("Unclosed textarea"))
    }
    return Result.success(textareaText(html))
}

/** A leading newline belongs to the HFR message even when the HTML parser skips it (jsoup#2616). */
private fun Element.textareaText(html: String): String {
    val contentStart = sourceRange().endPos()
    // A lone newline leaves no text node. The next '<' then marks the closing tag, whose
    // endSourceRange() can start at the opening tag.
    val textStart = firstChild()?.sourceRange()?.startPos() ?: html.indexOf('<', contentStart)
    val text = wholeText()
    if (contentStart < 0 || textStart <= contentStart) return text

    // The skipped prefix can itself be an entity (&#10;). The DOM text is already decoded.
    return Parser.unescapeEntities(html.substring(contentStart, textStart), false) + text
}
