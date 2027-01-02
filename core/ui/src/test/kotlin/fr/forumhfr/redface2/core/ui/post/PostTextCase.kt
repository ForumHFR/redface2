package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import fr.forumhfr.redface2.core.domain.preferences.FontScalePreference
import fr.forumhfr.redface2.core.domain.preferences.PostLineSpacing
import fr.forumhfr.redface2.core.ui.theme.ReadingDisplaySettings
import org.junit.Assert.assertEquals

internal data class PostTextCase(
    val zoom: Float = 1f,
    val preset: FontScalePreference = FontScalePreference.M,
    val spacing: PostLineSpacing = PostLineSpacing.NORMAL,
) {
    val reading = ReadingDisplaySettings(fontScale = preset, postLineSpacing = spacing)
    val lineHeight = (20f * preset.factor * spacing.factor).sp

    fun assertBody(layout: TextLayoutResult) {
        val input = layout.layoutInput
        assertEquals(toString(), zoom, input.density.fontScale, 0f)
        assertEquals(toString(), (14f * preset.factor).sp, input.style.fontSize)
        assertEquals(toString(), lineHeight, input.style.lineHeight)
        if (zoom == 1f) {
            val step = layout.getLineBaseline(1) - layout.getLineBaseline(0)
            assertEquals(toString(), with(input.density) { lineHeight.toPx() }, step, 1f)
        }
    }

    companion object {
        val all = buildList {
            for (zoom in listOf(1f, 1.3f, 2f)) {
                for (preset in FontScalePreference.entries) {
                    for (spacing in PostLineSpacing.entries) add(PostTextCase(zoom, preset, spacing))
                }
            }
        }
    }
}

internal fun SemanticsNode.postTextLayout(): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    check(requireNotNull(config[SemanticsActions.GetTextLayoutResult].action)(layouts))
    return layouts.single()
}
