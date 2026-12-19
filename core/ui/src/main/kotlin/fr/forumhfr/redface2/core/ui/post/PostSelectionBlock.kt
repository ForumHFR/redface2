package fr.forumhfr.redface2.core.ui.post

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import fr.forumhfr.redface2.core.ui.editor.BbcodeAction

private const val BLOCK_ANNOTATION = "fr.forumhfr.redface2.post.block"
private const val FRAME_ANNOTATION = "fr.forumhfr.redface2.post.frame"
private const val LINK_LABEL_LENGTH = "fr.forumhfr.redface2.post.linkLabelLength"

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
internal fun AnnotatedString.withPostSelectionBlock(block: PostSelectionBlock): AnnotatedString =
    buildAnnotatedString {
        append(this@withPostSelectionBlock)
        addStringAnnotation(BLOCK_ANNOTATION, block.path, 0, length)
        for (frame in block.frames) {
            addStringAnnotation(FRAME_ANNOTATION, "${frame.tag.name}:${frame.path}", 0, length)
        }
        // Compose clips both ranges with the selection, leaving the original length in the annotation.
        for (link in this@withPostSelectionBlock.getLinkAnnotations(0, length)) {
            if (link.item is LinkAnnotation.Url && link.start < link.end) {
                addStringAnnotation(LINK_LABEL_LENGTH, (link.end - link.start).toString(), link.start, link.end)
            }
        }
    }

internal fun AnnotatedString.postLinkLabelLengths(): List<AnnotatedString.Range<String>> =
    getStringAnnotations(LINK_LABEL_LENGTH, 0, length)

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
