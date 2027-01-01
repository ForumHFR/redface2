package fr.forumhfr.redface2.core.ui.post

import android.content.Context
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.test.FakeImageLoaderEngine
import fr.forumhfr.redface2.core.domain.preferences.FontScalePreference
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.theme.ReadingDisplaySettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** #1830 — compare actual baseline distances to plain prose under the same two font settings. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class, DelicateCoilApi::class)
class PostRendererLineSpacingTest {

    @get:Rule
    val compose = createComposeRule()

    private val smile = PostInline.Smiley(SmileyKind.Builtin(":)"), "https://example.org/smile.gif")
    private val jap = PostInline.Smiley(SmileyKind.Builtin(":jap:"), "https://example.org/jap.gif")
    private val micro = PostInline.Smiley(SmileyKind.Perso("micro15"), "https://example.org/micro.gif")
    private val tall = PostInline.Smiley(SmileyKind.Perso("franzhermann"), "https://example.org/tall.gif")
    private val image = PostInline.InlineImage("https://example.org/icon.png", "icon")
    private val sizes = mapOf(
        requireNotNull(smile.imageUrl) to IntSize(16, 16),
        requireNotNull(jap.imageUrl) to IntSize(20, 20),
        requireNotNull(micro.imageUrl) to IntSize(15, 15),
        requireNotNull(tall.imageUrl) to IntSize(70, 50),
        image.url to IntSize(12, 12),
    )

    private var content by mutableStateOf(PostContent(emptyList()))
    private var fontScale by mutableStateOf(1f)
    private var preset by mutableStateOf(FontScalePreference.M)
    private val settings get() = "fontScale=$fontScale, preset=$preset"

    @Before
    fun mountRenderer() {
        val cache = DefaultIntrinsicMediaSizeCache()
        val ledger = MediaAttemptLedger()
        val engine = FakeImageLoaderEngine.Builder()
        sizes.forEach { (url, size) ->
            val metadata = IntrinsicMediaMetadata(size, mimeType = null)
            cache.putSuccess(url, metadata)
            // Content images read the ledger even when the smiley cache is warm.
            if (url == image.url) ledger.acceptGeometry(url, 0, metadata, MediaAttemptKind.PROBE)
            engine.intercept(url, ColorImage(0xFF1565C0.toInt(), width = size.width, height = size.height))
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(context).components { add(engine.build()) }.build())

        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
                LocalIntrinsicMediaSizeCache provides cache,
                LocalMediaAttemptLedger provides ledger,
            ) {
                RedfaceTheme(reading = ReadingDisplaySettings(fontScale = preset)) {
                    // Keep the entire wrapped paragraph measurable even at the largest zoom.
                    PostRenderer(content, modifier = Modifier.verticalScroll(rememberScrollState()))
                }
            }
        }
    }

    @After
    fun resetImageLoader() {
        SingletonImageLoader.reset()
    }

    @Test
    fun `small inline media keep the plain baseline step and smile keeps the outer trim`() = forEachSize { plain ->
        for (media in listOf(smile, jap, micro, image)) {
            val layout = middle(media)
            assertEquals("$settings $media", plain.lineCount, layout.lineCount)
            assertSpacing(plain, layout, 2)
            if (media == smile) {
                val tolerance = with(plain.layoutInput.density) { 1.sp.toPx() }
                assertEquals(settings, plain.size.height.toFloat(), layout.size.height.toFloat(), tolerance)
            }
        }
    }

    @Test
    fun `tall smileys only expand their own lines across explicit breaks`() = forEachSize { plain ->
        val lines = PostInline.Text("one\ntwo\nthree\nfour")
        assertSpacing(plain, render(tall, PostInline.LineBreak, lines), 0)
        assertSpacing(plain, middle(tall), 2)
        assertSpacing(plain, render(lines, PostInline.LineBreak, tall), 4)
        val pair = render(lines, PostInline.LineBreak, tall, PostInline.LineBreak, tall, PostInline.LineBreak, lines)
        assertSpacing(plain, pair, 4, 5)
    }

    @Test
    fun `soft wraps reset line metrics immediately after a tall smiley`() = forEachSize { plain ->
        // A hard break could hide StaticLayout reusing the preceding line's metrics within a style run.
        val words = "some words ".repeat(18)
        val layout = render(PostInline.Text(words), tall, PostInline.Text(" $words"))
        val line = layout.getLineForOffset(layout.layoutInput.placeholders.single().start)
        assertTrue("$settings needs text on both sides", line >= 2 && line + 2 < layout.lineCount)
        assertSpacing(plain, layout, line)
    }

    private fun forEachSize(check: (TextLayoutResult) -> Unit) {
        for (scale in listOf(1f, 1.3f, 2f)) {
            for (size in FontScalePreference.entries) {
                fontScale = scale
                preset = size
                val plain = middle(PostInline.Text(":)"))
                assertEquals(settings, 5, plain.lineCount)
                assertEquals(settings, scale, plain.layoutInput.density.fontScale, 0f)
                assertEquals(settings, (20f * size.factor).sp, plain.layoutInput.style.lineHeight)
                if (scale == 1f) {
                    val stepSp = plain.step(1) / plain.layoutInput.density.density
                    assertEquals(settings, 20f * size.factor, stepSp, 0.1f)
                }
                assertSpacing(plain, plain)
                check(plain)
            }
        }
    }

    private fun middle(inline: PostInline) =
        render(PostInline.Text("one\ntwo\na "), inline, PostInline.Text(" b\nfour\nfive"))

    private fun render(vararg inlines: PostInline): TextLayoutResult {
        content = PostContent(listOf(PostBlock.Paragraph(inlines.toList())))
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNode(SemanticsMatcher.keyIsDefined(PostRendererBodyColorKey), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        val layout = layouts.single()
        // A failed sprite can silently turn into a body-sized token and mask the tall-line regression.
        inlines.filterIsInstance<PostInline.Smiley>().forEachIndexed { index, smiley ->
            val size = sizes.getValue(requireNotNull(smiley.imageUrl))
            assertEquals("$settings $smiley", size.height.sp, layout.layoutInput.placeholders[index].item.height)
        }
        return layout
    }

    private fun TextLayoutResult.step(line: Int) = getLineBaseline(line) - getLineBaseline(line - 1)

    private fun assertSpacing(plain: TextLayoutResult, layout: TextLayoutResult, vararg mediaLines: Int) {
        val label = "$settings ${layout.layoutInput.text.text}"
        val step = plain.step(1)
        val placeholders = layout.layoutInput.placeholders
        assertEquals(label, mediaLines.toList(), placeholders.map { layout.getLineForOffset(it.start) })
        val tallLines = mutableSetOf<Int>()
        mediaLines.forEachIndexed { index, line ->
            val rect = requireNotNull(layout.placeholderRects[index]) { label }
            val height = layout.getLineBottom(line) - layout.getLineTop(line)
            assertTrue("$label line $line too short", height >= rect.height)
            val previousBottom = if (line == 0) 0f else layout.getLineBottom(line - 1)
            assertTrue("$label line $line overlaps", rect.top >= previousBottom)
            // Even :jap: (20 sp) exceeds the 18 sp body line at preset S.
            if (rect.height > step) tallLines += line
        }
        with(layout.layoutInput.density) {
            for (line in 1 until layout.lineCount) {
                val message = "$label line $line"
                when {
                    line in tallLines -> assertTrue(message, layout.step(line) >= step)
                    // The preceding descent affects this step. Check the first full line after the sprite.
                    line - 1 in tallLines && line < layout.lineCount - 1 -> {
                        val height = layout.getLineBottom(line) - layout.getLineTop(line)
                        assertEquals(message, step, height, 0.1.sp.toPx())
                    }
                    line in mediaLines || line - 1 in mediaLines ->
                        assertEquals(message, step, layout.step(line), 1.sp.toPx())
                    else -> assertEquals(message, step, layout.step(line), 0.1.sp.toPx())
                }
            }
        }
    }
}
