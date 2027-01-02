package fr.forumhfr.redface2.core.ui.post

import android.content.Context
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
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
import fr.forumhfr.redface2.core.domain.preferences.PostLineSpacing
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.math.ceil

/** #1830 — StaticLayout's reuse of line metrics is platform-dependent. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], qualifiers = "w360dp-h780dp-xxhdpi")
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
    private var settings by mutableStateOf(PostTextCase())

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
                LocalDensity provides Density(LocalDensity.current.density, settings.zoom),
                LocalIntrinsicMediaSizeCache provides cache,
                LocalMediaAttemptLedger provides ledger,
            ) {
                RedfaceTheme(reading = settings.reading) {
                    if (settings.spacing == PostLineSpacing.NORMAL) {
                        assertSame(MaterialTheme.typography.bodyMedium, postBodyStyle())
                    }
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
    fun `metric runs preserve text selection links inline content and nested style precedence`() {
        val inlines = listOf(
            PostInline.Strong(listOf(PostInline.Text("some words "), tall)),
            PostInline.Link("https://example.org", listOf(PostInline.Text(" a link "))),
            image.copy(description = "two words"),
        )
        val nested = SpanStyle(color = Color.Blue, letterSpacing = 2.sp, fontSize = 23.sp)
        val source = buildAnnotatedString {
            withStyle(nested) { append(buildInlineText(inlines, TextLinkStyles(), imageAlt = "image")) }
        }.withPostSelectionBlock(PostSelectionBlock("body"))
        val result = source.withLineMetricRuns(0.25.sp, Locale.FRANCE)

        assertEquals(source.text, result.text)
        assertEquals(source.getStringAnnotations(0, source.length), result.getStringAnnotations(0, result.length))
        assertEquals(source.getLinkAnnotations(0, source.length), result.getLinkAnnotations(0, result.length))
        assertEquals(selectedPostPlainText(listOf(source)), selectedPostPlainText(listOf(result)))
        val media = result.getStringAnnotations("androidx.compose.foundation.text.inlineContent", 0, result.length)
        assertEquals(collectInlineMedia(inlines).keys, media.map { it.item }.toSet())
        val runs = result.spanStyles.dropLast(source.spanStyles.size)
        assertTrue(runs.any { it.start == 0 })
        assertTrue(runs.all { it.item == SpanStyle(letterSpacing = 0.25.sp) })
        assertTrue(runs.none { run -> media.any { run.start < it.end && run.end > it.start } })
        assertEquals(source.spanStyles, result.spanStyles.takeLast(source.spanStyles.size))
    }

    @Test
    fun `a long paragraph limits metric runs to the first 400 characters and 400 after the smiley`() {
        val source = buildAnnotatedString {
            append("word ".repeat(500))
            appendPostSmiley("smile", ":)")
            append("word ".repeat(499) + "end")
        }
        assertEquals(5_000, source.length)
        val runs = source.withLineMetricRuns(0.25.sp, Locale.FRANCE).spanStyles
        assertEquals(80, runs.count { it.end <= 400 })
        assertEquals(80, runs.count { it.start >= 2_502 && it.end <= 2_902 })
        assertEquals(160, runs.size)
    }

    @Test
    fun `overlapping windows cover each word once and stop after a newline`() {
        val source = buildAnnotatedString {
            appendPostSmiley("first", ":)")
            append("one two ")
            appendPostSmiley("second", ":)")
            append("three four\nfive six")
        }
        val runs = source.withLineMetricRuns(0.25.sp, Locale.FRANCE).spanStyles
        assertEquals(listOf("one ", "two ", "three ", "four\n"), runs.map { source.text.substring(it.start, it.end) })
    }

    @Test
    fun `empty text and media at the end need no trailing run`() {
        val empty = AnnotatedString("")
        val only = buildAnnotatedString { appendPostSmiley("only", ":)") }
        assertEquals(empty, empty.withLineMetricRuns(0.25.sp, Locale.FRANCE))
        assertEquals(only, only.withLineMetricRuns(0.25.sp, Locale.FRANCE))
        val last = buildAnnotatedString {
            append("end ")
            append(only)
        }
        assertEquals(4, last.withLineMetricRuns(0.25.sp, Locale.FRANCE).spanStyles.single().end)
    }

    @Test
    fun `plain and inline media paragraphs share the selected baseline step and outer trim`() {
        val samples = explicitBreaks() + softWraps() + breaksAfterMedia()
        val plain = middle(PostInline.Text(":)"))
        // Measure every sample in the same post, with one traversal per combination.
        content = PostContent(listOf(plain) + samples.map { it.paragraph })
        val prose = compose.onAllNodes(SemanticsMatcher.keyIsDefined(PostRendererBodyColorKey), useUnmergedTree = true)
        val steps = mutableMapOf<PostTextCase, Float>()
        for (case in PostTextCase.all) {
            settings = case
            val layouts = prose.fetchSemanticsNodes().map { it.postTextLayout() }
            assertEquals(case.toString(), samples.size + 1, layouts.size)
            val reference = layouts.first()
            assertEquals(case.toString(), 5, reference.lineCount)
            case.assertBody(reference)
            steps[case] = reference.step(1)
            assertSpacing(reference, reference)
            samples.forEachIndexed { index, sample ->
                val layout = layouts[index + 1]
                assertEquals(case.toString(), case.lineHeight, layout.layoutInput.style.lineHeight)
                sample.verify(reference, layout)
            }
        }
        for ((case, normal) in steps) {
            if (case.spacing == PostLineSpacing.NORMAL) {
                assertTrue(case.toString(), steps.getValue(case.copy(spacing = PostLineSpacing.TIGHT)) < normal)
                assertTrue(case.toString(), steps.getValue(case.copy(spacing = PostLineSpacing.AIRY)) > normal)
            }
        }
    }

    private class Sample(
        val paragraph: PostBlock.Paragraph,
        val verify: (TextLayoutResult, TextLayoutResult) -> Unit,
    )

    private fun paragraph(vararg inlines: PostInline) = PostBlock.Paragraph(inlines.toList())

    private fun middle(inline: PostInline) =
        paragraph(PostInline.Text("one\ntwo\na "), inline, PostInline.Text(" b\nfour\nfive"))

    private fun explicitBreaks() = buildList {
        for (media in listOf(smile, jap, micro, image, tall)) {
            add(Sample(middle(media)) { plain, layout ->
                assertEquals("$settings $media", plain.lineCount, layout.lineCount)
                assertSpacing(plain, layout, 2 to media)
                if (media != jap && media != tall) {
                    assertEquals("$settings $media", plain.size.height, layout.size.height)
                }
            })
        }
        val lines = PostInline.Text("one\ntwo\nthree\nfour")
        val br = PostInline.LineBreak
        add(Sample(paragraph(tall, br, lines)) { plain, layout -> assertSpacing(plain, layout, 0 to tall) })
        add(Sample(paragraph(lines, br, tall)) { plain, layout -> assertSpacing(plain, layout, 4 to tall) })
        add(Sample(paragraph(lines, br, tall, br, tall, br, lines)) { plain, layout ->
            assertSpacing(plain, layout, 4 to tall, 5 to tall)
        })
    }

    private fun softWraps() = buildList {
        // Only a new window can repair a line beyond the first 400 characters.
        val before = PostInline.Text("some words ".repeat(40))
        val after = PostInline.Text(" some words".repeat(18))
        add(Sample(paragraph(before, PostInline.Text(":)"), after)) { plain, text ->
            assertTrue(settings.toString(), text.lineCount > 5)
            assertTrue(settings.toString(), text.layoutInput.text.spanStyles.isEmpty())
            assertSpacing(plain, text)
        })
        for (media in listOf(smile, jap, tall, image)) {
            add(Sample(paragraph(before, media, after)) { plain, layout ->
                val line = layout.mediaLines().single()
                assertTrue("$settings needs text on both sides", line >= 2 && line + 2 < layout.lineCount)
                assertSpacing(plain, layout, line to media)
            })
        }
        val bold = PostInline.Strong(listOf(before, tall, after))
        add(Sample(paragraph(bold)) { plain, layout ->
            assertSpacing(plain, layout, layout.mediaLines().single() to tall)
        })
        add(Sample(paragraph(tall, after)) { plain, layout -> assertSpacing(plain, layout, 0 to tall) })
        val url = "https://www.hardware.fr/articles/" + "abcdef".repeat(30)
        val address = paragraph(PostInline.Text("some words "), tall, PostInline.Text(" $url"), after)
        add(Sample(address) { plain, layout -> assertSpacing(plain, layout, 0 to tall) })
        add(Sample(paragraph(before, tall, after, tall, after)) { plain, pair ->
            val (first, second) = pair.mediaLines()
            assertTrue(settings.toString(), second >= first + 3 && second + 2 < pair.lineCount)
            assertSpacing(plain, pair, first to tall, second to tall)
        })
    }

    private fun breaksAfterMedia() = buildList {
        for (media in listOf(smile, micro, image)) {
            val middle = paragraph(PostInline.Text("one\ntwo\na "), media, PostInline.Text("\nfour\nfive"))
            add(Sample(middle) { plain, layout -> assertSpacing(plain, layout, 2 to media) })
            val first = paragraph(media, PostInline.Text("\ntwo\nthree\nfour\nfive"))
            add(Sample(first) { plain, layout -> assertSpacing(plain, layout, 0 to media) })
            val last = paragraph(PostInline.Text("one\ntwo\nthree\nfour\n"), media)
            add(Sample(last) { plain, layout -> assertSpacing(plain, layout, 4 to media) })
        }
    }

    @Test
    @Config(sdk = [29, 34], qualifiers = "w1280dp-h800dp-land-xxhdpi")
    fun `the window spans a landscape tablet line even with narrow letters at preset S`() {
        settings = PostTextCase(preset = FontScalePreference.S)
        val plain = render(middle(PostInline.Text(":)")))
        val narrow = PostInline.Text("i ".repeat(650))
        val layout = render(paragraph(narrow, tall, narrow))
        // Full-width compact cards still inset their body by 10 dp on each side.
        val column = with(layout.layoutInput.density) { 1_260.dp.roundToPx() }
        assertTrue(settings.toString(), layout.layoutInput.constraints.maxWidth >= column)
        for (line in 0 until layout.lineCount) {
            assertTrue("$settings line $line", layout.getLineEnd(line) - layout.getLineStart(line) < 400)
        }
        assertSpacing(plain, layout, layout.mediaLines().single() to tall)
    }

    @Test
    fun `fixed and code blocks retain their original line height and baselines`() {
        val fixed = "fixed\nblock"
        val code = "code\nblock"
        content = PostContent(listOf(PostBlock.Fixed(fixed), PostBlock.CodeBlock(code, language = null)))
        for (spacing in PostLineSpacing.entries) {
            settings = PostTextCase(spacing = spacing)
            for (text in listOf(fixed, code)) {
                val layout = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().postTextLayout()
                assertEquals(20.sp, layout.layoutInput.style.lineHeight)
                assertEquals(with(layout.layoutInput.density) { 20.sp.toPx() }, layout.step(1), 0f)
            }
        }
    }

    @Test
    fun `wrapped text on both sides of block images keeps the plain layout`() {
        for (spacing in PostLineSpacing.entries) {
            settings = PostTextCase(spacing = spacing)
            assertProseAroundBlockImages()
        }
    }

    private fun assertProseAroundBlockImages() {
        val words = PostInline.Text("some words ".repeat(18).trim())
        val plain = render(paragraph(words))
        settings.assertBody(plain)
        assertTrue(plain.lineCount > 3)
        content = PostContent(
            listOf(PostBlock.Paragraph(listOf(words, PostInline.LineBreak, image, image, PostInline.LineBreak, words))),
        )
        val around = mutableListOf<TextLayoutResult>()
        val prose = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(PostRendererBodyColorKey), useUnmergedTree = true,
        )
        prose.assertCountEquals(2)
        for (index in 0..1) prose[index].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(around) }
        for (layout in around) {
            assertEquals(plain.size.height, layout.size.height)
            for (line in 0 until plain.lineCount) {
                assertEquals(plain.getLineBaseline(line), layout.getLineBaseline(line), 0f)
                assertEquals(plain.lineHeight(line), layout.lineHeight(line), 0f)
            }
        }
    }

    private fun render(block: PostBlock.Paragraph): TextLayoutResult {
        content = PostContent(listOf(block))
        return compose.onNode(SemanticsMatcher.keyIsDefined(PostRendererBodyColorKey), useUnmergedTree = true)
            .fetchSemanticsNode().postTextLayout()
    }

    private fun TextLayoutResult.mediaLines() = layoutInput.placeholders.map { getLineForOffset(it.start) }

    private fun TextLayoutResult.step(line: Int) = getLineBaseline(line) - getLineBaseline(line - 1)

    private fun TextLayoutResult.lineHeight(line: Int) = getLineBottom(line) - getLineTop(line)

    private fun TextLayoutResult.assertMediaBounds(index: Int, line: Int, inline: PostInline) {
        val label = "$settings $inline line $line"
        // A wrong placeholder must fail here, never grant itself permission to grow the line.
        val expected = with(layoutInput.density) {
            when (inline) {
                is PostInline.Smiley -> sizes.getValue(requireNotNull(inline.imageUrl)).height.sp
                image -> 12.dp.toSp() // At xxhdpi the 12 px bitmap scales to 36 px regardless of font scale.
                else -> error("Unexpected inline $inline")
            }
        }
        assertEquals(label, expected, layoutInput.placeholders[index].item.height)
        val rect = requireNotNull(placeholderRects[index]) { label }
        assertEquals(label, with(layoutInput.density) { ceil(expected.toPx()) }, rect.height, 0f)
        assertTrue("$label too short", lineHeight(line) >= rect.height)
        val previousBottom = if (line == 0) 0f else getLineBottom(line - 1)
        assertTrue("$label overlaps", rect.top >= previousBottom)
        assertTrue("$label overflows", rect.bottom <= getLineBottom(line))
    }

    private fun assertSpacing(
        plain: TextLayoutResult,
        layout: TextLayoutResult,
        vararg media: Pair<Int, PostInline>,
    ) {
        val label = "$settings ${media.toList()}"
        val step = plain.step(1)
        val halfSp = with(layout.layoutInput.density) { 0.5.sp.toPx() }
        assertEquals(label, media.map { it.first }, layout.mediaLines())
        media.forEachIndexed { index, (line, inline) -> layout.assertMediaBounds(index, line, inline) }
        // Trim.Both removes the leading above the first line and below the last one.
        val firstLine = plain.size.height - (plain.lineCount - 1) * step
        val expected = FloatArray(layout.lineCount) { if (it == 0) firstLine else step }
        media.forEachIndexed { index, (line, _) ->
            expected[line] = maxOf(expected[line], requireNotNull(layout.placeholderRects[index]).height)
        }
        // A newline right after a sprite is measured alone: its descent can differ by a fraction of an sp
        // (at S, 1 px at 1x and 2 px at 2x). Stretched lines show the same rounding.
        val loneBreaks = layout.layoutInput.placeholders
            .filter { layout.layoutInput.text.text.getOrNull(it.end) == '\n' }
            .map { layout.getLineForOffset(it.start) }
        for (line in 0 until layout.lineCount) {
            val message = "$label line $line"
            val around = (line - 1).coerceAtLeast(0)..line
            val rounding = if (around.any { expected[it] > step || it in loneBreaks }) halfSp else 0f
            if (line > 0) assertEquals(message, expected[line], layout.step(line), rounding)
            // Plain prose splits its leading around the glyphs: only its baselines compare to these heights.
            // A small sprite alone on the trimmed first line takes the lone newline's own height (4 px more at S).
            val spriteAlone = line == 0 && line in loneBreaks && expected[line] <= step
            if (media.isNotEmpty() && !spriteAlone) {
                assertEquals(message, expected[line], layout.lineHeight(line), rounding)
            }
        }
    }
}
