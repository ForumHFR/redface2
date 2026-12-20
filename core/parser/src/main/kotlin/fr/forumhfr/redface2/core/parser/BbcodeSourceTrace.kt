package fr.forumhfr.redface2.core.parser

import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostInline

/** The preview's successful parsing decisions, indexed into its original UTF-16 input. */
internal class BbcodeSourceTrace(private val source: String, private val tokens: List<Token>) {
    private val offsets = IntArray(tokens.size + 1)
    private val marks = mutableMapOf<Int, Mark>()

    init {
        tokens.forEachIndexed { index, token -> offsets[index + 1] = offsets[index] + token.original.length }
    }

    fun recordBlock(open: Int, close: Int, block: PostBlock) {
        marks[open] = when (block) {
            is PostBlock.Image -> Mark(close + 1, image = block.url)
            else -> Mark(close + 1, frame = block.excerptFrame())
        }
    }

    fun recordInline(open: Int, count: Int, inline: PostInline) {
        val end = open + count
        when {
            inline is PostInline.InlineImage -> marks[open] = Mark(end, image = inline.url)
            inline is PostInline.Text && (tokens[open] as Token.Open).raw == "[*]" -> {
                marks[open] = Mark(end, bullet = true)
            }
            inline.excerptFrame() != null -> marks[open] = Mark(end, frame = inline.excerptFrame())
        }
    }

    fun atoms(): List<ExcerptAtom> = buildList {
        appendRange(tokens.indices, emptyList())
    }

    private fun MutableList<ExcerptAtom>.appendRange(indices: IntRange, frames: List<ExcerptFrame>) {
        var index = indices.first
        while (index <= indices.last) {
            val mark = marks[index]
            index = if (mark == null) {
                val range = offsets[index] until offsets[index + 1]
                appendText(
                    source.substring(range.first, range.last + 1),
                    ExcerptLocation(null, range),
                    frames,
                    TextProjection.Source,
                    unproved = tokens[index] !is Token.Text,
                )
                index + 1
            } else {
                appendMarked(index, mark, frames)
                mark.end
            }
        }
    }

    private fun MutableList<ExcerptAtom>.appendMarked(open: Int, mark: Mark, frames: List<ExcerptFrame>) {
        val position = ExcerptLocation(null, offsets[open] until offsets[mark.end])
        when {
            mark.image != null -> add(ExcerptAtom(ExcerptKey(ExcerptKind.Image, mark.image), position, frames))
            mark.bullet -> add(ExcerptAtom(ExcerptKey(ExcerptKind.Bullet, "• "), position, frames))
            mark.frame != null -> appendFrame(open, mark, frames)
        }
    }

    private fun MutableList<ExcerptAtom>.appendFrame(open: Int, mark: Mark, parents: List<ExcerptFrame>) {
        val kind = checkNotNull(mark.frame)
        val inner = offsets[open + 1] until offsets[mark.end - 1]
        val tags = OriginalTags(tokens[open].original, tokens[mark.end - 1].original)
        val frames = parents + ExcerptFrame(offsets[open], kind, tags)
        val url = kind.parameter?.takeIf { kind.tag == ExcerptTag.Link }
        when {
            kind.isRaw -> appendText(
                source.substring(inner.first, inner.last + 1),
                ExcerptLocation(null, inner),
                frames,
                TextProjection.Raw,
            )
            url != null && isAutomaticLabel(url, source.substring(inner.first, inner.last + 1)) -> {
                val location = ExcerptLocation(null, offsets[open] until offsets[mark.end])
                add(ExcerptAtom(ExcerptKey(ExcerptKind.Url, url), location, parents))
            }
            else -> appendRange(open + 1 until mark.end - 1, frames)
        }
    }

    private data class Mark(
        val end: Int,
        val frame: ExcerptStyle? = null,
        val image: String? = null,
        val bullet: Boolean = false,
    )
}

private val Token.original: String
    get() = when (this) {
        is Token.Text -> value
        is Token.Open -> raw
        is Token.Close -> raw
    }
