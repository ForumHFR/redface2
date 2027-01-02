package fr.forumhfr.redface2.core.ui.post

import android.content.Context
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.test.FakeImageLoaderEngine
import fr.forumhfr.redface2.core.domain.preferences.FontScalePreference
import fr.forumhfr.redface2.core.domain.preferences.PostImageMaxWidth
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class, DelicateCoilApi::class)
class PostRendererBulletListTest {
    @get:Rule val compose = createComposeRule()

    private val br = PostInline.LineBreak
    private val small = PostInline.Smiley(SmileyKind.Builtin(":)"), "https://example.org/smile.gif")
    private val tall = PostInline.Smiley(SmileyKind.Perso("franzhermann"), "https://example.org/tall.gif")
    private val wide = PostInline.Smiley(SmileyKind.Perso("franzhermann"), "https://example.org/wide.gif")
    private val image = PostInline.InlineImage("https://example.org/wide.png", "photo")
    private val icon = PostInline.InlineImage("https://example.org/icon.png", "icon")
    private var content by mutableStateOf(PostContent(emptyList()))
    private var scale by mutableStateOf(1f)
    private var preset by mutableStateOf(FontScalePreference.M)
    private val label get() = "$scale × $preset"

    @Before
    fun mount() {
        val cache = DefaultIntrinsicMediaSizeCache()
        val ledger = MediaAttemptLedger()
        val engine = FakeImageLoaderEngine.Builder()
        val sizes = mapOf(
            checkNotNull(small.imageUrl) to IntSize(16, 16),
            checkNotNull(tall.imageUrl) to IntSize(70, 50),
            checkNotNull(wide.imageUrl) to IntSize(240, 50),
            image.url to IntSize(1600, 320),
            icon.url to IntSize(48, 48),
        )
        for ((url, size) in sizes) {
            val metadata = IntrinsicMediaMetadata(size, mimeType = null)
            cache.putSuccess(url, metadata)
            if (url == image.url || url == icon.url) ledger.acceptGeometry(url, 0, metadata, MediaAttemptKind.PROBE)
            engine.intercept(url, ColorImage(0xFF1565C0.toInt(), width = size.width, height = size.height))
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(context).components { add(engine.build()) }.build())
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, scale),
                LocalIntrinsicMediaSizeCache provides cache,
                LocalMediaAttemptLedger provides ledger,
            ) {
                val settings = ReadingDisplaySettings(fontScale = preset, postImageMaxWidth = PostImageMaxWidth.P100)
                RedfaceTheme(reading = settings) {
                    val modifier = Modifier.width(212.dp).verticalScroll(rememberScrollState())
                    PostRenderer(content, modifier, selectable = true)
                }
            }
        }
    }

    @After
    fun resetLoader() {
        SingletonImageLoader.reset()
    }

    @Test
    fun `one baseline step per line across all three selectables including authored blanks`() = forEachSize {
        for (blanks in 0..2) {
            val extra = List(blanks) { br }
            val (before, list, after) = render(
                PostBlock.Paragraph(listOf(PostInline.Text("start"), br, PostInline.Text("intro")) + extra),
                PostBlock.Paragraph(
                    listOf(PostInline.Text("• one"), br, PostInline.Text("• two")) + extra,
                    isBulletList = true,
                ),
                PostBlock.Paragraph(listOf(PostInline.Text("after"))),
            )
            val step = before.baseline(1) - before.baseline(0)
            if (scale == 1f && preset == FontScalePreference.M) {
                assertEquals(label, with(before.layout.layoutInput.density) { 20.sp.toPx() }, step, 0f)
            }
            assertEquals(label, step * (1 + blanks), list.baseline(0) - before.baseline(1), 0f)
            assertEquals(label, step, list.baseline(1) - list.baseline(0), 0f)
            assertEquals(label, step * (1 + blanks), after.baseline(0) - list.baseline(1), 0f)
            val texts = listOf(before, list, after).map { it.layout.layoutInput.text }
            val captured = checkNotNull(capturePostExcerpt(texts, texts))
            assertEquals(listOf("/0", "/1", "/2"), captured.selection.ranges.map { it.path })
        }
    }

    @Test
    fun `one sided inline media keep the baseline step across the list boundary and its blank line`() = forEachSize {
        val text = PostBlock.Paragraph(listOf(PostInline.Text("a ")))
        val item = PostInline.Text("• b")
        val prefix = PostInline.Text("• ")
        val list = PostBlock.Paragraph(listOf(item, br, item), isBulletList = true)
        val plain = render(list).single()
        val step = plain.baseline(1) - plain.baseline(0)
        for (blanks in 0..1) {
            assertBoundaryStep(text.copy(inlines = text.inlines + small), list, blanks, step)
            assertBoundaryStep(text, list.copy(inlines = listOf(prefix, small, br, item)), blanks, step)
            assertBoundaryStep(list.copy(inlines = listOf(item, br, prefix, tall)), text, blanks, step)
            assertBoundaryStep(text.copy(inlines = text.inlines + icon), list, blanks, step)
        }
    }

    private fun assertBoundaryStep(
        before: PostBlock.Paragraph,
        after: PostBlock.Paragraph,
        blanks: Int,
        step: Float,
    ) {
        val (left, right) = render(before.copy(inlines = before.inlines + List(blanks) { br }), after)
        val message = "$label $before → $after, blanks=$blanks"
        val last = before.inlines.count { it == br }
        assertEquals(message, last + blanks + 1, left.layout.lineCount)
        val media = listOf(left, right).single { it.layout.layoutInput.placeholders.isNotEmpty() }
        val placeholder = media.layout.layoutInput.placeholders.single()
        assertEquals(message, if (media === left) last else 0, media.layout.getLineForOffset(placeholder.start))
        // A newline measured alone after a placeholder can change the descent by a fraction of an sp.
        val rounding = with(left.layout.layoutInput.density) { 0.5.sp.toPx() }
        assertEquals(message, step, right.baseline(0) - left.baseline(last + blanks), rounding)
        if (blanks == 1) {
            assertEquals(message, step, left.baseline(last + 1) - left.baseline(last), rounding)
            assertEquals(message, 2 * step, right.baseline(0) - left.baseline(last), rounding)
        }
    }

    @Test
    fun `soft wraps align under the text and each hard break resets the bullet margin`() = forEachSize {
        val item = PostInline.Text("• " + "many words ".repeat(6).trimEnd())
        val block = PostBlock.Paragraph(listOf(item, br, item), isBulletList = true)
        val layout = render(block).single().layout
        val second = layout.getLineForOffset(item.value.length + 1)
        assertTrue(label, second >= 2)
        val margin = with(layout.layoutInput.density) { (8f * preset.factor).sp.toPx() }
        for (line in listOf(0, second)) {
            val textStart = layout.getHorizontalPosition(layout.getLineStart(line) + 2, true)
            // Android's line bounds include the leading margin. Compare actual character positions.
            assertEquals(label, margin, layout.getHorizontalPosition(layout.getLineStart(line), true), 1f)
            assertEquals(label, textStart, layout.getHorizontalPosition(layout.getLineStart(line + 1), true), 1f)
        }
        val cached = render(block.copy(isBulletList = false)).single().layout
        assertEquals(label, 0f, cached.getHorizontalPosition(cached.getLineStart(1), true), 0f)
    }

    @Test
    fun `a tall smiley grows only its own line and wide media fit the hanging margin`() = forEachSize {
        val prefix = PostInline.Text("• ")
        val block = PostBlock.Paragraph(
            listOf(PostInline.Text("• one"), br, prefix, tall, br, PostInline.Text("• two"), br, prefix, wide),
            isBulletList = true,
        )
        val list = render(block).single().layout
        val rect = checkNotNull(list.placeholderRects.first())
        assertEquals(label, 50.sp, list.layoutInput.placeholders.first().item.height)
        assertTrue(label, rect.top >= list.getLineBottom(0))
        assertTrue(label, rect.bottom <= list.getLineBottom(1))
        val plain = render(block.copy(inlines = listOf(PostInline.Text("• one\n• two")))).single().layout
        val step = plain.getLineBaseline(1) - plain.getLineBaseline(0)
        val rounding = with(list.layoutInput.density) { 0.5.sp.toPx() }
        assertEquals(label, step, list.getLineBaseline(2) - list.getLineBaseline(1), rounding)
        val photo = render(block.copy(inlines = listOf(prefix, image))).single().layout
        for (layout in listOf(list, photo)) {
            val right = checkNotNull(layout.placeholderRects.last()).right
            assertTrue("$label $right", right <= layout.layoutInput.constraints.maxWidth + 1f)
        }
    }

    private fun forEachSize(check: () -> Unit) {
        for (zoom in listOf(1f, 1.3f, 2f)) {
            for (size in FontScalePreference.entries) {
                scale = zoom
                preset = size
                check()
            }
        }
    }

    private fun render(vararg blocks: PostBlock): List<Prose> {
        content = PostContent(blocks.toList())
        val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(PostRendererBodyColorKey), useUnmergedTree = true)
        nodes.assertCountEquals(blocks.size)
        return blocks.indices.map { index ->
            val results = mutableListOf<TextLayoutResult>()
            nodes[index].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(results)) }
            Prose(nodes[index].fetchSemanticsNode().positionInRoot.y, results.single())
        }
    }

    private data class Prose(val top: Float, val layout: TextLayoutResult) {
        fun baseline(line: Int) = top + layout.getLineBaseline(line)
    }
}
