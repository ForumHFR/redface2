package fr.forumhfr.redface2.core.ui.post

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.test.FakeImageLoaderEngine
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.LightSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.theme.DisplayMetrics
import fr.forumhfr.redface2.core.ui.theme.LocalDisplayMetrics
import fr.forumhfr.redface2.core.ui.theme.RedfaceAmoledColorScheme
import fr.forumhfr.redface2.core.ui.theme.RedfaceLightColorScheme
import fr.forumhfr.redface2.core.ui.theme.egoHighlightColors
import fr.forumhfr.redface2.core.ui.theme.withAdjustableDarkSurface
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #1042 — invariants owned by the shared reading card rather than either feature adapter: its
 * neutral host needs only identity + body, footer presence alone controls the bottom gutter,
 * signatures stay gated/subdued/colour-neutral, and a missing image callback leaves images inert.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class ReadingPostCardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before
    fun installFakeImageLoader() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val engine = FakeImageLoaderEngine.Builder()
            .intercept(IMAGE_URL, ColorImage(0xFF1565C0.toInt(), width = 400, height = 300))
            .build()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(context).components { add(engine) }.build())
    }

    @Test
    fun `neutral card renders identity and body without optional capabilities or slots`() {
        composeTestRule.setContent {
            TestTheme {
                ReadingPostCard(
                    post = samplePost(
                        content = paragraph(BODY_TEXT),
                        signature = paragraph(SIGNATURE_TEXT),
                    ),
                    identity = { Text(IDENTITY_TEXT) },
                )
            }
        }

        composeTestRule.onNodeWithText(IDENTITY_TEXT).assertIsDisplayed()
        composeTestRule.onNodeWithText(BODY_TEXT).assertIsDisplayed()
        // The neutral presentation hides signatures and no absent slot emits a placeholder.
        composeTestRule.onNodeWithText(SIGNATURE_TEXT).assertDoesNotExist()
        composeTestRule.onNodeWithTag(READING_POST_SIGNATURE_DIVIDER_TAG, useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun `body owns the exact bottom gutter only while the footer slot is absent`() {
        val footerPresent = mutableStateOf(false)
        composeTestRule.setContent {
            TestTheme {
                CompositionLocalProvider(LocalDisplayMetrics provides TEST_METRICS) {
                    val footer: (@Composable () -> Unit)? = if (footerPresent.value) {
                        {}
                    } else {
                        null
                    }
                    ReadingPostCard(
                        post = samplePost(content = paragraph(BODY_TEXT)),
                        identity = { Text(IDENTITY_TEXT) },
                        modifier = Modifier.testTag(CARD_TAG),
                        footer = footer,
                    )
                }
            }
        }

        val heightWithoutFooter = composeTestRule
            .onNodeWithTag(CARD_TAG, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.height

        composeTestRule.runOnIdle { footerPresent.value = true }

        val heightWithFooter = composeTestRule
            .onNodeWithTag(CARD_TAG, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.height
        with(composeTestRule.density) {
            assertEquals(
                "an empty footer must remove exactly cardBodyBottom from the body",
                TEST_METRICS.cardBodyBottom.value,
                (heightWithoutFooter - heightWithFooter).toDp().value,
                DP_TOLERANCE,
            )
        }
    }

    @Test
    fun `signature renders below a divider and without author colours`() {
        composeTestRule.setContent {
            TestTheme {
                ReadingPostCard(
                    post = samplePost(
                        content = colouredParagraph(BODY_TEXT),
                        signature = colouredParagraph(SIGNATURE_TEXT),
                    ),
                    identity = { Text(IDENTITY_TEXT) },
                    presentation = ReadingPostCardPresentation(showSignature = true),
                )
            }
        }

        composeTestRule.onNodeWithTag(READING_POST_SIGNATURE_DIVIDER_TAG, useUnmergedTree = true)
            .assertExists()
        val body = composeTestRule.onNodeWithText(BODY_TEXT, useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.Text].single()
        val signature = composeTestRule.onNodeWithText(SIGNATURE_TEXT, useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.Text].single()

        assertTrue(
            "the body must keep its author colour",
            body.spanStyles.any { it.item.color != Color.Unspecified },
        )
        assertFalse(
            "the signature provider must drop author colours",
            signature.spanStyles.any { it.item.color != Color.Unspecified },
        )
        // A pin of the CONSTANT, not proof of rendering: `Modifier.alpha` leaves no semantics to
        // assert on and this test does not capture a screenshot, so an accidental edit of the
        // historical 0.7f is what this line catches — nothing more.
        assertEquals("historical signature alpha", 0.7f, READING_POST_SIGNATURE_ALPHA, 0f)
    }

    @Test
    fun `only the signature link gets extra contrast on raised dark surfaces`() {
        fun linkedParagraph(text: String): PostContent {
            val link = PostInline.Link(url = "https://forum.hardware.fr", children = listOf(PostInline.Text(text)))
            return PostContent(listOf(PostBlock.Paragraph(inlines = listOf(link))))
        }
        val body = linkedParagraph(BODY_TEXT)
        val signature = linkedParagraph(SIGNATURE_TEXT)
        val red = ThemeColorPreferences(
            accent = ThemeAccent.Preset(AccentPreset.ROUGE_REDFACE1),
            lightSurfaceTone = LightSurfaceTone.MATERIAL_TINTED,
        )
        val dark = mutableStateOf(false)
        val preferences = mutableStateOf(red)
        val moderation = mutableStateOf(false)
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = dark.value, themeColorPreferences = preferences.value) {
                ReadingPostCard(
                    post = samplePost(body, signature, isModerationPost = moderation.value),
                    identity = { Text(IDENTITY_TEXT) },
                    presentation = ReadingPostCardPresentation(showSignature = true),
                )
            }
        }

        fun assertLinks(bodyInk: Color, signatureInk: Color = bodyInk) {
            composeTestRule.onNodeWithText(BODY_TEXT, useUnmergedTree = true)
                .assert(SemanticsMatcher.expectValue(PostRendererLinkColorKey, bodyInk))
            composeTestRule.onNodeWithText(SIGNATURE_TEXT, useUnmergedTree = true)
                .assert(SemanticsMatcher.expectValue(PostRendererLinkColorKey, signatureInk))
        }
        assertLinks(Color(0xFFC62828))
        composeTestRule.runOnIdle { preferences.value = red.copy(lightSurfaceTone = LightSurfaceTone.REDFACE1_GRAY) }
        assertLinks(Color(0xFFBE2626))
        composeTestRule.runOnIdle { dark.value = true }
        assertLinks(Color(0xFFFF8A80))
        composeTestRule.runOnIdle { preferences.value = red.copy(darkSurfaceTone = DarkSurfaceTone.AMOLED) }
        val primary = Color(0xFFFF988F)
        assertLinks(primary)
        for (level in listOf(0, 1, 34, 0, 18)) {
            composeTestRule.runOnIdle {
                preferences.value = red.copy(darkSurfaceTone = DarkSurfaceTone.Adjustable(level, tinted = true))
            }
            assertLinks(primary, if (level == 0) primary else Color(0xFFFFABA3))
        }
        composeTestRule.runOnIdle { moderation.value = true }
        assertLinks(moderationHighlightColors(Color.Black, 18).linkColor)
    }

    @Test
    fun `image stays inert when no long press capability is supplied`() {
        composeTestRule.setContent {
            TestTheme {
                ReadingPostCard(
                    post = samplePost(
                        content = PostContent(
                            blocks = listOf(PostBlock.Image(url = IMAGE_URL, description = IMAGE_DESCRIPTION)),
                        ),
                    ),
                    identity = { Text(IDENTITY_TEXT) },
                )
            }
        }

        composeTestRule.onNodeWithContentDescription(IMAGE_DESCRIPTION)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
    }

    // #1112 — one resolved palette drives the RF1 three-tone card, header and quote surface; the
    // red moderation outline was dropped (invisible on the red card, redundant with the header).
    @Test
    fun `moderation post uses the RF1 body header sub-surface and draws no border`() {
        var expected = moderationHighlightColors(Color.White)
        composeTestRule.setContent {
            TestTheme {
                expected = moderationHighlightColors()
                ReadingPostCard(
                    post = samplePost(content = quoteContent(), isModerationPost = true),
                    identity = { moderationOverride -> ModerationTestBand(moderationOverride) },
                )
            }
        }

        assertShellColor(expected.bodyContainer)
        assertBandColor(expected.headerContainer)
        assertBandContentColor(expected.onModeration)
        composeTestRule.onNode(
            SemanticsMatcher.expectValue(PostCardShellContainerColorKey, expected.bodyContainer),
            useUnmergedTree = true,
        ).assert(SemanticsMatcher.keyNotDefined(PostCardShellBorderWidthKey))
        composeTestRule.onNodeWithTag(POST_RENDERER_QUOTE_CONTAINER_TAG, useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(PostRendererContainerColorKey, expected.subSurfaceContainer))
    }

    @Test
    fun `a normal post leaves the card and band free of the moderation tint`() {
        composeTestRule.setContent {
            TestTheme {
                ReadingPostCard(
                    post = samplePost(content = paragraph(BODY_TEXT), isModerationPost = false),
                    identity = { moderationOverride -> ModerationTestBand(moderationOverride) },
                )
            }
        }

        assertShellColor(RedfaceLightColorScheme.surfaceContainer)
        assertBandColor(RedfaceLightColorScheme.secondaryContainer)
        composeTestRule.onNode(
            SemanticsMatcher.expectValue(
                PostCardShellContainerColorKey,
                RedfaceLightColorScheme.surfaceContainer,
            ),
            useUnmergedTree = true,
        ).assert(SemanticsMatcher.keyNotDefined(PostCardShellBorderWidthKey))
    }

    // #874/#1112 R3 — a post that is somehow both EgoPost and a moderation row must not diverge:
    // EgoPost wins on the card AND the band override is suppressed, so the strip stays neutral.
    @Test
    fun `an EgoPost that is also a moderation row keeps blue on the card and a neutral band`() {
        var expectedEgoBlue = Color.Unspecified
        composeTestRule.setContent {
            TestTheme {
                expectedEgoBlue = egoHighlightColors().postContainer
                ReadingPostCard(
                    post = samplePost(content = paragraph(BODY_TEXT), isModerationPost = true),
                    presentation = ReadingPostCardPresentation(egoPostHighlighted = true),
                    identity = { moderationOverride -> ModerationTestBand(moderationOverride) },
                )
            }
        }

        assertShellColor(expectedEgoBlue)
        assertBandColor(RedfaceLightColorScheme.secondaryContainer)
        composeTestRule.onNode(
            SemanticsMatcher.expectValue(PostCardShellContainerColorKey, expectedEgoBlue),
            useUnmergedTree = true,
        ).assert(SemanticsMatcher.keyNotDefined(PostCardShellBorderWidthKey))
    }

    // #1878 — literal values: resolving them through the same function would hide a wrong theme lookup.
    @Test
    fun `the AMOLED theme paints the visible Ego blue and violet`() {
        var quote = Color.Unspecified
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = true, amoledTheme = true, dynamicColor = false) {
                quote = egoHighlightColors().quoteContainer
                ReadingPostCard(
                    post = samplePost(content = paragraph(BODY_TEXT)),
                    presentation = ReadingPostCardPresentation(egoPostHighlighted = true),
                    identity = { Text(IDENTITY_TEXT) },
                )
            }
        }

        assertShellColor(Color(0xFF1B2C4A))
        assertEquals(Color(0xFF2D234D), quote)
    }

    @Test
    fun `changing dark tones preserves an expanded own quote and updates the whole card`() {
        val tone = mutableStateOf<DarkSurfaceTone>(DarkSurfaceTone.MATERIAL_TINTED)
        val own = mutableStateOf(true)
        val content = PostContent(
            listOf(
                PostBlock.Spoiler("secret", paragraph("hidden")),
                PostBlock.CodeBlock("println(42)", "kotlin"),
                PostBlock.Quote("Reader", 42, 1, paragraph("A long quote. ".repeat(24))),
            ),
        )
        val post = samplePost(content, isModerationPost = true)
        composeTestRule.setContent {
            val preferences = ThemeColorPreferences(darkSurfaceTone = tone.value)
            RedfaceTheme(darkTheme = true, themeColorPreferences = preferences) {
                ReadingPostCard(
                    post = post,
                    identity = { ModerationTestBand(it) },
                    presentation = ReadingPostCardPresentation(
                        egoPostHighlighted = own.value,
                        egoQuoteCanonicalPseudo = "reader",
                    ),
                )
            }
        }

        assertContainer(POST_RENDERER_SPOILER_CONTAINER_TAG, Color(0xFF221919))
        composeTestRule.onNodeWithText("Déplier").performClick()
        for (level in listOf(0, 1, 18, 34, 0)) {
            composeTestRule.runOnIdle { tone.value = DarkSurfaceTone.Adjustable(level, tinted = false) }
            val ego = egoHighlightColors(Color.Black, level)
            assertShellColor(ego.postContainer)
            assertContainer(POST_RENDERER_QUOTE_CONTAINER_TAG, ego.quoteContainer)
            val palette = RedfaceAmoledColorScheme.withAdjustableDarkSurface(DarkSurfaceTone.Adjustable(level, false))
            assertContainer(POST_RENDERER_SPOILER_CONTAINER_TAG, palette.surfaceBright)
            assertContainer(POST_RENDERER_MONOSPACE_CONTAINER_TAG, palette.surfaceContainerHighest)
            composeTestRule.onNodeWithText("Replier").assertExists()
        }

        composeTestRule.runOnIdle {
            tone.value = DarkSurfaceTone.Adjustable(18, tinted = false)
            own.value = false
        }
        assertShellColor(Color(0xFF871616))
        assertBandColor(Color(0xFF6F0D0D))
        assertContainer(POST_RENDERER_QUOTE_CONTAINER_TAG, Color(0xFF791313))
        assertContainer(POST_RENDERER_SPOILER_CONTAINER_TAG, Color(0xFF791313))
        assertContainer(POST_RENDERER_MONOSPACE_CONTAINER_TAG, Color(0xFF791313))
        composeTestRule.onNodeWithText("Replier").assertExists()
    }

    private fun assertContainer(tag: String, expected: Color) {
        composeTestRule.onNodeWithTag(tag, useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(PostRendererContainerColorKey, expected))
    }

    @Test
    fun `multi-quote selection still draws its 2dp primary border on a moderation post`() {
        var expectedPrimary = Color.Unspecified
        composeTestRule.setContent {
            TestTheme {
                expectedPrimary = MaterialTheme.colorScheme.primary
                ReadingPostCard(
                    post = samplePost(content = paragraph(BODY_TEXT), isModerationPost = true),
                    presentation = ReadingPostCardPresentation(selected = true),
                    identity = { moderationOverride -> ModerationTestBand(moderationOverride) },
                )
            }
        }

        assertBorder(width = 2f, color = expectedPrimary)
    }

    // #1112 — with the moderation outline gone, a flat moderation post has no border to close it,
    // so the flat hairline draws exactly like any other flat post.
    @Test
    fun `flat moderation post draws the closing hairline now that it has no outline`() {
        composeTestRule.setContent {
            TestTheme {
                ReadingPostCard(
                    post = samplePost(content = paragraph(BODY_TEXT), isModerationPost = true),
                    presentation = ReadingPostCardPresentation(flat = true),
                    identity = { moderationOverride -> ModerationTestBand(moderationOverride) },
                )
            }
        }

        composeTestRule.onNodeWithTag(POST_CARD_SHELL_DIVIDER_TAG, useUnmergedTree = true)
            .assertExists()
    }

    @Test
    fun `moderation signature is opaque while a normal signature stays subdued`() {
        assertEquals(1f, readingPostSignatureAlpha(isModeration = true, adjustable = null), 0f)
        assertEquals(0.7f, readingPostSignatureAlpha(isModeration = false, adjustable = null), 0f)
    }

    @Test
    fun `badges and footer receive the same nullable reading local without changing slot structure`() {
        var badgeColors: ReadingContentColors? = null
        var footerColors: ReadingContentColors? = null
        val expected = moderationHighlightColors(Color.White)
        composeTestRule.setContent {
            TestTheme {
                ReadingPostCard(
                    post = samplePost(content = paragraph(BODY_TEXT), isModerationPost = true),
                    identity = { moderationOverride -> ModerationTestBand(moderationOverride) },
                    badges = {
                        badgeColors = LocalReadingContentColors.current
                        Text("badge")
                    },
                    footer = {
                        footerColors = LocalReadingContentColors.current
                        Text("footer")
                    },
                )
            }
        }

        val expectedReading = ReadingContentColors(
            onBody = expected.onModeration,
            onBodyVariant = expected.onModerationVariant,
            linkColor = expected.linkColor,
        )
        assertEquals(expectedReading, badgeColors)
        assertEquals(expectedReading, footerColors)
    }

    @Composable
    private fun ModerationTestBand(moderationOverride: ReadingPostHeaderColors?) {
        PostIdentityBand(
            containerColor = moderationOverride?.containerColor
                ?: MaterialTheme.colorScheme.secondaryContainer,
            contentColor = moderationOverride?.contentColor
                ?: MaterialTheme.colorScheme.onSecondaryContainer,
        ) { Text(IDENTITY_TEXT) }
    }

    private fun assertShellColor(expected: Color) {
        composeTestRule.onNode(
            SemanticsMatcher.expectValue(PostCardShellContainerColorKey, expected),
            useUnmergedTree = true,
        ).assertExists()
    }

    private fun assertBandColor(expected: Color) {
        composeTestRule.onNode(
            SemanticsMatcher.expectValue(PostIdentityBandContainerColorKey, expected),
            useUnmergedTree = true,
        ).assertExists()
    }

    private fun assertBandContentColor(expected: Color) {
        composeTestRule.onNode(
            SemanticsMatcher.expectValue(PostIdentityBandContentColorKey, expected),
            useUnmergedTree = true,
        ).assertExists()
    }

    private fun assertBorder(width: Float, color: Color) {
        composeTestRule.onNode(
            SemanticsMatcher.expectValue(PostCardShellBorderWidthKey, width),
            useUnmergedTree = true,
        ).assert(SemanticsMatcher.expectValue(PostCardShellBorderColorKey, SolidColor(color)))
    }

    @Composable
    private fun TestTheme(content: @Composable () -> Unit) {
        RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false, content = content)
    }

    private fun samplePost(
        content: PostContent,
        signature: PostContent? = null,
        isModerationPost: Boolean = false,
    ): Post = Post(
        numreponse = 1042,
        author = "Lecteur",
        date = Instant.EPOCH,
        content = content,
        avatarUrl = null,
        isEditable = false,
        isOwnPost = false,
        quotedAuthors = emptyList(),
        postIndex = null,
        signature = signature,
        isModerationPost = isModerationPost,
    )

    private fun paragraph(text: String): PostContent = PostContent(
        blocks = listOf(PostBlock.Paragraph(inlines = listOf(PostInline.Text(text)))),
    )

    private fun colouredParagraph(text: String): PostContent = PostContent(
        blocks = listOf(
            PostBlock.Paragraph(
                inlines = listOf(
                    PostInline.Color(
                        colorHex = "#CC0000",
                        children = listOf(PostInline.Text(text)),
                    ),
                ),
            ),
        ),
    )

    private fun quoteContent(): PostContent = PostContent(
        blocks = listOf(
            PostBlock.Quote(
                author = "Citation",
                numreponse = 1,
                page = 1,
                content = paragraph(BODY_TEXT),
            ),
        ),
    )

    private companion object {
        const val BODY_TEXT = "shared reading body"
        const val SIGNATURE_TEXT = "shared reading signature"
        const val IDENTITY_TEXT = "shared reading identity"
        const val IMAGE_DESCRIPTION = "shared reading image"
        const val IMAGE_URL = "https://rehost.diberie.com/Picture/Get/f/reading-card.png"
        const val CARD_TAG = "ReadingPostCardUnderTest"
        const val DP_TOLERANCE = 0.01f

        val TEST_METRICS = DisplayMetrics(
            cardBodyHorizontal = 12.dp,
            cardBodyTop = 10.dp,
            cardBodyBottom = 23.dp,
            cardHeaderVertical = 6.dp,
            cardBodyMinHeight = 0.dp,
            listRowVertical = 10.dp,
            postSpacing = 8.dp,
        )
    }
}
