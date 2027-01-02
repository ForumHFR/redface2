package fr.forumhfr.redface2.core.parser

import fr.forumhfr.redface2.core.model.BUILTIN_HFR_SMILEYS
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import fr.forumhfr.redface2.core.model.sharesListSpacingWith

internal enum class ExcerptKind { Text, LineBreak, ListEntry, BlockGap, Url, Image, Smiley, Bullet }

internal data class ExcerptKey(val kind: ExcerptKind, val value: String)

internal data class ExcerptLocation(val path: String?, val range: IntRange)

internal data class ExcerptAtom(
    val key: ExcerptKey,
    val location: ExcerptLocation,
    val frames: List<ExcerptFrame>,
    val unproved: Boolean = false,
) {
    val isBreak: Boolean get() = when (key.kind) {
        ExcerptKind.LineBreak, ExcerptKind.ListEntry, ExcerptKind.BlockGap -> true
        else -> false
    }
}

internal enum class ExcerptTag { Strong, Emphasis, Underline, Strike, Color, Link, Quote, Spoiler, Fixed, Code }

internal data class ExcerptStyle(val tag: ExcerptTag, val parameter: String? = null) {
    val isRaw: Boolean get() = tag == ExcerptTag.Fixed || tag == ExcerptTag.Code
    val isBlock: Boolean get() = isRaw || tag == ExcerptTag.Quote || tag == ExcerptTag.Spoiler
}

internal data class ExcerptFrame(val id: Int, val style: ExcerptStyle, val tags: OriginalTags? = null)

internal data class OriginalTags(val open: String, val close: String)

internal fun PostBlock.excerptFrame(): ExcerptStyle? = when (this) {
    is PostBlock.Quote -> ExcerptStyle(ExcerptTag.Quote, numreponse?.toString())
    is PostBlock.Spoiler -> ExcerptStyle(ExcerptTag.Spoiler)
    is PostBlock.Fixed -> ExcerptStyle(ExcerptTag.Fixed)
    is PostBlock.CodeBlock -> ExcerptStyle(ExcerptTag.Code, language)
    else -> null
}

internal fun PostInline.excerptFrame(): ExcerptStyle? = when (this) {
    is PostInline.Strong -> ExcerptStyle(ExcerptTag.Strong)
    is PostInline.Emphasis -> ExcerptStyle(ExcerptTag.Emphasis)
    is PostInline.Underline -> ExcerptStyle(ExcerptTag.Underline)
    is PostInline.Strike -> ExcerptStyle(ExcerptTag.Strike)
    is PostInline.Color -> ExcerptStyle(ExcerptTag.Color, colorHex)
    is PostInline.Link -> ExcerptStyle(ExcerptTag.Link, url)
    else -> null
}

internal fun PostInline.excerptChildren(): List<PostInline> = when (this) {
    is PostInline.Strong -> children
    is PostInline.Emphasis -> children
    is PostInline.Underline -> children
    is PostInline.Strike -> children
    is PostInline.Color -> children
    is PostInline.Link -> children
    else -> emptyList()
}

internal enum class TextProjection { Source, Displayed, Preview, Raw }

/** A space run in prose is one visible space; raw block indentation retains every unit. */
internal fun MutableList<ExcerptAtom>.appendText(
    text: String,
    location: ExcerptLocation,
    frames: List<ExcerptFrame>,
    mode: TextProjection,
    unproved: Boolean = false,
) {
    val pattern = when (mode) {
        TextProjection.Source, TextProjection.Preview -> SOURCE_TEXT
        TextProjection.Displayed -> DISPLAY_TEXT
        TextProjection.Raw -> RAW_TEXT
    }
    for (match in pattern.findAll(text)) {
        val raw = match.value
        val key = match.toExcerptKey(mode)
        val start = location.range.first + match.range.first
        add(ExcerptAtom(key, ExcerptLocation(location.path, start until start + raw.length), frames, unproved))
    }
}

private fun MatchResult.toExcerptKey(mode: TextProjection): ExcerptKey {
    val kind = projectedKind(mode)
    val text = value.replace('\u00a0', ' ')
    return when {
        value.startsWith('\r') || value.startsWith('\n') -> ExcerptKey(ExcerptKind.LineBreak, "\n")
        kind == ExcerptKind.Text && mode != TextProjection.Raw && text.all { it == ' ' } ->
            ExcerptKey(ExcerptKind.Text, " ")
        else -> ExcerptKey(kind, text)
    }
}

private fun MatchResult.projectedKind(mode: TextProjection): ExcerptKind = when (mode) {
    TextProjection.Source, TextProjection.Preview -> when {
        groups["url"] != null -> ExcerptKind.Url
        groups["smiley"] != null -> ExcerptKind.Smiley
        groups["bullet"] != null -> ExcerptKind.Bullet
        else -> ExcerptKind.Text
    }
    TextProjection.Displayed -> if (groups["bullet"] != null) ExcerptKind.Bullet else ExcerptKind.Text
    TextProjection.Raw -> ExcerptKind.Text
}

private const val UNIT = "(?s:.)"
private const val LINE_END = "\\r\\n|\\r|\\n"
private const val SPACE_RUN = "[ \\u00a0]+"
private const val BULLET = "(?<bullet>• )"
private const val URL = """(?<url>(?<![\p{L}\p{N}_])https?://[^\s\[\]<>]+)"""
private val shortSmileys = BUILTIN_HFR_SMILEYS.filterNot { it.token.endsWith(':') }
    .map { it.token }.sortedByDescending { it.length }.joinToString("|") { token ->
        val escaped = Regex.escape(token)
        if (token.startsWith(';')) "(?<!;)$escaped" else escaped
    }
private val previewSmileys = BUILTIN_HFR_SMILEYS.filter { it.token.endsWith(':') }
    .joinToString("|") { Regex.escape(it.token) }
private val smileyPattern =
    """(?<smiley>\[:[^\[\]]+]|$previewSmileys|(?<![\p{L}\p{M}\p{N}_/:])(?:$shortSmileys)(?![\p{L}\p{M}\p{N}_/]))"""
private val SOURCE_TEXT = Regex("$URL|$smileyPattern|$BULLET|$LINE_END|$SPACE_RUN|$UNIT")
private val DISPLAY_TEXT = Regex("$BULLET|$LINE_END|$SPACE_RUN|$UNIT")
private val RAW_TEXT = Regex("$LINE_END|$UNIT")

internal class RenderedExcerptProjection(private val preview: Boolean = false) {
    private val atoms = mutableListOf<ExcerptAtom>()
    private var frameId = 0

    fun atoms(content: PostContent): List<ExcerptAtom> {
        appendBlocks(content, "", emptyList())
        return atoms
    }

    private fun appendBlocks(content: PostContent, parent: String, frames: List<ExcerptFrame>) {
        content.blocks.forEachIndexed { index, block ->
            val path = "$parent/$index"
            val previous = content.blocks.getOrNull(index - 1)
            when {
                // Only a marked list proves that the next bullet was authored as [*]. After a list, it can be typed.
                block is PostBlock.Paragraph && block.isBulletList && previous is PostBlock.Paragraph ->
                    appendMarker(ExcerptKind.ListEntry, "\n", frames)
                previous.sharesListSpacingWith(block) -> appendMarker(ExcerptKind.LineBreak, "\n", frames)
                previous != null -> appendMarker(ExcerptKind.BlockGap, "", frames)
            }
            appendBlock(block, path, frames)
        }
    }

    private fun appendBlock(block: PostBlock, path: String, parents: List<ExcerptFrame>) {
        val style = block.excerptFrame()
        val frames = if (style == null) parents else parents + ExcerptFrame(frameId++, style)
        when (block) {
            is PostBlock.Paragraph -> Paragraph(path).appendInlines(block.inlines, frames)
            is PostBlock.Quote -> appendBlocks(block.content, nestedPath(path, 'q'), frames)
            is PostBlock.Spoiler -> appendBlocks(block.content, nestedPath(path, 's'), frames)
            is PostBlock.Fixed -> appendRaw(block.text, path, frames)
            is PostBlock.CodeBlock -> appendRaw(block.text, path, frames)
            is PostBlock.Image -> appendMarker(ExcerptKind.Image, block.url, frames)
        }
    }

    private fun appendRaw(text: String, path: String, frames: List<ExcerptFrame>) {
        atoms.appendText(text, ExcerptLocation(path, text.indices), frames, TextProjection.Raw)
    }

    private fun appendMarker(kind: ExcerptKind, value: String, frames: List<ExcerptFrame>) {
        atoms += ExcerptAtom(ExcerptKey(kind, value), ExcerptLocation(null, IntRange.EMPTY), frames)
    }

    private inner class Paragraph(private val path: String) {
        private var offset = 0

        fun appendInlines(inlines: List<PostInline>, frames: List<ExcerptFrame>) {
            inlines.forEach { inline -> appendInline(inline, frames) }
        }

        private fun appendInline(inline: PostInline, frames: List<ExcerptFrame>) {
            when (inline) {
                is PostInline.Text -> appendText(inline.value, frames)
                PostInline.LineBreak -> appendAtom(ExcerptKind.LineBreak, "\n", 1, frames)
                is PostInline.InlineImage -> appendAtom(ExcerptKind.Image, inline.url, 1, frames)
                is PostInline.Smiley -> {
                    val token = inline.kind.excerptToken()
                    appendAtom(ExcerptKind.Smiley, token, token.length, frames)
                }
                is PostInline.Link -> appendLink(inline, frames)
                else -> appendContainer(inline, frames)
            }
        }

        private fun appendText(text: String, frames: List<ExcerptFrame>) {
            val mode = if (preview) TextProjection.Preview else TextProjection.Displayed
            atoms.appendText(text, ExcerptLocation(path, offset until offset + text.length), frames, mode)
            offset += text.length
        }

        private fun appendLink(link: PostInline.Link, frames: List<ExcerptFrame>) {
            val label = (link.children.singleOrNull() as? PostInline.Text)?.value
            if (label != null && isAutomaticLabel(link.url, label)) {
                appendAtom(ExcerptKind.Url, link.url, label.length, frames)
            } else {
                appendContainer(link, frames)
            }
        }

        private fun appendContainer(inline: PostInline, frames: List<ExcerptFrame>) {
            val style = checkNotNull(inline.excerptFrame())
            appendInlines(inline.excerptChildren(), frames + ExcerptFrame(frameId++, style))
        }

        private fun appendAtom(kind: ExcerptKind, value: String, length: Int, frames: List<ExcerptFrame>) {
            atoms += ExcerptAtom(ExcerptKey(kind, value), ExcerptLocation(path, offset until offset + length), frames)
            offset += length
        }
    }
}

private fun nestedPath(path: String, prefix: Char): String =
    path.substringBeforeLast('/') + "/" + prefix + path.substringAfterLast('/')

private fun SmileyKind.excerptToken(): String = when (this) {
    is SmileyKind.Builtin -> code
    is SmileyKind.Perso -> "[:$name]"
}

// Captured in topic_viewbbcode_rich.html. Match the href and both retained ends of the label.
internal fun isAutomaticLabel(url: String, label: String): Boolean =
    label == url || (url.length > 35 + 10 && label == url.take(35) + " [...] " + url.takeLast(10))
