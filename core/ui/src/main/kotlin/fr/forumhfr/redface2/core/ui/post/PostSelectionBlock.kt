package fr.forumhfr.redface2.core.ui.post

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import fr.forumhfr.redface2.core.ui.editor.BbcodeAction

private const val BLOCK_ANNOTATION = "fr.forumhfr.redface2.post.block"
private const val FRAME_ANNOTATION = "fr.forumhfr.redface2.post.frame"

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

/** Full-text ranges survive selection clipping and are independent of inline media geometry. */
internal fun AnnotatedString.withPostSelectionBlock(block: PostSelectionBlock): AnnotatedString =
    buildAnnotatedString {
        append(this@withPostSelectionBlock)
        addStringAnnotation(BLOCK_ANNOTATION, block.path, 0, length)
        for (frame in block.frames) {
            addStringAnnotation(FRAME_ANNOTATION, "${frame.tag.name}:${frame.path}", 0, length)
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
