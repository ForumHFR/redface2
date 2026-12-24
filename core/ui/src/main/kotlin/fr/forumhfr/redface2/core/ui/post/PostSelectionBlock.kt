package fr.forumhfr.redface2.core.ui.post

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import fr.forumhfr.redface2.core.ui.editor.BbcodeAction

private const val BLOCK_ANNOTATION = "fr.forumhfr.redface2.post.block"
private const val SEGMENT_ANNOTATION = "fr.forumhfr.redface2.post.segment"
private const val FRAME_ANNOTATION = "fr.forumhfr.redface2.post.frame"
private const val SOURCE_LINK_ANNOTATION = "fr.forumhfr.redface2.post.sourceLink"

internal enum class PostSelectionTag(val bbcode: BbcodeAction) {
    Quote(BbcodeAction.Quote),
    Spoiler(BbcodeAction.Spoiler),
    Fixed(BbcodeAction.Fixed),
    Code(BbcodeAction.Cpp),
}

internal data class PostSelectionFrame(val path: String, val tag: PostSelectionTag)

internal data class PostSelectionBlock(
    val path: String,
    val frames: List<PostSelectionFrame> = emptyList(),
)

internal val LocalPostSelectionFrames = staticCompositionLocalOf<List<PostSelectionFrame>> { emptyList() }

/** Selection metadata survives clipping and is independent of inline media geometry. */
internal fun AnnotatedString.withPostSelectionBlock(
    block: PostSelectionBlock,
    sourceOffset: Int? = 0,
): AnnotatedString =
    buildAnnotatedString {
        append(this@withPostSelectionBlock)
        addStringAnnotation(BLOCK_ANNOTATION, block.path, 0, length)
        if (sourceOffset != null) {
            addStringAnnotation(SEGMENT_ANNOTATION, sourceOffset.toString(), 0, length)
        }
        for (frame in block.frames) {
            addStringAnnotation(FRAME_ANNOTATION, "${frame.tag.name}:${frame.path}", 0, length)
        }
    }

internal data class PostSelectionSegment(val path: String, val sourceOffset: Int)

internal fun AnnotatedString.postSelectionSegment(): PostSelectionSegment? {
    val path = postSelectionBlock()?.path ?: return null
    val offset = getStringAnnotations(SEGMENT_ANNOTATION, 0, length).singleOrNull()?.item?.toInt()
    return offset?.let { PostSelectionSegment(path, it) }
}

internal data class PostSelectionLink(
    val ordinal: Int,
    val start: Int,
    val end: Int,
    val verbatimLabel: Boolean,
    val url: String,
)

/** The block path and ordinal identify the source link, even when Compose splits its clickable ranges. */
internal fun AnnotatedString.Builder.addPostSelectionLink(link: PostSelectionLink) {
    // Both endpoints remain in the payload when Compose clips the annotation range.
    val annotation = "${link.ordinal}:${link.start}:${link.end}:${link.verbatimLabel}:${link.url}"
    addStringAnnotation(SOURCE_LINK_ANNOTATION, annotation, link.start, link.end)
}

internal fun AnnotatedString.postSelectionLinks(): List<AnnotatedString.Range<PostSelectionLink>> =
    getStringAnnotations(SOURCE_LINK_ANNOTATION, 0, length).map { range ->
        val fields = range.item.split(':', limit = 5)
        AnnotatedString.Range(
            PostSelectionLink(
                ordinal = fields[0].toInt(),
                start = fields[1].toInt(),
                end = fields[2].toInt(),
                verbatimLabel = fields[3].toBooleanStrict(),
                url = fields[4],
            ),
            range.start,
            range.end,
        )
    }

/** Transfers source ranges onto a prose segment whose text has been trimmed around a gallery. */
internal fun AnnotatedString.withSourceLinks(source: AnnotatedString, sourceStart: Int): AnnotatedString =
    buildAnnotatedString {
        append(this@withSourceLinks)
        for (range in source.getStringAnnotations(SOURCE_LINK_ANNOTATION, sourceStart, sourceStart + length)) {
            addStringAnnotation(
                SOURCE_LINK_ANNOTATION,
                range.item,
                maxOf(0, range.start - sourceStart),
                minOf(length, range.end - sourceStart),
            )
        }
    }

internal fun AnnotatedString.postSelectionBlock(): PostSelectionBlock? {
    val path = getStringAnnotations(BLOCK_ANNOTATION, 0, length).singleOrNull()?.item ?: return null
    val frames = getStringAnnotations(FRAME_ANNOTATION, 0, length).map { annotation ->
        PostSelectionFrame(
            path = annotation.item.substringAfter(':'),
            tag = PostSelectionTag.valueOf(annotation.item.substringBefore(':')),
        )
    }
    return PostSelectionBlock(path, frames)
}
