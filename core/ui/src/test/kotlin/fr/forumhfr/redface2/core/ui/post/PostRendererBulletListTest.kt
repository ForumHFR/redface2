package fr.forumhfr.redface2.core.ui.post

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
import fr.forumhfr.redface2.core.domain.preferences.PostImageMaxWidth
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import fr.forumhfr.redface2.core.ui.RedfaceTheme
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
    private var settings by mutableStateOf(PostTextCase.all.first())
    private val label get() = settings.toString()

    private val item = PostInline.Text("• b")
    private val prefix = PostInline.Text("• ")
    private val plainList = PostBlock.Paragraph(listOf(item, br, item), isBulletList = true)
    private val text = PostBlock.Paragraph(listOf(PostInline.Text("a ")))
    private val longItem = PostInline.Text("• " + "many words ".repeat(6).trimEnd())
    private val wrapped = plainList.copy(inlines = listOf(longItem, br, longItem))
    private val unmarked = wrapped.copy(isBulletList = false)
    private val withSmileys = plainList.copy(
        inlines = listOf(PostInline.Text("• one"), br, prefix, tall, br, PostInline.Text("• two"), br, prefix, wide),
    )
    private val withImage = plainList.copy(inlines = listOf(prefix, image))

    private fun withBlanks(blanks: Int): PostContent {
        val extra = List(blanks) { br }
        return PostContent(
            listOf(
                PostBlock.Paragraph(listOf(PostInline.Text("start"), br, PostInline.Text("intro")) + extra),
                plainList.copy(inlines = listOf(PostInline.Text("• one"), br, PostInline.Text("• two")) + extra),
                PostBlock.Paragraph(listOf(PostInline.Text("after"))),
            ),
        )
    }

    private fun boundaries(blanks: Int): List<PostContent> {
        val pairs = listOf(
            text.copy(inlines = text.inlines + small) to plainList,
            text to plainList.copy(inlines = listOf(prefix, small, br, item)),
            plainList.copy(inlines = listOf(item, br, prefix, tall)) to text,
            text.copy(inlines = text.inlines + icon) to plainList,
        )
        return pairs.map { (left, right) ->
            PostContent(listOf(left.copy(inlines = left.inlines + List(blanks) { br }), right))
        }
    }

    private val blankLines = (0..2).map(::withBlanks)
    private val asymmetric = (0..1).map(::boundaries)
    private val singles = listOf(plainList, wrapped, unmarked, withSmileys, withImage)
    private val posts = blankLines + asymmetric.flatten() + singles.map { PostContent(listOf(it)) }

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
                LocalDensity provides Density(LocalDensity.current.density, settings.zoom),
                LocalIntrinsicMediaSizeCache provides cache,
                LocalMediaAttemptLedger provides ledger,
            ) {
                RedfaceTheme(reading = settings.reading.copy(postImageMaxWidth = PostImageMaxWidth.P100)) {
                    // Independent posts keep the outer trims and selection paths local to each sample.
                    Column(Modifier.width(212.dp).verticalScroll(rememberScrollState())) {
                        posts.forEach { PostRenderer(it, selectable = true) }
                    }
                }
            }
        }
    }

    @After
    fun resetLoader() {
        SingletonImageLoader.reset()
    }

    @Test
    fun `list boundaries honor blank lines and inline media without moving the hanging indent`() {
        val prose = compose.onAllNodes(SemanticsMatcher.keyIsDefined(PostRendererBodyColorKey), useUnmergedTree = true)
        for (case in PostTextCase.all) {
            settings = case
            val nodes = prose.fetchSemanticsNodes()
            assertEquals(label, posts.sumOf { it.blocks.size }, nodes.size)
            val iterator = nodes.iterator()
            val layouts = posts.associateWith { post ->
                post.blocks.map {
                    val node = iterator.next()
                    Prose(node.positionInRoot.y, node.postTextLayout())
                }
            }
            fun single(block: PostBlock.Paragraph) = layouts.getValue(PostContent(listOf(block))).single().layout

            val plain = single(plainList)
            case.assertBody(plain)
            val step = plain.getLineBaseline(1) - plain.getLineBaseline(0)
            blankLines.forEachIndexed { count, post -> assertBlanks(layouts.getValue(post), count, step) }
            asymmetric.forEachIndexed { count, samples ->
                samples.forEach { assertBoundaryStep(it, layouts.getValue(it), count, step) }
            }
            assertIndent(single(wrapped), single(unmarked))
            assertMedia(single(withSmileys), single(withImage), step)
        }
    }

    private fun assertBlanks(lines: List<Prose>, blanks: Int, step: Float) {
        val (before, list, after) = lines
        assertEquals(label, step, before.baseline(1) - before.baseline(0), 0f)
        assertEquals(label, step * (1 + blanks), list.baseline(0) - before.baseline(1), 0f)
        assertEquals(label, step, list.baseline(1) - list.baseline(0), 0f)
        assertEquals(label, step * (1 + blanks), after.baseline(0) - list.baseline(1), 0f)
        val texts = lines.map { it.layout.layoutInput.text }
        val captured = checkNotNull(capturePostExcerpt(texts, texts))
        assertEquals(listOf("/0", "/1", "/2"), captured.selection.ranges.map { it.path })
    }

    private fun assertBoundaryStep(post: PostContent, lines: List<Prose>, blanks: Int, step: Float) {
        val (left, right) = lines
        val before = post.blocks.first() as PostBlock.Paragraph
        val after = post.blocks.last()
        val message = "$label $before → $after, blanks=$blanks"
        val last = before.inlines.count { it == br } - blanks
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

    private fun assertIndent(layout: TextLayoutResult, cached: TextLayoutResult) {
        val second = layout.getLineForOffset(longItem.value.length + 1)
        assertTrue(label, second >= 2)
        val margin = with(layout.layoutInput.density) { (8f * settings.preset.factor).sp.toPx() }
        for (line in listOf(0, second)) {
            val textStart = layout.getHorizontalPosition(layout.getLineStart(line) + 2, true)
            // Android's line bounds include the leading margin. Compare actual character positions.
            assertEquals(label, margin, layout.getHorizontalPosition(layout.getLineStart(line), true), 1f)
            assertEquals(label, textStart, layout.getHorizontalPosition(layout.getLineStart(line + 1), true), 1f)
        }
        assertEquals(label, 0f, cached.getHorizontalPosition(cached.getLineStart(1), true), 0f)
    }

    private fun assertMedia(list: TextLayoutResult, photo: TextLayoutResult, step: Float) {
        val rect = checkNotNull(list.placeholderRects.first())
        assertEquals(label, 50.sp, list.layoutInput.placeholders.first().item.height)
        assertTrue(label, rect.top >= list.getLineBottom(0))
        assertTrue(label, rect.bottom <= list.getLineBottom(1))
        val rounding = with(list.layoutInput.density) { 0.5.sp.toPx() }
        assertEquals(label, step, list.getLineBaseline(2) - list.getLineBaseline(1), rounding)
        for (layout in listOf(list, photo)) {
            val right = checkNotNull(layout.placeholderRects.last()).right
            assertTrue("$label $right", right <= layout.layoutInput.constraints.maxWidth + 1f)
        }
    }

    private data class Prose(val top: Float, val layout: TextLayoutResult) {
        fun baseline(line: Int) = top + layout.getLineBaseline(line)
    }
}
