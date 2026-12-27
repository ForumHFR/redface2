package fr.forumhfr.redface2.feature.messages

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.foundation.text.selection.LocalTextClassifierCoroutineContext
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.test.FakeImageLoaderEngine
import fr.forumhfr.redface2.core.domain.preferences.PostActionFormat
import fr.forumhfr.redface2.core.domain.preferences.PostActionPlacement
import fr.forumhfr.redface2.core.domain.preferences.PostActionPreferences
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.domain.editor.BbcodePreviewParser
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.messages.PrivateMessageThread
import fr.forumhfr.redface2.core.domain.messages.MessagesRepository
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPage
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPreview
import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.model.write.QuoteLocator
import fr.forumhfr.redface2.core.model.write.QuoteSelection
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.post.LocalQuoteSelectionPreviewParser
import fr.forumhfr.redface2.core.ui.post.POST_CARD_SHELL_DIVIDER_TAG
import fr.forumhfr.redface2.core.ui.post.PostCardShellContainerColorKey
import fr.forumhfr.redface2.core.ui.zoom.rememberPinchZoomState
import fr.forumhfr.redface2.feature.messages.NoopShadowMagnifier
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.time.Instant
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #1041 — characterization of the complete, state-hoisted private-thread surface before the shared
 * reading-card refactor. These assertions pin the CURRENT MP composition: subject/correspondent
 * chrome, one ordered card per message, top-bar picker and bottom page-FAB cluster, and the anonymous
 * placeholder. #1050 adds the mounted full-width sequence, hot signature presentation and internal
 * LazyListState anchor proofs without weakening those default-path assertions. #509/#1050 adds the
 * blacklist placeholder, page-local reveal and blocked-quote provider contracts. #1102/#1117
 * extend the message-interaction inventory with the explicit menu and footer targets; #1103 then
 * proves the list-level double-tap arbiter against every real card target, including links/images.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
// Robolectric's platform magnifier popup never obtains a Surface; use the no-op shadow.
@Config(
    sdk = [34],
    qualifiers = "w360dp-h780dp-xxhdpi",
    shadows = [NoopShadowMagnifier::class],
)
class PrivateMessageThreadContentTest {

    @get:Rule
    val compose = createComposeRule()

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before
    fun installFakeImageLoader() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = FakeImageLoaderEngine.Builder()
            .intercept(GESTURE_IMAGE_URL, ColorImage(0xFF1565C0.toInt(), width = 400, height = 300))
            .build()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(context).components { add(engine) }.build())
    }

    @Test
    fun `content renders the header ordered message list page pill and FAB cluster`() {
        setContent(
            mode = PrivateMessageThreadUiState.Mode.Content(
                thread = PrivateMessageThread(
                    threadId = THREAD_ID,
                    subject = "Sujet caracterise",
                    correspondent = "Correspondant",
                    messages = listOf(
                        message(101, "Alpha", "Premier message"),
                        message(102, "Beta", "Deuxieme message"),
                        message(103, "Gamma", "Troisieme message"),
                    ),
                    page = 2,
                    totalPages = 4,
                    canReply = true,
                ),
                source = PrivateMessageThreadPage.Source.NETWORK,
            ),
            page = 2,
            totalPages = 4,
        )

        compose.onNodeWithText("Sujet caracterise").assertIsDisplayed()
        compose.onNodeWithText("Correspondant").assertIsDisplayed()

        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        compose.onAllNodes(heading, useUnmergedTree = true).assertCountEquals(3)
        val authorTops = listOf("Alpha", "Beta", "Gamma").map { author ->
            compose.onNode(heading.and(hasText(author)), useUnmergedTree = true)
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInRoot
                .top
        }
        assertTrue(
            "messages must stay oldest-first in the LazyColumn",
            authorTops.zipWithNext().all { (a, b) -> a < b },
        )

        listOf("Premier message", "Deuxieme message", "Troisieme message").forEach { body ->
            compose.onNodeWithText(body).assertIsDisplayed()
        }

        compose.onNodeWithText("Page 2 / 4").assertIsDisplayed()
        compose.onNodeWithContentDescription("Page précédente").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithContentDescription("Page suivante").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText("Précédent").assertDoesNotExist()
        compose.onNodeWithText("Suivant").assertDoesNotExist()
    }

    @Test
    fun `historical page FAB preference hides only page controls`() {
        mountState(
            state = contentState(
                messages = listOf(message(101, "Alpha", "Corps du MP")),
                page = 2,
                totalPages = 4,
                canReply = true,
            ).copy(showPageFabs = false),
        )

        compose.onNodeWithContentDescription("Page précédente").assertDoesNotExist()
        compose.onNodeWithContentDescription("Page suivante").assertDoesNotExist()
        // Assert the actual affordance rather than ExtendedFAB's animated Text leaf: the leaf can
        // exist with transient zero bounds while the complete clickable surface is already placed.
        compose.onNode(
            hasClickAction() and hasAnyDescendant(hasText("Répondre")),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        compose.onNodeWithText("Page 2 / 4").assertIsDisplayed()
    }

    @Test
    fun `page chrome refuses selection while a landing owns the list`() {
        var selectionCount = 0
        val state = contentState(
            messages = listOf(message(201, "Alpha", "Page deux")),
            page = 2,
            totalPages = 4,
        ).copy(
            pageLanding = PrivateMessagePageLanding.Top(
                generation = 1,
                account = "xaat",
                page = 2,
            ),
        )
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state,
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS.copy(
                        onSelectPage = { _, _ -> selectionCount += 1 },
                    ),
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Page précédente").performClick()

        assertEquals(0, selectionCount)
    }

    @Test
    fun `page FAB taps and long presses each dispatch exactly one bounded target with an anchor`() {
        val selections = mutableListOf<Pair<Int, PrivateMessageScrollAnchor?>>()
        mountState(
            state = contentState(
                messages = listOf(message(201, "Alpha", "Page deux")),
                page = 2,
                totalPages = 4,
            ),
            callbacks = NO_OP_CALLBACKS.copy(
                onSelectPage = { page, anchor -> selections += page to anchor },
            ),
        )
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Page précédente").performClick()
        compose.onNodeWithContentDescription("Page suivante").performClick()
        compose.onNodeWithContentDescription("Page précédente").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Page suivante").performTouchInput { longClick() }

        assertEquals(listOf(1, 3, 1, 4), selections.map { it.first })
        assertTrue("every chrome action must capture the aligned departure anchor", selections.all {
            it.second != null
        })
    }

    @Test
    fun `page picker ignores out of bounds and current targets then dispatches one valid target`() {
        val selectedPages = mutableListOf<Int>()
        mountState(
            state = contentState(
                messages = listOf(message(201, "Alpha", "Page deux")),
                page = 2,
                totalPages = 4,
            ),
            callbacks = NO_OP_CALLBACKS.copy(
                onSelectPage = { page, _ -> selectedPages += page },
            ),
        )
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Page 2 sur 4").performClick()
        val jumpField = compose.onNode(hasSetTextAction())
        jumpField.performTextReplacement("9")
        compose.onNodeWithText("Y aller").performClick()
        jumpField.performTextReplacement("2")
        compose.onNodeWithText("Y aller").performClick()
        assertEquals(emptyList<Int>(), selectedPages)

        jumpField.performTextReplacement("3")
        compose.onNodeWithText("Y aller").performClick()
        compose.waitForIdle()

        assertEquals(listOf(3), selectedPages)
        compose.onNodeWithText("Aller à une page").assertDoesNotExist()
    }

    @Test
    fun `an in-flight switch disarms the pill picker and both page FABs`() {
        val selectedPages = mutableListOf<Int>()
        val state = mutableStateOf(
            contentState(
                messages = listOf(message(101, "Alice", "Corps du MP")),
                page = 2,
                totalPages = 4,
            ),
        )
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state.value,
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS.copy(
                        onSelectPage = { page, _ -> selectedPages += page },
                    ),
                )
            }
        }

        compose.onNodeWithContentDescription("Page 2 sur 4").performClick()
        compose.runOnIdle { state.value = state.value.copy(isRefreshing = true) }
        compose.waitForIdle()

        compose.onNodeWithText("Première page").assertIsNotEnabled()
        compose.onNodeWithText("Dernière page").assertIsNotEnabled()
        compose.onNodeWithText("Y aller").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Page 2 sur 4, actualisation en cours")
            .assertIsNotEnabled()
        compose.onNodeWithContentDescription("Page précédente").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Page suivante").assertIsNotEnabled()
        assertEquals(emptyList<Int>(), selectedPages)
    }

    // Native text metrics keep the observable single-line and complete-pill contracts reliable.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `at 360 dp and large font the complete MultiMP subtitle fits left of the complete page pill`() {
        val subjectText = "Sujet très long qui doit rester sur la première ligne"
        val subtitleText = "Interlocuteurs multiples"
        val pagePosition = "Page 987 / 1234"
        mountState(state = multiRecipientState(subjectText), fontScale = 2f)

        val subject = compose.onNodeWithText(subjectText).assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val subtitle = compose.onNodeWithText(subtitleText).assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val pill = compose.onNodeWithText(pagePosition).assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertTrue("the subject must remain on the first line", subject.bottom <= subtitle.top)
        assertTrue("the weighted subtitle must stay left of the page pill", subtitle.right <= pill.left)

        val subtitleLayout = textLayout(subtitleText)
        assertEquals(1, subtitleLayout.lineCount)

        // Coverage gap for the follow-up issue: overflow must ellipsize the subtitle, never the pill,
        // but isLineEllipsized reports false here with 139 px available for 183 px requested.

        val pillLayout = textLayout(pagePosition)
        assertEquals(1, pillLayout.lineCount)
        assertTrue("the page pill must not ellipsize", !pillLayout.isLineEllipsized(0))
        assertEquals(pagePosition.length, pillLayout.getLineEnd(0, visibleEnd = true))
    }

    @Test
    fun `message child target inventory has explicit actions and no card long click`() {
        val state = contentState(
            messages = listOf(
                message(101, "Alice", "Texte à copier").copy(
                    quoteRef = 4,
                    profileId = 7,
                ),
            ),
            canReply = true,
        )
        mountState(
            state = state,
            callbacks = NO_OP_CALLBACKS.copy(onQuote = {}, onToggleMultiQuote = {}),
        )

        compose.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick),
            useUnmergedTree = true,
        ).assertDoesNotExist()
        compose.onNode(hasText("Alice").and(hasClickAction()), useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Ajouter à la citation multiple").assertIsDisplayed()
        compose.onNodeWithText("Citer").assertIsDisplayed()
        compose.onNodeWithContentDescription("Options du message")
            .assertIsDisplayed()
            .performClick()

        compose.onNodeWithText("Copier le texte").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText("Masquer cet utilisateur").assertIsDisplayed()
        compose.onNodeWithText("Copier le lien de ce post").assertDoesNotExist()
        compose.onNodeWithText("Ouvrir dans le navigateur").assertDoesNotExist()

        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        compose.onAllNodes(heading, useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun `double tap on a visible message refreshes exactly once confirms and shows shared indicator`() {
        var refreshCount = 0
        val haptics = RecordingHapticFeedback()
        val state = mutableStateOf(
            contentState(messages = listOf(message(101, "Alice", "Surface libre"))),
        )
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                    PrivateMessageThreadContent(
                        state = state.value,
                        isMultiRecipientHint = false,
                        callbacks = NO_OP_CALLBACKS.copy(
                            onRefresh = {
                                refreshCount += 1
                                state.value = state.value.copy(isRefreshing = true)
                            },
                        ),
                    )
                }
            }
        }

        doubleTapThreadAt(freeVisibleCardPosition())

        assertEquals(1, refreshCount)
        assertEquals(listOf(HapticFeedbackType.Confirm), haptics.events)
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_REFRESH_INDICATOR_TAG).assertIsDisplayed()
    }

    @Test
    fun `double tap inside selectable quote text is consumed and never refreshes`() {
        var refreshCount = 0
        val quotingMessage = message(102, "Bob", "Réponse").copy(
            content = PostContent(
                blocks = listOf(
                    PostBlock.Quote(
                        author = "Alice",
                        numreponse = 101,
                        page = 3,
                        content = PostContent(
                            blocks = listOf(
                                PostBlock.Paragraph(
                                    inlines = listOf(PostInline.Text("Corps de citation")),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        mountState(
            state = contentState(messages = listOf(quotingMessage)),
            callbacks = NO_OP_CALLBACKS.copy(onRefresh = { refreshCount += 1 }),
        )

        compose.onNodeWithText("Corps de citation").performTouchInput { doubleClick() }

        // ReadingPostCard's SelectionContainer consumes word selection before the list detector.
        assertEquals(0, refreshCount)
    }

    @Test
    fun `double tap in a list interstice refreshes exactly once`() {
        var refreshCount = 0
        mountState(
            state = contentState(
                messages = listOf(
                    message(101, "Alice", "Premier message"),
                    message(102, "Bob", "Deuxième message"),
                ),
            ),
            callbacks = NO_OP_CALLBACKS.copy(onRefresh = { refreshCount += 1 }),
        )

        val cardBounds = visibleCardBounds()
        val readerBounds = compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG)
            .fetchSemanticsNode().boundsInRoot
        val interstice = Offset(
            x = readerBounds.center.x - readerBounds.left,
            y = (cardBounds[0].bottom + cardBounds[1].top) / 2f - readerBounds.top,
        )
        doubleTapThreadAt(interstice)

        assertEquals(1, refreshCount)
    }

    @Test
    fun `double tap on hidden placeholder free surface refreshes exactly once`() {
        var refreshCount = 0
        mountState(
            state = contentState(
                messages = listOf(message(101, "Alice", "Secret")),
                hiddenNumreponses = setOf(101),
                blockedAuthorsAddedAt = mapOf("alice" to 1L),
            ),
            callbacks = NO_OP_CALLBACKS.copy(onRefresh = { refreshCount += 1 }),
        )

        doubleTapThreadAt(hiddenCardFreePosition("Alice"))

        assertEquals(1, refreshCount)
        compose.onNodeWithText("Post de Alice masqué").assertIsDisplayed()
        compose.onNodeWithText("Secret").assertDoesNotExist()
    }

    @Test
    fun `second hidden-placeholder tap consumed by reveal reveals only and never refreshes`() {
        var refreshCount = 0
        val haptics = RecordingHapticFeedback()
        mountState(
            state = contentState(
                messages = listOf(message(101, "Alice", "Secret révélé")),
                hiddenNumreponses = setOf(101),
                blockedAuthorsAddedAt = mapOf("alice" to 1L),
            ),
            callbacks = NO_OP_CALLBACKS.copy(onRefresh = { refreshCount += 1 }),
            hapticFeedback = haptics,
        )

        val readerBounds = compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG)
            .fetchSemanticsNode().boundsInRoot
        val revealBounds = compose.onNodeWithText("Afficher").fetchSemanticsNode().boundsInRoot
        val firstTap = Offset(
            x = revealBounds.left - readerBounds.left - HIDDEN_TARGET_NEARBY_INSET_PX,
            y = revealBounds.center.y - readerBounds.top,
        )
        val secondTap = Offset(
            x = revealBounds.center.x - readerBounds.left,
            y = revealBounds.center.y - readerBounds.top,
        )
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            down(0, firstTap)
            up(0)
            advanceEventTime(100)
            down(0, secondTap)
            up(0)
        }
        compose.waitForIdle()

        assertEquals(0, refreshCount)
        assertTrue(haptics.events.isEmpty())
        compose.onNodeWithText("Secret révélé").assertIsDisplayed()
        compose.onNodeWithText("Post de Alice masqué").assertDoesNotExist()
    }

    @Test
    fun `hidden-placeholder menu consumes double tap and never refreshes`() {
        var refreshCount = 0
        val haptics = RecordingHapticFeedback()
        mountState(
            state = contentState(
                messages = listOf(message(101, "Alice", "Secret")),
                hiddenNumreponses = setOf(101),
                blockedAuthorsAddedAt = mapOf("alice" to 1L),
            ),
            callbacks = NO_OP_CALLBACKS.copy(onRefresh = { refreshCount += 1 }),
            hapticFeedback = haptics,
        )

        compose.onNodeWithContentDescription("Options du message")
            .performTouchInput { doubleClick() }

        assertEquals(0, refreshCount)
        assertTrue(haptics.events.isEmpty())
        compose.onNodeWithText("Ne plus masquer cet utilisateur").assertIsDisplayed()
    }

    @Test
    fun `visible message menu consumes double tap and never refreshes`() {
        var refreshCount = 0
        val haptics = RecordingHapticFeedback()
        mountState(
            state = contentState(messages = listOf(interactiveGestureMessage()), canReply = true),
            callbacks = NO_OP_CALLBACKS.copy(onRefresh = { refreshCount += 1 }),
            hapticFeedback = haptics,
        )

        compose.onNodeWithContentDescription("Options du message")
            .performTouchInput { doubleClick() }

        assertEquals(0, refreshCount)
        assertTrue(haptics.events.isEmpty())
        compose.onNodeWithText("Copier le texte").assertIsDisplayed()
    }

    @Test
    fun `simple quote action consumes double tap and never refreshes`() {
        var refreshCount = 0
        var quoteCount = 0
        val haptics = RecordingHapticFeedback()
        mountState(
            state = contentState(messages = listOf(interactiveGestureMessage()), canReply = true),
            callbacks = NO_OP_CALLBACKS.copy(
                onRefresh = { refreshCount += 1 },
                onQuote = { quoteCount += 1 },
            ),
            hapticFeedback = haptics,
        )

        compose.onNodeWithText("Citer").performTouchInput { doubleClick() }

        assertEquals(0, refreshCount)
        assertTrue(haptics.events.isEmpty())
        assertEquals(2, quoteCount)
    }

    @Test
    fun `multi quote add action consumes double tap and never refreshes`() {
        var refreshCount = 0
        var toggleCount = 0
        val haptics = RecordingHapticFeedback()
        mountState(
            state = contentState(messages = listOf(interactiveGestureMessage()), canReply = true),
            callbacks = NO_OP_CALLBACKS.copy(
                onRefresh = { refreshCount += 1 },
                onQuote = {},
                onToggleMultiQuote = { toggleCount += 1 },
            ),
            hapticFeedback = haptics,
        )

        compose.onNodeWithContentDescription("Ajouter à la citation multiple")
            .performTouchInput { doubleClick() }

        assertEquals(0, refreshCount)
        assertTrue(haptics.events.isEmpty())
        assertEquals(2, toggleCount)
    }

    @Test
    fun `projected direct edit consumes double taps without editing or refreshing`() {
        val editable = message(101, "Alice", "Message modifiable").copy(isEditable = true)
        val state = contentState(listOf(editable), canReply = true)
            .copy(connectedPseudo = "Alice", editActionsAvailable = true)
        val interactive = mutableStateOf(false)
        val edits = mutableListOf<Int>()
        var refreshCount = 0
        compose.setContent {
            RedfaceTheme(darkTheme = false) {
                ThreadMessages(
                    state = state,
                    mode = state.mode as PrivateMessageThreadUiState.Mode.Content,
                    listState = rememberLazyListState(),
                    multiQuoteSelections = emptyList(),
                    quoteCallbacks = MessageQuoteCallbacks(null, {}),
                    onGoToCitedPost = null,
                    onEdit = { edits += it.numreponse },
                    // Mount the passive actions under the real thread list's refresh detector.
                    zoomState = rememberPinchZoomState(state.page, rememberCoroutineScope()),
                    onDoubleTapRefresh = { refreshCount++ },
                    actionsInteractive = interactive.value,
                )
            }
        }

        val clickable = hasClickAction()
        compose.onNodeWithText("Modifier", useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(!(clickable or hasAnyAncestor(clickable)))
            .performTouchInput { doubleClick() }
        assertEquals(0, refreshCount)
        assertTrue(edits.isEmpty())

        compose.runOnIdle { interactive.value = true }
        compose.onNodeWithText("Modifier").performClick()
        assertEquals(listOf(editable.numreponse), edits)
        assertEquals(0, refreshCount)
    }

    @Test
    fun `pseudo consumes double tap and never refreshes`() {
        var refreshCount = 0
        var profileCount = 0
        val haptics = RecordingHapticFeedback()
        mountState(
            state = contentState(messages = listOf(interactiveGestureMessage()), canReply = true),
            callbacks = NO_OP_CALLBACKS.copy(
                onRefresh = { refreshCount += 1 },
                onOpenProfile = { _, _, _ -> profileCount += 1 },
            ),
            hapticFeedback = haptics,
        )

        compose.onNode(hasText("Alice").and(hasClickAction()), useUnmergedTree = true)
            .performTouchInput { doubleClick() }

        assertEquals(0, refreshCount)
        assertTrue(haptics.events.isEmpty())
        assertEquals(2, profileCount)
    }

    @Test
    fun `avatar is a distinct 48 dp button that consumes double tap`() {
        var refreshCount = 0
        var profileCount = 0
        val haptics = RecordingHapticFeedback()
        mountState(
            state = contentState(messages = listOf(interactiveGestureMessage()), canReply = true),
            callbacks = NO_OP_CALLBACKS.copy(
                onRefresh = { refreshCount += 1 },
                onOpenProfile = { _, _, _ -> profileCount += 1 },
            ),
            hapticFeedback = haptics,
        )
        val avatar = compose.onNodeWithContentDescription("Avatar de Alice")
        val avatarNode = avatar.fetchSemanticsNode()

        assertEquals(Role.Button, avatarNode.config[SemanticsProperties.Role])
        with(compose.density) {
            assertTrue(
                "avatar width must be at least 48 dp",
                avatarNode.boundsInRoot.width.toDp() >= 48.dp,
            )
            assertTrue(
                "avatar height must be at least 48 dp",
                avatarNode.boundsInRoot.height.toDp() >= 48.dp,
            )
        }
        avatar.performTouchInput { doubleClick() }

        assertEquals(0, refreshCount)
        assertTrue(haptics.events.isEmpty())
        assertEquals(2, profileCount)
    }

    @Test
    fun `cited post header consumes double tap and never refreshes`() {
        var refreshCount = 0
        val citedTargets = mutableListOf<Pair<Int, Int>>()
        val haptics = RecordingHapticFeedback()
        mountState(
            state = contentState(messages = listOf(interactiveGestureMessage()), canReply = true),
            callbacks = NO_OP_CALLBACKS.copy(
                onRefresh = { refreshCount += 1 },
                onGoToCitedPost = { page, numreponse, _ ->
                    citedTargets += page to numreponse
                },
            ),
            hapticFeedback = haptics,
        )

        compose.onNodeWithText("Citation de Bob").performTouchInput { doubleClick() }

        assertEquals(0, refreshCount)
        // The header handles both taps without triggering the refresh confirmation haptic.
        assertTrue(HapticFeedbackType.Confirm !in haptics.events)
        assertEquals(listOf(2 to 99), citedTargets)
    }

    @Test
    fun `body link consumes double tap and never refreshes`() {
        var refreshCount = 0
        val haptics = RecordingHapticFeedback()
        val uriHandler = RecordingUriHandler()
        mountState(
            state = contentState(messages = listOf(interactiveGestureMessage()), canReply = true),
            callbacks = NO_OP_CALLBACKS.copy(onRefresh = { refreshCount += 1 }),
            uriHandler = uriHandler,
            hapticFeedback = haptics,
        )

        compose.onNodeWithText("Lien cible", useUnmergedTree = true)
            .performTouchInput { doubleClick() }

        assertEquals(0, refreshCount)
        assertTrue(haptics.events.isEmpty())
        assertEquals(listOf(GESTURE_LINK_URL, GESTURE_LINK_URL), uriHandler.opened)
    }

    @Test
    fun `linked body image consumes double tap and never refreshes`() {
        var refreshCount = 0
        val haptics = RecordingHapticFeedback()
        val uriHandler = RecordingUriHandler()
        mountState(
            state = contentState(messages = listOf(interactiveGestureMessage()), canReply = true),
            callbacks = NO_OP_CALLBACKS.copy(onRefresh = { refreshCount += 1 }),
            uriHandler = uriHandler,
            hapticFeedback = haptics,
        )

        compose.onNodeWithContentDescription("Image cible")
            .performTouchInput { doubleClick() }

        assertEquals(0, refreshCount)
        assertTrue(haptics.events.isEmpty())
        assertEquals(
            listOf(GESTURE_IMAGE_LINK_URL, GESTURE_IMAGE_LINK_URL),
            uriHandler.opened,
        )
    }

    @Test
    fun `image long press remains functional beside card double tap arbiter`() {
        var refreshCount = 0
        mountState(
            state = contentState(messages = listOf(interactiveGestureMessage()), canReply = true),
            callbacks = NO_OP_CALLBACKS.copy(onRefresh = { refreshCount += 1 }),
        )

        compose.onNodeWithContentDescription("Image cible").performTouchInput { longClick() }

        assertEquals(0, refreshCount)
        compose.onNodeWithText("Enregistrer l'image").assertIsDisplayed()
    }

    @Test
    fun `revealed recap selection quotes through the direct reply with displayed page and zero ref`() {
        val text = "Selected"
        val post = message(101, "Alice", text).copy(quoteRef = 0)
        val initial = contentState(
            messages = listOf(post),
            hiddenNumreponses = setOf(101),
            blockedAuthorsAddedAt = mapOf("alice" to 1L),
            page = 2,
            totalPages = 2,
            canReply = true,
        )
        val initialMode = initial.mode as PrivateMessageThreadUiState.Mode.Content
        val state = mutableStateOf(initial)
        val direct = mutableListOf<QuoteSelection>()
        var menu: TextContextMenuDataProvider? = null
        val previewParser = BbcodePreviewParser { bbcode ->
            assertEquals("[quotemsg=1,1,1]$text[/quotemsg]", bbcode)
            PostContent(listOf(PostBlock.Quote(null, 1, 1, post.content)))
        }
        val toolbar = object : TextContextMenuProvider {
            override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
                menu = dataProvider
                awaitCancellation()
            }
        }
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                CompositionLocalProvider(
                    // Otherwise the menu waits for Dispatchers.IO, which waitForIdle() does not (#1646).
                    LocalTextClassifierCoroutineContext provides EmptyCoroutineContext,
                    LocalTextContextMenuToolbarProvider provides toolbar,
                    LocalQuoteSelectionPreviewParser provides previewParser,
                ) {
                    PrivateMessageThreadContent(
                        state = state.value,
                        isMultiRecipientHint = false,
                        callbacks = NO_OP_CALLBACKS.copy(onQuote = { direct += it },
                            onToggleMultiQuote = { error("Selected quote must not enter the basket") }),
                    )
                }
            }
        }
        compose.onNodeWithText("Afficher").performClick()
        val body = compose.onNodeWithText(text)
        val layouts = mutableListOf<TextLayoutResult>()
        body.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val point = layouts.single().getBoundingBox(0).center
        body.performTouchInput { longClick(point) }
        compose.waitForIdle()

        fun quoteAction(): TextContextMenuItem? = checkNotNull(menu).data().components
            .filterIsInstance<TextContextMenuItem>().singleOrNull { it.label == "Citer" }

        compose.runOnIdle {
            assertTrue(direct.isEmpty())
            val threadWithoutRef = initialMode.thread.copy(messages = listOf(post.copy(quoteRef = null)))
            state.value = initial.copy(
                mode = initialMode.copy(thread = threadWithoutRef),
            )
        }
        compose.runOnIdle {
            assertNull(quoteAction())
            state.value = initial.copy(mode = initialMode.copy(thread = initialMode.thread.copy(canReply = false)))
        }
        compose.runOnIdle {
            assertNull(quoteAction())
            state.value = initial
        }
        compose.runOnIdle {
            checkNotNull(quoteAction()).onClick(object : TextContextMenuSession {
                override fun close() = Unit
            })
        }
        assertEquals(QuoteLocator(2, 101, 0), direct.single().locator)
        assertEquals("Selected", (direct.single().body as QuoteBody.Excerpt).bbcode)
    }

    @Test
    fun `revealed message quote actions move between footer and header with identical coordinates`() {
        val post = message(101, "Alice", "Message citable").copy(quoteRef = 4)
        val state = mutableStateOf(
            contentState(
                messages = listOf(post),
                hiddenNumreponses = setOf(101),
                blockedAuthorsAddedAt = mapOf("alice" to 1L),
                canReply = true,
            ),
        )
        val basket = mutableStateOf(emptyList<QuoteSelection>())
        val quotedMessages = mutableListOf<QuoteSelection>()
        val toggledSelections = mutableListOf<QuoteSelection>()
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state.value,
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS.copy(
                        onQuote = { quotedMessages += it },
                        onToggleMultiQuote = { selection ->
                            toggledSelections += selection
                            basket.value = if (selection in basket.value) emptyList() else listOf(selection)
                        },
                        onPruneMultiQuotes = { ids, _ ->
                            basket.value = basket.value.filterNot { it.numreponse in ids }
                        },
                    ),
                    presentation = PrivateMessageThreadPresentation(
                        multiQuoteSelections = basket.value,
                        appliedBlockedAuthors = mapOf("alice" to 1L),
                    ),
                )
            }
        }

        val body = compose.onNodeWithText("Message citable")
        val footerQuote = compose.onNodeWithText("Citer")
        val headerQuote = compose.onNodeWithContentDescription("Citer")
        val add = compose.onNodeWithContentDescription(QUOTE_TARGET_DESCRIPTION)
        val remove = compose.onNodeWithContentDescription("Retirer de la citation multiple")
        val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        footerQuote.assertDoesNotExist()
        headerQuote.assertDoesNotExist()
        add.assertDoesNotExist()
        compose.onNodeWithText("Afficher").performClick()
        headerQuote.assertDoesNotExist()
        assertTrue(footerQuote.fetchSemanticsNode().boundsInRoot.top >= body.fetchSemanticsNode().boundsInRoot.bottom)
        compose.onNodeWithText("+ Citer", useUnmergedTree = true).assertIsDisplayed()
        add.assertIsNotSelected().performClick()
        remove.assertIsSelected()
        footerQuote.performClick()

        compose.runOnIdle { state.value = state.value.copy(postActions = HEADER_ICONS) }

        footerQuote.assertDoesNotExist()
        compose.onNodeWithText("✓ Cité", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("+ Citer", useUnmergedTree = true).assertDoesNotExist()
        assertTrue(headerQuote.fetchSemanticsNode().boundsInRoot.bottom <= body.fetchSemanticsNode().boundsInRoot.top)
        headerQuote.assert(button).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        remove.assert(button).assertIsSelected().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            .performClick()
        add.assert(button).assertIsNotSelected().performClick()

        compose.runOnIdle {
            state.value = state.value.copy(postActions = HEADER_ICONS.copy(placement = PostActionPlacement.BOTH))
        }
        val footer = hasAnyAncestor(hasTestTag(MESSAGE_POST_ACTIONS_ROW_TAG))
        compose.onAllNodesWithContentDescription("Retirer de la citation multiple").assertCountEquals(2)
        compose.onNode(footer and hasContentDescription("Retirer de la citation multiple"))
            .assertIsSelected()
            .performClick()
        compose.onAllNodesWithContentDescription(QUOTE_TARGET_DESCRIPTION).assertCountEquals(2)

        val locator = QuoteLocator(page = 1, numreponse = 101, ref = 4)
        assertEquals(listOf(locator, locator), quotedMessages.map { it.locator })
        assertEquals(List(4) { locator }, toggledSelections.map { it.locator })
    }

    @Test
    fun `all placement and format combinations show the same three eligible private message actions`() {
        val message = message(101, "Alice", "Message citable").copy(quoteRef = 4, isEditable = true)
        val state = mutableStateOf(
            contentState(listOf(message), canReply = true).copy(connectedPseudo = "Alice", editActionsAvailable = true),
        )
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state.value,
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS.copy(onQuote = {}, onEdit = {}),
                )
            }
        }

        for (placement in PostActionPlacement.entries) {
            for (format in PostActionFormat.entries) {
                compose.runOnIdle {
                    state.value = state.value.copy(postActions = PostActionPreferences(placement, format))
                }
                assertMessageActions(placement, format)
            }
        }
    }

    private fun assertMessageActions(placement: PostActionPlacement, format: PostActionFormat) {
        val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        val actions = listOf(
            if (format == PostActionFormat.TEXT) hasText("Citer") else hasContentDescription("Citer"),
            if (format == PostActionFormat.TEXT) hasText("Modifier") else hasContentDescription("Modifier"),
            hasContentDescription(QUOTE_TARGET_DESCRIPTION),
        )
        for (action in actions) {
            compose.onAllNodes(button and action and hasAnyAncestor(hasTestTag(MESSAGE_IDENTITY_BAND_TAG)))
                .assertCountEquals(if (placement.showsTop) 1 else 0)
            compose.onAllNodes(button and action and hasAnyAncestor(hasTestTag(MESSAGE_POST_ACTIONS_ROW_TAG)))
                .assertCountEquals(if (placement.showsBottom) 1 else 0)
        }
    }

    @Test
    fun `both action rows target their own private message`() {
        val bodies = listOf("Premier message", "Deuxième message")
        val messages = listOf(
            message(101, "Alice", bodies[0]).copy(quoteRef = 7, isEditable = true),
            message(205, "Alice", bodies[1]).copy(quoteRef = 19, isEditable = true),
        )
        val state = contentState(messages, canReply = true).copy(
            connectedPseudo = "Alice",
            editActionsAvailable = true,
            postActions = PostActionPreferences(placement = PostActionPlacement.BOTH),
        )
        val quotes = mutableListOf<QuoteLocator>()
        val toggles = mutableListOf<QuoteLocator>()
        val edits = mutableListOf<Int>()
        mountState(
            state = state,
            callbacks = NO_OP_CALLBACKS.copy(
                onQuote = { quotes += it.locator },
                onToggleMultiQuote = { toggles += it.locator },
                onEdit = { edits += it.numreponse },
            ),
        )

        for (body in bodies) {
            val card = SemanticsMatcher.keyIsDefined(PostCardShellContainerColorKey) and
                hasAnyDescendant(hasText(body))
            for (row in listOf(MESSAGE_IDENTITY_BAND_TAG, MESSAGE_POST_ACTIONS_ROW_TAG)) {
                val inRow = hasAnyAncestor(card) and hasAnyAncestor(hasTestTag(row))
                compose.onNode(inRow and hasText("Citer")).assertIsDisplayed().performClick()
                compose.onNode(inRow and hasContentDescription(QUOTE_TARGET_DESCRIPTION))
                    .assertIsDisplayed().performClick()
                compose.onNode(inRow and hasText("Modifier")).assertIsDisplayed().performClick()
            }
        }

        val locators = messages.flatMap { message ->
            List(2) { QuoteLocator(state.page, message.numreponse, message.quoteRef) }
        }
        assertEquals(locators, quotes)
        assertEquals(locators, toggles)
        assertEquals(messages.flatMap { message -> List(2) { message.numreponse } }, edits)
    }

    @Test
    fun `selected direct multi quote action consumes double tap and removes the exact locator`() {
        val selection = QuoteSelection(
            locator = QuoteLocator(page = 3, numreponse = 101, ref = 4),
            author = "Alice",
            excerpt = "Message citable",
        )
        var toggledSelection: QuoteSelection? = null
        var refreshCount = 0
        val haptics = RecordingHapticFeedback()
        val state = contentState(
            messages = listOf(message(101, "Alice", "Message citable").copy(quoteRef = 4)),
            page = 3,
            canReply = true,
        )
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                    PrivateMessageThreadContent(
                        state = state,
                        isMultiRecipientHint = false,
                        callbacks = NO_OP_CALLBACKS.copy(
                            onRefresh = { refreshCount += 1 },
                            onQuote = {},
                            onToggleMultiQuote = { toggledSelection = it },
                        ),
                        presentation = PrivateMessageThreadPresentation(
                            multiQuoteSelections = listOf(selection),
                        ),
                    )
                }
            }
        }

        compose.onNodeWithContentDescription("Retirer de la citation multiple")
            .assertIsDisplayed()
            .assertIsSelected()
            .performTouchInput { doubleClick() }

        assertEquals(0, refreshCount)
        assertTrue(haptics.events.isEmpty())
        assertEquals(selection, toggledSelection)
    }

    @Test
    fun `parsed MP quote header reaches the cited-message host callback`() {
        var citedTarget: Pair<Int, Int>? = null
        val quotingMessage = message(102, "Bob", "Réponse").copy(
            content = PostContent(
                blocks = listOf(
                    PostBlock.Quote(
                        author = "Alice",
                        numreponse = 101,
                        page = 3,
                        content = PostContent(
                            blocks = listOf(
                                PostBlock.Paragraph(
                                    inlines = listOf(PostInline.Text("Message cité")),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val state = contentState(messages = listOf(quotingMessage))
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state,
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS.copy(
                        onGoToCitedPost = { page, numreponse, _ ->
                            citedTarget = page to numreponse
                        },
                    ),
                )
            }
        }

        compose.onNodeWithText("Citation de Alice").performClick()

        assertEquals(3 to 101, citedTarget)
    }

    @Test
    fun `typed page landing restores anchor and cited message without cache-network replay`() {
        val messages = (1..40).map { index -> message(index, "Auteur $index", "Message $index") }
        val renderedPage = mutableStateOf(1)
        val isRefreshing = mutableStateOf(true)
        val landing = mutableStateOf<PrivateMessagePageLanding?>(null)
        val consumed = mutableListOf<PrivateMessagePageLanding>()
        lateinit var listState: LazyListState
        compose.setContent {
            listState = rememberLazyListState(initialFirstVisibleItemIndex = 10)
            val mode = contentState(messages = messages, page = renderedPage.value).mode
            val thread = (mode as PrivateMessageThreadUiState.Mode.Content).thread
            val alignment = androidx.compose.runtime.remember { PrivateMessageListAlignment() }
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessagePageLandingEffect(
                    context = PrivateMessageLandingRenderContext(
                        listState = listState,
                        thread = thread,
                        connectedPseudo = "xaat",
                        isRefreshing = isRefreshing.value,
                        alignment = alignment,
                    ),
                    presentation = PrivateMessageLandingPresentation(
                        landing = landing.value,
                        onConsumed = { effect ->
                            consumed += effect
                        },
                    ),
                )
                LazyColumn(state = listState) {
                    items(messages, key = { message -> message.numreponse }) { message ->
                        Text(
                            text = "Message ${message.numreponse}",
                            modifier = Modifier.fillMaxWidth().height(100.dp),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        assertEquals("first render keeps the restored position", 10, listState.firstVisibleItemIndex)

        val anchor = PrivateMessagePageLanding.Anchor(
            generation = 2,
            account = "xaat",
            page = 2,
            anchor = PrivateMessageScrollAnchor(index = 12, offset = 17),
        )
        compose.runOnIdle {
            renderedPage.value = 2
            landing.value = anchor
        }
        compose.waitForIdle()
        assertEquals(12, listState.firstVisibleItemIndex)
        assertEquals(17, listState.firstVisibleItemScrollOffset)
        assertEquals(listOf(anchor), consumed)

        // Network revalidation retains the same landing value. Anchor/top effects deliberately do
        // not key on isRefreshing, so this cannot produce a second scroll/acknowledgement.
        compose.runOnIdle { isRefreshing.value = false }
        compose.waitForIdle()
        assertEquals(listOf(anchor), consumed)

        val target = PrivateMessagePageLanding.CitedMessage(
            generation = 3,
            account = "xaat",
            page = 3,
            numreponse = 21,
        )
        compose.runOnIdle {
            renderedPage.value = 3
            landing.value = target
        }
        compose.waitForIdle()

        assertEquals("the cited message, not item 0, owns the landing", 20, listState.firstVisibleItemIndex)
        assertEquals(listOf(anchor, target), consumed)

        // A second jump supersedes a missing cache target but fails before replacing this page.
        compose.runOnIdle {
            renderedPage.value = 4
            isRefreshing.value = true
            landing.value = target.copy(generation = 4, page = 4, numreponse = 99)
        }
        compose.waitForIdle()
        compose.runOnIdle {
            landing.value = null
            isRefreshing.value = false
        }
        compose.waitForIdle()
        assertEquals("the cached page stays put", 20, listState.firstVisibleItemIndex)
        assertEquals(listOf(anchor, target), consumed)

        compose.runOnIdle { renderedPage.value = 1 }
        compose.waitForIdle()
        assertEquals("a later ordinary page change still lands at the top", 0, listState.firstVisibleItemIndex)
    }

    @Test
    fun `recap exposes both quote actions with the displayed page and zero ref`() {
        val recap = message(103, "Charles", "Previous page recap").copy(quoteRef = 0)
        val quoted = mutableListOf<QuoteSelection>()
        val toggled = mutableListOf<QuoteSelection>()
        mountState(
            state = contentState(messages = listOf(recap), page = 2, totalPages = 2, canReply = true),
            callbacks = NO_OP_CALLBACKS.copy(onQuote = { quoted += it }, onToggleMultiQuote = { toggled += it }),
        )

        compose.onNodeWithText("Citer").assertIsDisplayed().performClick()
        compose.onNodeWithText("+ Citer", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription(QUOTE_TARGET_DESCRIPTION).performClick()

        val locator = QuoteLocator(page = 2, numreponse = recap.numreponse, ref = 0)
        assertEquals(locator, quoted.single().locator)
        assertEquals(locator, toggled.single().locator)
    }

    @Test
    fun `missing ref and hidden message expose neither quote action`() {
        val state = contentState(
            messages = listOf(
                message(101, "Alice", "Visible sans rang"),
                message(102, "Bob", "Masqué avec rang").copy(quoteRef = 2),
            ),
            hiddenNumreponses = setOf(102),
            blockedAuthorsAddedAt = mapOf("bob" to 1L),
            page = 2,
            totalPages = 2,
            canReply = true,
        ).copy(postActions = HEADER_ICONS)
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state,
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS.copy(onQuote = { _ -> }),
                )
            }
        }

        compose.onNodeWithText("Visible sans rang").assertIsDisplayed()
        compose.onNodeWithText("Post de Bob masqué").assertIsDisplayed()
        compose.onNodeWithText("Citer").assertDoesNotExist()
        compose.onNodeWithText("+ Citer").assertDoesNotExist()
        compose.onNodeWithText("✓ Cité").assertDoesNotExist()
        compose.onNodeWithContentDescription("Citer").assertDoesNotExist()
        compose.onNodeWithContentDescription(QUOTE_TARGET_DESCRIPTION).assertDoesNotExist()
    }

    @Test
    fun `read only thread exposes neither quote action despite a positive ref`() {
        val state = contentState(
            messages = listOf(message(101, "Alice", "Lecture seule").copy(quoteRef = 4)),
            canReply = false,
        ).copy(postActions = HEADER_ICONS)
        mountState(
            state = state,
            callbacks = NO_OP_CALLBACKS.copy(onQuote = {}, onToggleMultiQuote = {}),
        )

        compose.onNodeWithText("Citer").assertDoesNotExist()
        compose.onNodeWithText("+ Citer").assertDoesNotExist()
        compose.onNodeWithContentDescription("Citer").assertDoesNotExist()
        compose.onNodeWithContentDescription(QUOTE_TARGET_DESCRIPTION).assertDoesNotExist()
    }

    @Test
    fun `hidden placeholder menu keeps copy disabled and exposes no quote affordance`() {
        val state = contentState(
            messages = listOf(message(102, "Bob", "Masqué").copy(quoteRef = 2)),
            hiddenNumreponses = setOf(102),
            blockedAuthorsAddedAt = mapOf("bob" to 1L),
            canReply = true,
        )
        mountState(
            state = state,
            callbacks = NO_OP_CALLBACKS.copy(onQuote = {}, onToggleMultiQuote = {}),
        )

        compose.onNodeWithText("Post de Bob masqué").assertIsDisplayed()
        compose.onNodeWithContentDescription(QUOTE_TARGET_DESCRIPTION).assertDoesNotExist()
        compose.onNodeWithText("Citer").assertDoesNotExist()
        compose.onNodeWithContentDescription("Options du message")
            .assertIsDisplayed()
            .performClick()
        compose.onNodeWithText("Copier le texte")
            .assertIsDisplayed()
            .assertIsNotEnabled()
        compose.onNodeWithText("Ne plus masquer cet utilisateur").assertIsDisplayed()
        compose.onNodeWithText("Ajouter à la citation multiple").assertDoesNotExist()
        compose.onNodeWithText("Citer").assertDoesNotExist()
    }

    // Real fonts: the write button is as wide as its label.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `arming the basket never moves the page buttons`() {
        val selection = QuoteSelection(
            locator = QuoteLocator(page = 2, numreponse = 102, ref = 2),
            author = "Bob",
            excerpt = "Current page",
        )
        val initial = contentState(
            messages = listOf(message(102, "Bob", "Current page").copy(quoteRef = 2)),
            page = 2,
            totalPages = 4,
            canReply = true,
        )
        val state = mutableStateOf(initial)
        val basket = mutableStateOf(emptyList<QuoteSelection>())
        mountQuoteBasket(state, basket)
        fun pages() = listOf("Page précédente", "Page suivante").map {
            compose.onNodeWithContentDescription(it).getUnclippedBoundsInRoot()
        }
        for (replaces in listOf(true, false)) {
            compose.runOnIdle {
                state.value = initial.copy(postActions = PostActionPreferences(quotesReplaceReply = replaces))
                basket.value = emptyList()
            }
            val before = pages()
            compose.runOnIdle { basket.value = listOf(selection) }
            assertEquals("replaces=$replaces", before, pages())
            val quotes = compose.onNodeWithContentDescription("Citer 1 message sélectionné")
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
            val expectedSide = if (replaces) {
                quotes.left >= before.last().right
            } else {
                quotes.right <= before.first().left
            }
            assertTrue("replaces=$replaces", expectedSide)
        }
    }

    @Test
    fun `a newly blocked author is removed from the basket on every page`() {
        val selected = listOf(
            QuoteSelection(
                locator = QuoteLocator(page = 1, numreponse = 102, ref = 2),
                author = "Bob",
                excerpt = "Current page",
            ),
            QuoteSelection(
                locator = QuoteLocator(page = 8, numreponse = 999, ref = 4),
                author = "BOB",
                excerpt = "Another page",
            ),
        )
        val state = mutableStateOf(
            contentState(
                messages = listOf(message(102, "Bob", "Current page").copy(quoteRef = 2)),
                canReply = true,
            ),
        )
        val basket = mutableStateOf(selected)
        mountQuoteBasket(state, basket)
        compose.onNodeWithText("❝2").assertIsDisplayed()

        compose.runOnIdle {
            val mode = state.value.mode as PrivateMessageThreadUiState.Mode.Content
            state.value = state.value.copy(
                mode = mode.copy(hiddenNumreponses = setOf(102), blockedAuthorsAddedAt = mapOf("bob" to 1L)),
            )
        }

        compose.onNodeWithText("Post de Bob masqué").assertIsDisplayed()
        compose.runOnIdle { assertTrue(basket.value.isEmpty()) }
    }

    @Test
    fun `the initial blacklist removes existing selections from other pages`() {
        val alice = message(101, "Alice", "First page message").copy(quoteRef = 4)
        val bob = message(201, "Bob", "Current page message").copy(quoteRef = 2)
        val state = mutableStateOf(
            contentState(
                messages = listOf(bob),
                blockedAuthorsAddedAt = mapOf("alice" to 1L),
                page = 2,
                totalPages = 2,
                canReply = true,
            ),
        )
        val bobSelection = checkNotNull(bob.toPrivateMessageQuoteSelectionOrNull(page = 2))
        val basket = mutableStateOf(listOf(checkNotNull(alice.toPrivateMessageQuoteSelectionOrNull(1)), bobSelection))
        mountQuoteBasket(state, basket)

        compose.onNodeWithText("❝1").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(bobSelection), basket.value) }
    }

    @Test
    fun `the basket FAB excludes collapsed and reblocked selections before the host applies the purge`() {
        val alice = message(101, "Alice", "First page message").copy(quoteRef = 4)
        val otherAlice = message(201, "Alice", "Second page message").copy(quoteRef = 2)
        val bob = message(301, "Bob", "Third page message").copy(quoteRef = 3)
        val selections = listOf(alice, otherAlice, bob).mapIndexed { index, post ->
            checkNotNull(post.toPrivateMessageQuoteSelectionOrNull(page = index + 1))
        }
        val delivered = mutableListOf<Pair<Int, List<QuoteSelection>>>()
        val state = contentState(
            messages = listOf(otherAlice),
            hiddenNumreponses = setOf(201),
            blockedAuthorsAddedAt = mapOf("alice" to 1L, "bob" to 2L),
            page = 2,
            totalPages = 3,
            canReply = true,
        )
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state,
                    isMultiRecipientHint = false,
                    // Keep the old basket visible while modelling a purge awaiting application.
                    callbacks = NO_OP_CALLBACKS.copy(onMultiQuote = { page, quotes -> delivered += page to quotes }),
                    presentation = PrivateMessageThreadPresentation(
                        multiQuoteSelections = selections,
                        appliedBlockedAuthors = mapOf("alice" to 1L, "bob" to 1L),
                    ),
                )
            }
        }

        compose.onNodeWithText("Post de Alice masqué").assertIsDisplayed()
        compose.onNodeWithText("❝3").performClick()
        compose.runOnIdle { assertEquals(listOf(2 to listOf(selections.first())), delivered) }

        compose.onNodeWithText("Afficher").performClick()
        compose.onNodeWithText("❝3").performClick()
        compose.runOnIdle {
            assertEquals(2, delivered.size)
            assertEquals(2 to selections.take(2), delivered.last())
        }
    }

    @Test
    fun `a revealed message menu enables copy and adds to the basket`() {
        val state = mutableStateOf(
            contentState(
                messages = listOf(message(102, "Bob", "Revealed message").copy(quoteRef = 2)),
                hiddenNumreponses = setOf(102),
                blockedAuthorsAddedAt = mapOf("bob" to 1L),
                canReply = true,
            ),
        )
        val basket = mutableStateOf(emptyList<QuoteSelection>())
        mountQuoteBasket(state, basket)

        compose.onNodeWithText("Afficher").performClick()
        compose.onNodeWithText("Revealed message").assertIsDisplayed()
        compose.onNodeWithContentDescription("Options du message").performClick()
        compose.onNodeWithText("Copier le texte").assertIsEnabled()
        compose.onNodeWithText("Ne plus masquer cet utilisateur").assertIsDisplayed()
        compose.onNodeWithText("Ajouter à la citation multiple").performClick()
        compose.onNodeWithText("❝1").assertIsDisplayed()
        compose.runOnIdle { assertEquals(QuoteLocator(1, 102, 2), basket.value.single().locator) }
        compose.onNodeWithContentDescription("Options du message").performClick()
        compose.onNodeWithText("Retirer de la citation multiple").performClick()
        compose.runOnIdle { assertTrue(basket.value.isEmpty()) }
    }

    @Test
    fun `requires login keeps private content out of the composition`() {
        setContent(
            mode = PrivateMessageThreadUiState.Mode.RequiresLogin,
            page = 1,
            totalPages = 1,
        )

        compose.onNodeWithText("Conversation privée").assertIsDisplayed()
        compose.onNodeWithText("Connexion requise").assertIsDisplayed()
        compose.onNodeWithText("Connectez-vous depuis le menu compte pour lire vos messages privés.")
            .assertIsDisplayed()
        compose.onNodeWithText("Alpha").assertDoesNotExist()
        compose.onNodeWithText("Page 1 / 1").assertDoesNotExist()
        compose.onNodeWithText("Répondre").assertDoesNotExist()
    }

    @Test
    fun `full width keeps one heading per message and no dangling hairline after the last message`() {
        setContent(
            mode = PrivateMessageThreadUiState.Mode.Content(
                thread = PrivateMessageThread(
                    threadId = THREAD_ID,
                    subject = "Pleine largeur",
                    correspondent = "Correspondant",
                    messages = listOf(
                        message(101, "Alpha", "Premier message"),
                        message(102, "Beta", "Deuxieme message"),
                        message(103, "Gamma", "Troisieme message"),
                    ),
                    page = 2,
                    totalPages = 4,
                    canReply = false,
                ),
                source = PrivateMessageThreadPage.Source.NETWORK,
            ),
            page = 2,
            totalPages = 4,
            fullWidthPosts = true,
        )

        // Three messages produce exactly two message→message boundaries. The third is now the last
        // list item and must not leave a dangling boundary below it.
        val dividers = compose.onAllNodesWithTag(POST_CARD_SHELL_DIVIDER_TAG, useUnmergedTree = true)
            .assertCountEquals(2)
            .fetchSemanticsNodes()
        val finalMessageTop = compose.onNodeWithText("Troisieme message").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "the final message must follow the last message-to-message divider",
            dividers.maxOf { it.boundsInRoot.bottom } <= finalMessageTop,
        )
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        compose.onAllNodes(heading, useUnmergedTree = true).assertCountEquals(3)
    }

    @Test
    fun `signature preference renders parsed signature without replacing the message`() {
        val state = mutableStateOf(
            contentState(
                messages = listOf(
                    message(
                        numreponse = 101,
                        author = "Alpha",
                        body = "Corps stable",
                        signature = PostContent(
                            blocks = listOf(
                                PostBlock.Paragraph(
                                    inlines = listOf(PostInline.Text("Signature MP simulée")),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state.value,
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS,
                )
            }
        }

        compose.onNodeWithText("Signature MP simulée").assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(showSignatures = true) }

        compose.onNodeWithText("Corps stable").assertIsDisplayed()
        compose.onNodeWithText("Signature MP simulée").assertIsDisplayed()
    }

    @Test
    fun `blacklist keeps one placeholder per message in one-to-one and DT threads`() {
        val messages = listOf(
            message(101, "Alice", "Secret Alice"),
            message(102, "Bob", "Message visible"),
        )
        val state = mutableStateOf(
            contentState(
                messages = messages,
                hiddenNumreponses = setOf(101),
                blockedAuthorsAddedAt = mapOf("alice" to 1L),
                isMultiRecipient = false,
            ),
        )
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state.value,
                    // Deliberately false: masking must not depend on this ephemeral inbox hint.
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS,
                )
            }
        }

        compose.onNodeWithText("Post de Alice masqué").assertIsDisplayed()
        compose.onNodeWithText("Secret Alice").assertDoesNotExist()
        compose.onNodeWithText("Message visible").assertIsDisplayed()
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        compose.onAllNodes(heading, useUnmergedTree = true).assertCountEquals(2)

        compose.runOnIdle {
            state.value = contentState(
                messages = messages,
                hiddenNumreponses = setOf(101),
                blockedAuthorsAddedAt = mapOf("alice" to 1L),
                isMultiRecipient = true,
            )
        }

        compose.onNodeWithText("Post de Alice masqué").assertIsDisplayed()
        compose.onNodeWithText("Secret Alice").assertDoesNotExist()
        compose.onAllNodes(heading, useUnmergedTree = true).assertCountEquals(2)
    }

    @Test
    fun `a revealed selection survives paging away and reader reentry until its page is shown again`() {
        val post = message(101, "Alice", "First page message").copy(quoteRef = 4)
        val firstPage = contentState(
            messages = listOf(post),
            hiddenNumreponses = setOf(101),
            blockedAuthorsAddedAt = mapOf("alice" to 1L),
            totalPages = 2,
            canReply = true,
        )
        val state = mutableStateOf(firstPage)
        val basket = mutableStateOf(emptyList<QuoteSelection>())
        val showReader = mutableStateOf(true)
        mountQuoteBasket(state, basket, showReader)

        compose.onNodeWithText("First page message").assertDoesNotExist()
        compose.onNodeWithText("Afficher").performClick()
        compose.onNodeWithContentDescription(QUOTE_TARGET_DESCRIPTION).performClick()
        compose.onNodeWithText("❝1").assertIsDisplayed()

        compose.runOnIdle {
            // The recap repeats the selected message ID while the basket still points to page 1.
            state.value = contentState(
                messages = listOf(post.copy(quoteRef = 0), message(201, "Bob", "Second page message")),
                hiddenNumreponses = setOf(101),
                blockedAuthorsAddedAt = mapOf("alice" to 1L),
                page = 2,
                totalPages = 2,
                canReply = true,
            )
        }
        compose.onNodeWithText("Second page message").assertIsDisplayed()
        compose.onNodeWithText("❝1").assertIsDisplayed()

        compose.runOnIdle {
            val mode = state.value.mode as PrivateMessageThreadUiState.Mode.Content
            state.value = state.value.copy(
                mode = mode.copy(
                    hiddenNumreponses = setOf(101, 201),
                    blockedAuthorsAddedAt = mapOf("alice" to 1L, "bob" to 1L),
                ),
            )
        }
        compose.onNodeWithText("Post de Bob masqué").assertIsDisplayed()
        compose.onNodeWithText("❝1").assertIsDisplayed()

        // A fullscreen viewer can dispose the reader without touching the navigation-owned basket.
        compose.runOnIdle { showReader.value = false }
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).assertDoesNotExist()
        compose.onNodeWithText("❝1").assertDoesNotExist()
        val secondPage = compose.runOnIdle { state.value }
        val secondPageMode = secondPage.mode as PrivateMessageThreadUiState.Mode.Content
        compose.runOnIdle {
            state.value = secondPage.copy(
                mode = secondPageMode.copy(hiddenNumreponses = emptySet(), blockedAuthorsAddedAt = null),
            )
        }
        compose.runOnIdle { showReader.value = true }
        compose.onNodeWithText("❝1").assertIsDisplayed()
        compose.runOnIdle { state.value = secondPage }
        compose.onNodeWithText("Post de Bob masqué").assertIsDisplayed()
        compose.onNodeWithText("❝1").assertIsDisplayed()

        compose.runOnIdle { state.value = firstPage }
        compose.onNodeWithText("Post de Alice masqué").assertIsDisplayed()
        compose.onNodeWithText("First page message").assertDoesNotExist()
        compose.runOnIdle { assertTrue(basket.value.isEmpty()) }
    }

    @Test
    fun `reblocking outside the reader drops only that author's selection on return`() {
        val alice = message(101, "Alice", "First page message").copy(quoteRef = 4)
        val bob = message(201, "Bob", "Second page message").copy(quoteRef = 2)
        val firstPage = contentState(
            messages = listOf(alice),
            hiddenNumreponses = setOf(101),
            blockedAuthorsAddedAt = mapOf("alice" to 1L),
            totalPages = 2,
            canReply = true,
        )
        val secondPage = contentState(
            messages = listOf(bob),
            blockedAuthorsAddedAt = mapOf("alice" to 1L),
            page = 2,
            totalPages = 2,
            canReply = true,
        )
        val state = mutableStateOf(firstPage)
        val basket = mutableStateOf(emptyList<QuoteSelection>())
        val showReader = mutableStateOf(true)
        val delivered = mutableListOf<Pair<Int, List<QuoteSelection>>>()
        mountQuoteBasket(state, basket, showReader, onMultiQuote = { page, quotes -> delivered += page to quotes })

        compose.onNodeWithText("Afficher").performClick()
        compose.onNodeWithContentDescription(QUOTE_TARGET_DESCRIPTION).performClick()
        compose.onNodeWithText("❝1").assertIsDisplayed()
        compose.runOnIdle { state.value = secondPage }
        compose.onNodeWithContentDescription(QUOTE_TARGET_DESCRIPTION).performClick()
        compose.onNodeWithText("❝2").assertIsDisplayed()

        compose.runOnIdle { showReader.value = false }
        compose.onNodeWithText("❝2").assertDoesNotExist()
        val secondPageMode = secondPage.mode as PrivateMessageThreadUiState.Mode.Content
        // The repository emits both Settings writes while the reader is absent.
        compose.runOnIdle {
            state.value = secondPage.copy(mode = secondPageMode.copy(blockedAuthorsAddedAt = emptyMap()))
        }
        compose.runOnIdle {
            state.value = secondPage.copy(mode = secondPageMode.copy(blockedAuthorsAddedAt = mapOf("alice" to 2L)))
        }
        compose.runOnIdle { showReader.value = true }

        val bobSelection = checkNotNull(bob.toPrivateMessageQuoteSelectionOrNull(page = 2))
        compose.onNodeWithText("❝1").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(listOf(bobSelection), basket.value)
            assertEquals(listOf(2 to listOf(bobSelection)), delivered)
        }
    }

    @Test
    fun `unblocking forgets a reveal before reblocking on the same page`() {
        val post = message(101, "Alice", "Revealed message").copy(quoteRef = 4)
        val blocked = contentState(
            messages = listOf(post),
            hiddenNumreponses = setOf(101),
            blockedAuthorsAddedAt = mapOf("alice" to 1L),
            canReply = true,
        )
        val state = mutableStateOf(blocked)
        val basket = mutableStateOf(emptyList<QuoteSelection>())
        mountQuoteBasket(state, basket)

        compose.onNodeWithText("Afficher").performClick()
        compose.onNodeWithText("Revealed message").assertIsDisplayed()
        compose.runOnIdle { state.value = contentState(messages = listOf(post), canReply = true) }
        compose.onNodeWithContentDescription(QUOTE_TARGET_DESCRIPTION).performClick()
        compose.onNodeWithText("❝1").assertIsDisplayed()

        compose.runOnIdle { state.value = blocked }
        compose.onNodeWithText("Post de Alice masqué").assertIsDisplayed()
        compose.onNodeWithText("Revealed message").assertDoesNotExist()
        compose.runOnIdle { assertTrue(basket.value.isEmpty()) }
    }

    @Test
    fun `blocked quote authors are masked inside a visible MP message`() {
        val quotedBody = "Fuite par citation"
        val quotingMessage = message(102, "Bob", "Introduction").copy(
            content = PostContent(
                blocks = listOf(
                    PostBlock.Paragraph(inlines = listOf(PostInline.Text("Introduction"))),
                    PostBlock.Quote(
                        author = "Alice",
                        numreponse = 101,
                        page = 1,
                        content = PostContent(
                            blocks = listOf(
                                PostBlock.Paragraph(inlines = listOf(PostInline.Text(quotedBody))),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val state = contentState(
            messages = listOf(quotingMessage),
            hiddenNumreponses = emptySet(),
            blockedAuthorsAddedAt = mapOf("alice" to 1L),
        )

        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state,
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS,
                )
            }
        }

        compose.onNodeWithText("Introduction").assertIsDisplayed()
        compose.onNodeWithText("Citation de Alice masquée").assertIsDisplayed()
        compose.onNodeWithText(quotedBody).assertDoesNotExist()
    }

    @Test
    fun `full width toggle keeps the internal lazy list reading anchor`() {
        val state = mutableStateOf(
            contentState(
                messages = (1..20).map { index ->
                    message(index, "Auteur $index", "Message $index")
                },
            ),
        )
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state.value,
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS,
                )
            }
        }

        compose.onNode(hasScrollAction())
            .performSemanticsAction(SemanticsActions.ScrollToIndex) { scroll -> scroll(TARGET_INDEX) }
        compose.waitForIdle()
        val anchor = compose.onNodeWithText(TARGET_AUTHOR)
        anchor.assertIsDisplayed()
        val topBefore = anchor.fetchSemanticsNode().boundsInRoot.top

        compose.runOnIdle { state.value = state.value.copy(fullWidthPosts = true) }
        compose.waitForIdle()

        // At least one flat divider proves the new geometry reached the visible list. If the
        // internal rememberLazyListState had been recreated, TARGET_AUTHOR would no longer be the
        // displayed anchor: the first message would replace it at the top.
        assertTrue(
            compose.onAllNodesWithTag(POST_CARD_SHELL_DIVIDER_TAG, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        anchor.assertIsDisplayed()
        assertEquals(
            "the same keyed message must stay pinned after the render-only preference flip",
            topBefore,
            anchor.fetchSemanticsNode().boundsInRoot.top,
            ANCHOR_TOLERANCE_PX,
        )
    }

    @Test
    fun `vertical drag cancels double tap without breaking list scroll`() {
        var refreshCount = 0
        val haptics = RecordingHapticFeedback()
        mountState(
            state = contentState(
                messages = (1..30).map { index ->
                    message(index, "Auteur $index", "Message $index")
                },
            ),
            callbacks = NO_OP_CALLBACKS.copy(onRefresh = { refreshCount += 1 }),
            hapticFeedback = haptics,
        )

        val scrollNode = compose.onNode(hasScrollAction())
        val scrollBefore = scrollNode.fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange].value()
        scrollNode.performTouchInput {
            down(0, center)
            repeat(8) { moveBy(0, Offset(0f, -60f)) }
            up(0)
        }
        compose.waitForIdle()
        val scrollAfter = scrollNode.fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue("the vertical drag must move the real LazyColumn", scrollAfter > scrollBefore)
        assertEquals(0, refreshCount)
        assertTrue(haptics.events.isEmpty())
    }

    @Test
    fun `pinch after 5 dp and 50 ms`() = replayPinch(5, 50)

    @Test
    fun `pinch after 12 dp and 100 ms`() = replayPinch(12, 100)

    @Test
    fun `pinch after 30 dp and 150 ms`() = replayPinch(30, 150)

    @Test
    fun `pinch after 0 dp and 0 ms`() = replayPinch(0, 0)

    @Test
    fun `pinch after 0 dp and 50 ms`() = replayPinch(0, 50)

    @Test
    fun `pinch after 0 dp and 120 ms`() = replayPinch(0, 120)

    @Test
    fun `pinch after a rightward drag exposes the previous page`() = replayPinch(30, 150, reverse = true)

    @Test
    fun `pinch after a captured drag with both fingers on the same pane`() = replayPinch(30, 150, inset = 50)

    private fun replayPinch(drift: Int, delay: Long, reverse: Boolean = false, inset: Int = 2) {
        val pages = mutableListOf<Int>()
        mountSwipe(
            mutableStateOf(swipeState(2)),
            NO_OP_CALLBACKS.copy(onSelectPage = { number, _ -> pages += number }),
        )
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        val node = compose.onRoot()
        val side = if (reverse) -1 else 1
        node.performTouchInput {
            down(0, center + Offset(side * 70.dp.toPx(), 0f))
            if (drift > 0) {
                moveBy(0, Offset(-side * drift.dp.toPx(), 0f), delayMillis = delay)
            } else if (delay > 0) {
                advanceEventTime(delay)
            }
        }
        // Allow real layout and hit testing. The second finger can land in the exposed neighbour.
        if (drift > 0) compose.mainClock.advanceTimeBy(32)
        node.performTouchInput {
            down(1, Offset(if (reverse) inset.dp.toPx() else width - inset.dp.toPx(), center.y))
            repeat(5) { moveBy(0, Offset(-side * 20.dp.toPx(), 0f)) }
            up(1)
            up(0)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertTrue(pages.isEmpty())
        compose.onNodeWithContentDescription(ZOOM_RESET_DESCRIPTION).assertIsDisplayed()
    }

    private fun swipePane(back: Boolean = false) {
        compose.onRoot().performTouchInput {
            val step = width * if (back) 0.1f else -0.1f
            down(center - Offset(3 * step, 0f))
            repeat(6) { moveBy(Offset(step, 0f), delayMillis = 16) }
            up()
        }
    }

    @Test
    fun `second swipe forward after 150 ms`() = replayPair(150, back = false)

    @Test
    fun `second swipe back after 150 ms`() = replayPair(150, back = true)

    @Test
    fun `second swipe forward after 300 ms`() = replayPair(300, back = false)

    @Test
    fun `second swipe back after 300 ms`() = replayPair(300, back = true)

    @Test
    fun `second swipe forward after 500 ms`() = replayPair(500, back = false)

    @Test
    fun `second swipe back after 500 ms`() = replayPair(500, back = true)

    private fun replayPair(interval: Long, back: Boolean) {
        val page = mutableStateOf(swipeState(2))
        val selected = mutableListOf<Int>()
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                onSelectPage = { number, _ ->
                    selected += number
                    page.value = if (number == 3) {
                        page.value.copy(pendingPage = number, isRefreshing = true)
                    } else {
                        swipeState(number).copy(pageGeneration = 4)
                    }
                },
            ),
        )
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(interval, ignoreFrameDuration = true)
        swipePane(back)
        compose.mainClock.advanceTimeBy(1200)
        val target = if (back) 2 else 4
        assertEquals(listOf(3, target), selected)
        compose.onNodeWithText("Body $target").assertIsDisplayed()
    }

    @Test
    fun `the conversation screen reads again on return after a hidden response`() {
        val repository = mockk<MessagesRepository>()
        val thread = (contentState(listOf(message(1, "Alice", "First"))).mode as
            PrivateMessageThreadUiState.Mode.Content).thread
        val network = PrivateMessageThreadPage(thread, PrivateMessageThreadPage.Source.NETWORK)
        coEvery { repository.getPrivateMessageThread(THREAD_ID, 1, null) } returns flowOf(network)
        val model = PrivateMessageThreadViewModelTest.threadViewModel(repository)
        val request = model.state.value.request
        val visible = mutableStateOf(true)
        var reads = 0
        try {
            compose.setContent {
                if (visible.value) {
                    RedfaceTheme {
                        PrivateMessageThreadScreen(
                            request = request, isMultiRecipientHint = false,
                            onLoaded = { reads++ }, onBack = {}, onReply = { _, _ -> },
                            onQuote = { _, _, _ -> }, viewModel = model,
                        )
                    }
                }
            }
            val gate = CompletableDeferred<Unit>()
            coEvery { repository.getPrivateMessageThread(THREAD_ID, 1, null) } returns flow {
                gate.await()
                emit(network)
            }
            compose.runOnIdle {
                assertEquals(1, reads)
                model.refresh()
                visible.value = false
            }
            compose.runOnIdle { gate.complete(Unit) }
            compose.runOnIdle {
                assertEquals(1, reads)
                visible.value = true
            }
            compose.runOnIdle {
                assertEquals(2, reads)
                coVerify(exactly = 3) { repository.getPrivateMessageThread(THREAD_ID, 1, null) }
            }
        } finally {
            model.viewModelScope.cancel()
        }
    }

    @Test
    fun `returning by swipe to a cached page resumes its network load and uncovers the real list`() {
        val repository = mockk<MessagesRepository>()
        val network = CompletableDeferred<Unit>()
        fun thread(page: Int, body: String) =
            (swipeState(page, body).mode as PrivateMessageThreadUiState.Mode.Content).thread
        val initial = PrivateMessageThreadPage(thread(1, "First"), PrivateMessageThreadPage.Source.NETWORK)
        coEvery { repository.getPrivateMessageThread(THREAD_ID, 1, null) } returns flowOf(initial)
        coEvery { repository.getPrivateMessageThread(THREAD_ID, 2, null) } returns flow {
            emit(PrivateMessageThreadPage(thread(2, "Cached"), PrivateMessageThreadPage.Source.SESSION_CACHE))
            network.await()
            emit(PrivateMessageThreadPage(thread(2, "Revalidated"), PrivateMessageThreadPage.Source.NETWORK))
        }
        coEvery { repository.getPrivateMessageThread(THREAD_ID, 3, null) } returns flow { awaitCancellation() }
        val model = PrivateMessageThreadViewModelTest.threadViewModel(repository)
        val consumed = mutableListOf<Int>()
        try {
            val callbacks = NO_OP_CALLBACKS.copy(
                liveState = { model.state.value },
                onSelectPage = model::selectPage,
                onPageLandingConsumed = {
                    consumed += it.page
                    model.acknowledgePageLanding(it)
                },
            )
            compose.setContent {
                val state by model.state.collectAsState()
                RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                    PrivateMessageThreadContent(state, false, callbacks)
                }
            }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            swipePane()
            compose.mainClock.advanceTimeBy(64)
            assertEquals(2, model.state.value.pageLanding?.page)
            swipePane()
            compose.mainClock.advanceTimeBy(64)
            assertEquals(3, model.state.value.pendingPage)
            swipePane(back = true)
            compose.mainClock.advanceTimeBy(1200)
            compose.onNodeWithText("Cached").assertIsDisplayed()
            assertTrue(model.state.value.isRefreshing)
            compose.runOnIdle { network.complete(Unit) }
            compose.mainClock.advanceTimeBy(200)
            compose.onNodeWithText("Revalidated").assertIsDisplayed()
            assertEquals(listOf(1, 2), consumed)
            assertNull(model.state.value.pageLanding)
        } finally {
            model.viewModelScope.cancel()
        }
    }

    @Test
    fun `cache then revalidation between moves cannot steal the second swipe`() {
        val page = mutableStateOf(swipeState(2))
        val selected = mutableListOf<Int>()
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                onSelectPage = { number, _ ->
                    selected += number
                    page.value = page.value.copy(pendingPage = number, isRefreshing = true, pageGeneration = number)
                },
            ),
        )
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(150)
        compose.onRoot().performTouchInput {
            down(center + Offset(width * 0.3f, 0f))
            moveBy(Offset(-width * 0.65f, 0f))
        }
        compose.runOnIdle {
            page.value = swipeState(3).copy(
                isRefreshing = true,
                pageLanding = PrivateMessagePageLanding.Top(3, "alice", 3),
            )
        }
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithText("Page 4 / 4", useUnmergedTree = true).assertIsDisplayed()
        compose.runOnIdle { page.value = swipeState(3) }
        compose.mainClock.advanceTimeBy(200)
        compose.onRoot().performTouchInput { up() }
        assertEquals(listOf(3, 4), selected)
    }

    @Test
    fun `second swipe can cancel after the first content arrives without selecting twice`() {
        val page = mutableStateOf(swipeState(2))
        val selected = mutableListOf<Int>()
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                onSelectPage = { number, _ ->
                    selected += number
                    page.value = swipeState(number)
                },
            ),
        )
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(80)
        compose.onRoot().performTouchInput {
            down(center + Offset(width * 0.3f, 0f))
            moveBy(Offset(-width * 0.75f, 0f))
        }
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithText("Page 4 / 4", useUnmergedTree = true).assertIsDisplayed()
        compose.onRoot().performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(1200)
        assertEquals(listOf(3), selected)
        compose.onNodeWithText("Body 3").assertIsDisplayed()
    }

    @Test
    fun `pinch during a catch leaves the private list at normal scale and swipe enabled`() {
        val page = mutableStateOf(swipeState(2))
        val selected = mutableListOf<Int>()
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(onSelectPage = { number, _ ->
                selected += number
                page.value = swipeState(number)
            }),
        )
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(64)
        val node = compose.onRoot()
        node.performTouchInput {
            down(0, center)
            moveBy(0, Offset(-120f, 0f))
        }
        compose.mainClock.advanceTimeBy(32)
        node.performTouchInput {
            down(1, center + Offset(120f, 0f))
            repeat(4) { moveBy(0, Offset(-60f, 0f)) }
            up(1)
            up(0)
        }
        compose.mainClock.advanceTimeBy(1200)
        compose.onNodeWithText("Body 3").assertIsDisplayed()
        compose.onNodeWithContentDescription(ZOOM_RESET_DESCRIPTION).assertDoesNotExist()
        swipePane()
        assertEquals(listOf(3, 4), selected)
    }

    @Test
    fun `a tap leaves travel alone and a vertical drag scrolls the landing list`() {
        val page = mutableStateOf(swipeState(2))
        val selected = mutableListOf<Int>()
        val anchors = mutableListOf<PrivateMessageScrollAnchor>()
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                onAnchorSettled = anchors::add,
                onSelectPage = { number, _ ->
                    selected += number
                    page.value = swipeState(number, "Long message\n".repeat(220))
                },
            ),
        )
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(80)
        compose.onRoot().performTouchInput {
            down(center)
            up()
        }
        compose.onNodeWithText("Body 2", useUnmergedTree = true).assertExists()
        compose.onRoot().performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(0f, -80f)) }
            up()
        }
        compose.mainClock.advanceTimeBy(1200)
        assertEquals(listOf(3), selected)
        val scroll = compose.onNode(hasScrollAction()).fetchSemanticsNode()
        assertTrue(scroll.config[SemanticsProperties.VerticalScrollAxisRange].value() > 0f)
        compose.mainClock.advanceTimeBy(2000)
        assertTrue(anchors.single().offset > 400)
    }

    @Test
    fun `immediate cache stays behind the travelling source then lands before revalidation exactly once`() {
        val page = mutableStateOf(swipeState(2))
        val consumed = mutableListOf<PrivateMessagePageLanding>()
        val selected = mutableListOf<Pair<Int, PrivateMessageScrollAnchor?>>()
        val target = swipeState(3)
        val landing = PrivateMessagePageLanding.Top(3, "alice", 3)
        val cached = (target.mode as PrivateMessageThreadUiState.Mode.Content)
            .copy(source = PrivateMessageThreadPage.Source.SESSION_CACHE)
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                onSelectPage = { number, anchor ->
                    selected += number to anchor
                    page.value = target.copy(mode = cached, isRefreshing = true, pageLanding = landing)
                },
                onPageLandingConsumed = {
                    consumed += it
                    page.value = page.value.copy(pageLanding = null)
                },
            ),
        )

        compose.mainClock.autoAdvance = false
        swipeThreadLeft()
        compose.mainClock.advanceTimeBy(80)
        assertEquals(listOf(3 to PrivateMessageScrollAnchor(0, 0)), selected)
        assertTrue(consumed.isEmpty())
        compose.onNodeWithText("Body 2", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Body 3", useUnmergedTree = true).assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("Body 3").assertIsDisplayed()
        assertTrue(page.value.isRefreshing)
        assertEquals(listOf(landing), consumed)
        compose.runOnIdle { page.value = target }
        compose.waitForIdle()
        assertEquals(listOf(landing), consumed)
    }

    @Test
    fun `failure before an emission uncovers the source and rearms without a page change`() {
        val page = mutableStateOf(swipeState(2))
        val selected = mutableListOf<Int>()
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                onSelectPage = { number, _ ->
                    selected += number
                    page.value = page.value.copy(isRefreshing = true, pendingPage = number)
                },
            ),
        )
        swipeThreadLeft()
        compose.onNodeWithText("Body 2").assertDoesNotExist()
        compose.runOnIdle { page.value = swipeState(2) }
        compose.waitForIdle()
        compose.onNodeWithText("Body 2").assertIsDisplayed()
        swipeThreadLeft()
        assertEquals(listOf(3, 3), selected)
    }

    @Test
    fun `the displayed page owns the next button during arrival and no outgoing offset is attributed to it`() {
        val page = mutableStateOf(swipeState(2))
        val selected = mutableListOf<Pair<Int, PrivateMessageScrollAnchor?>>()
        fun arrival(number: Int) = swipeState(number).copy(
            pageLanding = PrivateMessagePageLanding.Top(number, "alice", number),
        )
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                onSelectPage = { number, anchor ->
                    selected += number to anchor
                    page.value = if (number == 3) {
                        arrival(number)
                    } else {
                        page.value.copy(pendingPage = number, isRefreshing = true)
                    }
                },
                onPageLandingConsumed = { page.value = page.value.copy(pageLanding = null) },
            ),
        )
        compose.mainClock.autoAdvance = false
        swipeThreadLeft()
        compose.mainClock.advanceTimeBy(80)
        compose.onNodeWithText("Page 3 / 4").assertIsDisplayed()
        compose.onNodeWithContentDescription("Page suivante").performClick()
        assertEquals(listOf(3, 4), selected.map { it.first })
        assertNull(selected.last().second)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("Page 4 / 4", useUnmergedTree = true).assertIsDisplayed()
        compose.runOnIdle { page.value = arrival(4) }
        compose.onNodeWithText("Body 4").assertIsDisplayed()
    }

    @Test
    fun `prepared RAM stays passive and frozen through drag but revocation is immediate`() {
        val page = mutableStateOf(swipeState(2))
        val valid = MutableStateFlow(true)
        val neighbour = MutableStateFlow<ThreadPreviewSource?>(null)
        val selections = mutableListOf<Int>()
        var positions = 0
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                observePagePreview = { number -> if (number == 3) neighbour else flowOf(null) },
                onSelectPage = { number, _ -> selections += number },
                onAnchorSettled = { positions++ },
            ),
        )
        compose.runOnIdle { neighbour.value = preview("First", valid) }
        compose.waitForIdle()
        compose.onNodeWithText("First", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-600f, 0f))
        }
        compose.onNodeWithText("First").assertDoesNotExist()
        compose.runOnIdle { neighbour.value = preview("Second", valid) }
        compose.waitForIdle()
        compose.onNodeWithText("First", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Second", useUnmergedTree = true).assertDoesNotExist()
        compose.runOnIdle { valid.value = false }
        compose.waitForIdle()
        compose.onNodeWithText("First", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput { cancel() }
        compose.waitForIdle()
        assertTrue(selections.isEmpty())
        assertEquals(0, positions)
    }

    @Test
    fun `revocation replaces the caught private pane immediately and survives a cancelled drag`() {
        val page = mutableStateOf(swipeState(2))
        val valid = MutableStateFlow(true)
        val slot = preview("Private preview", valid)
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                observePagePreview = { number -> flowOf(slot.takeIf { number == 3 }) },
                onSelectPage = { number, _ -> page.value = swipeState(number) },
            ),
        )
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(80)
        compose.onRoot().performTouchInput {
            down(center)
            moveBy(Offset(-300f, 0f))
        }
        compose.mainClock.advanceTimeBy(64)
        val privatePane = compose.onNodeWithText("Private preview", useUnmergedTree = true)
        privatePane.assertExists()
        compose.onNodeWithText("Body 3", useUnmergedTree = true).assertDoesNotExist()
        compose.runOnIdle { valid.value = false }
        compose.mainClock.advanceTimeBy(64)
        privatePane.assertDoesNotExist()
        compose.onNode(hasText("Page 3 / 4") and !hasClickAction(), useUnmergedTree = true).assertExists()
        compose.onRoot().performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(1200)
        privatePane.assertDoesNotExist()
        compose.onNodeWithText("Body 3").assertIsDisplayed()
    }

    @Test
    fun `a cancelled catch falls back to fresh private rows after revocation`() {
        val page = mutableStateOf(swipeState(2))
        val valid = MutableStateFlow(true)
        val slot = MutableStateFlow(preview("Revoked", valid))
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                observePagePreview = { number -> if (number == 3) slot else flowOf(null) },
                onSelectPage = { number, _ -> page.value = page.value.copy(pendingPage = number) },
            ),
        )
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(80)
        compose.onRoot().performTouchInput {
            down(center)
            moveBy(Offset(-300f, 0f))
        }
        compose.mainClock.advanceTimeBy(64)
        val old = compose.onNodeWithText("Revoked", useUnmergedTree = true)
        old.assertExists()
        compose.runOnIdle {
            valid.value = false
            slot.value = preview("Refilled", MutableStateFlow(true))
        }
        compose.mainClock.advanceTimeBy(64)
        old.assertDoesNotExist()
        compose.onRoot().performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(1200)
        old.assertDoesNotExist()
        compose.onNodeWithText("Refilled", useUnmergedTree = true).assertIsDisplayed()
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { page.value = swipeState(3) }
        compose.onNodeWithText("Body 3").assertIsDisplayed()
    }

    @Test
    fun `an unvisited neighbour arriving during the drag fills the missing pane without selection`() {
        val neighbour = MutableStateFlow<ThreadPreviewSource?>(null)
        mountSwipe(
            mutableStateOf(swipeState(2)),
            NO_OP_CALLBACKS.copy(
                observePagePreview = { number -> if (number == 3) neighbour else flowOf(null) },
                onSelectPage = { _, _ -> error("No selection before UP") },
            ),
        )
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-600f, 0f))
        }
        compose.onNodeWithText("Page 3 / 4", useUnmergedTree = true).assertExists()
        compose.runOnIdle { neighbour.value = preview("Ready", MutableStateFlow(true)) }
        compose.onNodeWithText("Ready", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Page 3 / 4", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput { cancel() }
        compose.onNodeWithText("Ready", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `a conflated account round trip discards the frozen frame and the old pointer`() {
        val page = mutableStateOf(swipeState(2))
        val selections = mutableListOf<Int>()
        val neighbour = MutableStateFlow<ThreadPreviewSource?>(preview("Private", MutableStateFlow(true)))
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                observePagePreview = { number -> if (number == 3) neighbour else flowOf(null) },
                onSelectPage = { number, _ -> selections += number },
            ),
        )
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-600f, 0f))
        }
        compose.onNodeWithText("Private", useUnmergedTree = true).assertExists()
        compose.runOnIdle {
            neighbour.value = null
            page.value = swipeState(2, "New session").copy(sessionGeneration = 2)
        }
        compose.waitForIdle()
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput { up() }
        compose.onNodeWithText("Private", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Body 2", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("New session").assertIsDisplayed()
        assertTrue(selections.isEmpty())
    }

    @Test
    fun `a command that beats composition cancels the gesture before UP`() {
        val page = swipeState(2)
        var live = page
        val selected = mutableListOf<Int>()
        mountState(
            page,
            NO_OP_CALLBACKS.copy(
                liveState = { live },
                onSelectPage = { number, _ -> selected += number },
            ),
        )
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-450f, 0f))
        }
        compose.runOnIdle { live = page.copy(pageGeneration = 3) }
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput { up() }
        compose.waitForIdle()
        assertTrue(selected.isEmpty())
        compose.runOnIdle { live = page }
        swipeThreadLeft()
        assertEquals(listOf(3), selected)
    }

    @Test
    fun `ordinary replacement waits until the return spring has fully settled`() {
        val page = mutableStateOf(swipeState(2))
        val valid = MutableStateFlow(true)
        val neighbour = MutableStateFlow<ThreadPreviewSource?>(preview("First", valid))
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                observePagePreview = { number -> if (number == 3) neighbour else flowOf(null) },
            ),
        )
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-500f, 0f))
            cancel()
        }
        compose.runOnIdle { neighbour.value = preview("Second", valid) }
        compose.mainClock.advanceTimeBy(64)
        compose.onNodeWithText("First", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Second", useUnmergedTree = true).assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("First", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Second", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-500f, 0f))
        }
        compose.onNodeWithText("Second", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput { cancel() }
    }

    @Test
    fun `a deep offset survives a round trip and the anchored message appears during drag`() {
        val anchor = PrivateMessageScrollAnchor(0, 3200)
        val longPage = swipeState(2, "Long message\n".repeat(220))
        val landing = PrivateMessagePageLanding.Anchor(2, "alice", 2, anchor)
        val page = mutableStateOf(longPage.copy(pageLanding = landing))
        val departures = mutableListOf<PrivateMessageScrollAnchor?>()
        val thread = (longPage.mode as PrivateMessageThreadUiState.Mode.Content).thread
        val candidate = ThreadPreviewSource(PrivateMessageThreadPreview(thread, MutableStateFlow(true)), landing)
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                observePagePreview = { number -> if (number == 2) flowOf(candidate) else flowOf(null) },
                onSelectPage = { number, departure ->
                    departures += departure
                    page.value = if (number == 2) {
                        longPage.copy(pageLanding = landing)
                    } else {
                        swipeState(3).copy(pageLanding = PrivateMessagePageLanding.Top(3, "alice", 3))
                    }
                },
                onPageLandingConsumed = { page.value = page.value.copy(pageLanding = null) },
            ),
        )
        swipeThreadLeft()
        assertEquals(anchor, departures.first())
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            down(center)
            moveBy(Offset(800f, 0f))
        }
        compose.onNodeWithText("Page 2 / 4", useUnmergedTree = true).assertDoesNotExist()
        // The tall text starts above the clipped viewport. Inspect the actual translated layout.
        val text = compose.onNodeWithText("Long message", substring = true, useUnmergedTree = true)
            .fetchSemanticsNode()
        assertTrue(text.positionInRoot.y < 0f)
        assertTrue(text.positionInRoot.y + text.size.height > 0f)
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput { up() }
        compose.waitForIdle()
        swipeThreadLeft()
        assertEquals(listOf(anchor, PrivateMessageScrollAnchor(0, 0), anchor), departures)
    }

    @Test
    fun `a failed projection cannot prevent a swipe or a corrected arrival`() {
        val page = mutableStateOf(swipeState(2))
        var attempts = 0
        mountSwipe(
            page,
            NO_OP_CALLBACKS.copy(
                observePagePreview = { attempts++; error("projection failed") },
                onSelectPage = { _, _ ->
                    page.value = swipeState(2, "Corrected").copy(
                        pageGeneration = 3,
                        pageLanding = PrivateMessagePageLanding.Top(3, "alice", 2),
                    )
                },
                onPageLandingConsumed = { page.value = page.value.copy(pageLanding = null) },
            ),
        )
        assertTrue(attempts > 0)
        swipeThreadLeft()
        compose.onNodeWithText("Corrected").assertIsDisplayed()
    }

    private fun swipeState(page: Int, body: String = "Body $page") =
        contentState(listOf(message(page, "Author", body)), page = page, totalPages = 4)
            .copy(connectedPseudo = "alice", pageGeneration = page)

    private fun preview(body: String, valid: MutableStateFlow<Boolean>): ThreadPreviewSource {
        val content = swipeState(3, body).mode as PrivateMessageThreadUiState.Mode.Content
        return ThreadPreviewSource(
            PrivateMessageThreadPreview(content.thread, valid),
            PrivateMessagePageLanding.Top(2, "alice", 3),
        )
    }

    private fun mountSwipe(
        page: MutableState<PrivateMessageThreadUiState>,
        callbacks: PrivateMessageThreadCallbacks,
    ) {
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(page.value, false, callbacks.copy(liveState = { page.value }))
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `a rejected selection is synchronous at UP and cannot be dispatched twice`() {
        val selected = mutableListOf<Int>()
        mountState(
            state = contentState(listOf(message(1, "Alice", "First")), page = 1, totalPages = 3),
            callbacks = NO_OP_CALLBACKS.copy(onSelectPage = { page, _ -> selected += page }),
        )
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        swipeThreadLeft()
        assertEquals(listOf(2), selected)
        swipeThreadLeft()
        assertEquals(listOf(2), selected)
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun `horizontal drag cancels double tap without breaking page swipe`() {
        var refreshCount = 0
        val selectedPages = mutableListOf<Int>()
        val haptics = RecordingHapticFeedback()
        mountState(
            state = contentState(
                messages = listOf(message(1, "Alice", "Corps du MP")),
                page = 1,
                totalPages = 3,
            ),
            callbacks = NO_OP_CALLBACKS.copy(
                onRefresh = { refreshCount += 1 },
                onSelectPage = { page, _ -> selectedPages += page },
            ),
            hapticFeedback = haptics,
        )

        swipeThreadLeft()

        assertEquals(0, refreshCount)
        assertEquals(
            "the drag must emit only the page-swipe haptics, never an extra double-tap tick",
            listOf(HapticFeedbackType.Confirm),
            haptics.events,
        )
        assertEquals(listOf(2), selectedPages)
    }

    @Test
    fun `pinch zoom disables pull and double tap refresh until reset`() {
        var refreshCount = 0
        val haptics = RecordingHapticFeedback()
        val state = contentState(messages = listOf(message(1, "Alice", "Corps du MP")))
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                    PrivateMessageThreadContent(
                        state = state,
                        isMultiRecipientHint = false,
                        callbacks = NO_OP_CALLBACKS.copy(onRefresh = { refreshCount++ }),
                    )
                }
            }
        }

        pullDownThread()
        assertEquals("the rest-state pull must reach the refresh callback", 1, refreshCount)

        pinchOutThread()
        compose.onNodeWithContentDescription(ZOOM_RESET_DESCRIPTION).assertIsDisplayed()
        pullDownThread()
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput { doubleClick() }

        assertEquals(
            "zoom must disarm both pull and double-tap refresh",
            1,
            refreshCount,
        )
        assertTrue(haptics.events.isEmpty())
        compose.onNodeWithContentDescription(ZOOM_RESET_DESCRIPTION).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(ZOOM_RESET_DESCRIPTION).assertDoesNotExist()
    }

    @Test
    fun `hiding the list without changing the page clears zoom with its reset chip`() {
        val content = swipeState(2)
        val page = mutableStateOf(content)
        mountSwipe(page, NO_OP_CALLBACKS)
        pinchOutThread()
        compose.onNodeWithContentDescription(ZOOM_RESET_DESCRIPTION).assertIsDisplayed()

        compose.runOnIdle { page.value = content.copy(mode = PrivateMessageThreadUiState.Mode.Error()) }
        compose.onNodeWithContentDescription(ZOOM_RESET_DESCRIPTION).assertDoesNotExist()
        compose.runOnIdle { page.value = content }

        compose.onNodeWithText("Body 2").assertIsDisplayed()
        compose.onNodeWithContentDescription(ZOOM_RESET_DESCRIPTION).assertDoesNotExist()
    }

    @Test
    fun `zoom resets when the feature owned conversation page key changes`() {
        val renderedPage = mutableStateOf(1)
        compose.setContent {
            val state = contentState(
                messages = listOf(message(renderedPage.value, "Alice", "Page ${renderedPage.value}")),
                page = renderedPage.value,
                totalPages = 2,
            )
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state,
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS,
                )
            }
        }

        pinchOutThread()
        compose.onNodeWithContentDescription(ZOOM_RESET_DESCRIPTION).assertIsDisplayed()

        compose.runOnIdle { renderedPage.value = 2 }
        compose.waitForIdle()

        compose.onNodeWithContentDescription(ZOOM_RESET_DESCRIPTION).assertDoesNotExist()
        compose.onNodeWithText("Page 2").assertIsDisplayed()
    }

    @Test
    fun `thread page swipe is suspended after the pinch engages`() {
        val selectedPages = mutableListOf<Int>()
        val state = contentState(
            messages = listOf(message(1, "Alice", "Corps du MP")),
            page = 1,
            totalPages = 3,
        )
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state,
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS.copy(
                        onSelectPage = { page, _ -> selectedPages += page },
                    ),
                )
            }
        }

        swipeThreadLeft()
        assertEquals("the shared magnifier must remain transparent at 1x", listOf(2), selectedPages)

        pinchOutThread()
        swipeThreadLeft()

        assertEquals("a zoomed MP must not dispatch a page swipe", listOf(2), selectedPages)
    }

    @Test
    fun `direct multi quote target still works while the reader is zoomed`() {
        var toggles = 0
        val state = contentState(
            messages = listOf(message(1, "Alice", "Corps du MP").copy(quoteRef = 1)),
            canReply = true,
        )
        mountState(
            state = state,
            callbacks = NO_OP_CALLBACKS.copy(
                onQuote = {},
                onToggleMultiQuote = { toggles++ },
            ),
        )

        val target = compose.onNodeWithContentDescription(QUOTE_TARGET_DESCRIPTION)
        target.performTouchInput { click() }
        assertEquals("the target must work at rest", 1, toggles)

        val targetAtRest = target.fetchSemanticsNode().boundsInRoot
        pinchOutThreadAround(anchorInRoot = targetAtRest.center)
        compose.onNodeWithContentDescription(ZOOM_RESET_DESCRIPTION).assertIsDisplayed()

        val readerBounds = compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG)
            .fetchSemanticsNode().boundsInRoot
        val zoomedTargetBounds = target.fetchSemanticsNode().boundsInRoot
        val scale = ANCHORED_PINCH_END_HALF_GAP_PX / ANCHORED_PINCH_START_HALF_GAP_PX
        assertEquals("the whole pinch must apply", targetAtRest.height * scale, zoomedTargetBounds.height, 0.5f)
        val resetBounds = compose.onNodeWithContentDescription(ZOOM_RESET_DESCRIPTION)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "the transformed multi-quote target center must stay inside the reader bounds: " +
                "target=$zoomedTargetBounds reader=$readerBounds",
            readerBounds.containsPoint(zoomedTargetBounds.center),
        )
        assertTrue(
            "the transformed multi-quote target must not overlap the zoom reset chip: " +
                "target=$zoomedTargetBounds reset=$resetBounds",
            !rectanglesOverlap(zoomedTargetBounds, resetBounds),
        )

        val visualTargetCenterInReader = zoomedTargetBounds.center - readerBounds.topLeft
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            click(visualTargetCenterInReader)
        }

        assertEquals("the zoom modifier must let tap gestures reach child targets", 2, toggles)
    }

    private fun pinchOutThread() {
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            down(0, center - Offset(0f, 150f))
            down(1, center + Offset(0f, 150f))
            repeat(10) { index ->
                val halfGap = 150f + 25f * (index + 1)
                updatePointerTo(0, center - Offset(0f, halfGap))
                updatePointerTo(1, center + Offset(0f, halfGap))
                move()
            }
            up(0)
            up(1)
        }
        compose.waitForIdle()
    }

    private fun pinchOutThreadAround(anchorInRoot: Offset) {
        val readerBounds = compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG)
            .fetchSemanticsNode().boundsInRoot
        val anchor = anchorInRoot - readerBounds.topLeft
        val startTopPointer = anchor - Offset(0f, ANCHORED_PINCH_START_HALF_GAP_PX)
        val startBottomPointer = anchor + Offset(0f, ANCHORED_PINCH_START_HALF_GAP_PX)
        assertTrue(
            "the anchored pinch first down must stay inside the reader: " +
                "point=$startTopPointer reader=$readerBounds",
            readerBounds.containsPoint(startTopPointer + readerBounds.topLeft),
        )
        assertTrue(
            "the anchored pinch second down must stay inside the reader: " +
                "point=$startBottomPointer reader=$readerBounds",
            readerBounds.containsPoint(startBottomPointer + readerBounds.topLeft),
        )
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            down(0, startTopPointer)
            down(1, startBottomPointer)
            repeat(ANCHORED_PINCH_STEPS) { index ->
                val progress = (index + 1).toFloat() / ANCHORED_PINCH_STEPS
                val halfGap = ANCHORED_PINCH_START_HALF_GAP_PX +
                    (ANCHORED_PINCH_END_HALF_GAP_PX - ANCHORED_PINCH_START_HALF_GAP_PX) * progress
                updatePointerTo(0, anchor - Offset(0f, halfGap))
                updatePointerTo(1, anchor + Offset(0f, halfGap))
                move()
            }
            up(0)
            up(1)
        }
        compose.waitForIdle()
    }

    private fun pullDownThread() {
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            down(0, center - Offset(0f, 300f))
            repeat(8) { moveBy(0, Offset(0f, 100f)) }
            up(0)
        }
        compose.waitForIdle()
    }

    private fun swipeThreadLeft() {
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            down(0, center)
            repeat(8) { moveBy(0, Offset(-60f, 0f)) }
            up(0)
        }
        compose.waitForIdle()
    }

    private fun doubleTapThreadAt(position: Offset) {
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            doubleClick(position = position)
        }
        compose.waitForIdle()
    }

    private fun visibleCardBounds() = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(PostCardShellContainerColorKey),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().map { node -> node.boundsInRoot }.sortedBy { bounds -> bounds.top }

    private fun freeVisibleCardPosition(): Offset {
        val card = visibleCardBounds().single()
        val reader = compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG)
            .fetchSemanticsNode().boundsInRoot
        return Offset(
            x = card.center.x - reader.left,
            y = card.bottom - reader.top - FREE_SURFACE_INSET_PX,
        )
    }

    private fun hiddenCardFreePosition(author: String): Offset {
        val label = compose.onNodeWithText("Post de $author masqué").fetchSemanticsNode().boundsInRoot
        val reader = compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG)
            .fetchSemanticsNode().boundsInRoot
        return Offset(
            x = label.left - reader.left - HIDDEN_TARGET_NEARBY_INSET_PX,
            y = label.center.y - reader.top,
        )
    }

    private fun setContent(
        mode: PrivateMessageThreadUiState.Mode,
        page: Int,
        totalPages: Int,
        fullWidthPosts: Boolean = false,
    ) {
        val request = PrivateMessageThreadRequest(threadId = THREAD_ID, page = page)
        val state = PrivateMessageThreadUiState(
            request = request,
            mode = mode,
            page = page,
            totalPages = totalPages,
            fullWidthPosts = fullWidthPosts,
        )
        mountState(state)
    }

    @Test
    fun `own editable message opens the shared editor in a one to one thread`() = editMenuRoutes(false)

    @Test
    fun `own editable message opens the shared editor in a group thread`() = editMenuRoutes(true)

    @Test
    fun `own message without toolbar opens the shared editor in a one to one thread`() = editMenuRoutes(false, false)

    @Test
    fun `own message without toolbar opens the shared editor in a group thread`() = editMenuRoutes(true, false)

    @Test
    fun `the direct edit button saves the departure anchor in a one to one thread`() = directEditRoutes(false)

    @Test
    fun `the direct edit button saves the departure anchor in a group thread`() = directEditRoutes(true)

    private fun directEditRoutes(group: Boolean) {
        val post = message(101, "Alice", "Owned body")
        val state = contentState(listOf(post), isMultiRecipient = group, canReply = true)
            .copy(connectedPseudo = "Alice", editActionsAvailable = true)
        val events = mutableListOf<String>()
        mountState(
            state,
            NO_OP_CALLBACKS.copy(
                onAnchorSettled = { events += "anchor" },
                onEdit = { events += "edit ${it.numreponse}" },
            ),
        )
        val footer = hasAnyAncestor(hasTestTag(MESSAGE_POST_ACTIONS_ROW_TAG))
        compose.runOnIdle { events.clear() }
        compose.onNode(hasText("Modifier") and footer).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("anchor", "edit 101"), events) }
    }

    private fun editMenuItem() = compose.onNode(
        hasText("Modifier") and !hasAnyAncestor(hasTestTag(MESSAGE_POST_ACTIONS_ROW_TAG)),
    )

    private fun editMenuRoutes(group: Boolean, isEditable: Boolean = true) {
        var edited: Int? = null
        val state = contentState(listOf(message(101, "Alice", "Owned body").copy(isEditable = isEditable)),
            isMultiRecipient = group, canReply = true).copy(connectedPseudo = "  aLiCe  ", editActionsAvailable = true)
        mountState(state, NO_OP_CALLBACKS.copy(onEdit = { edited = it.numreponse }))
        compose.onNodeWithContentDescription("Options du message").performClick()
        editMenuItem().assertIsDisplayed().performClick()
        compose.waitUntil(timeoutMillis = 2_000) { edited == 101 }
    }

    @Test
    fun `own message without toolbar never offers edit in a read only one to one thread`() =
        readOnlyEditMenuAbsent(false)

    @Test
    fun `own message without toolbar never offers edit in a read only group thread`() = readOnlyEditMenuAbsent(true)

    private fun readOnlyEditMenuAbsent(group: Boolean) {
        val state = contentState(listOf(message(101, "Alice", "Owned body")),
            isMultiRecipient = group, canReply = false).copy(connectedPseudo = "Alice", editActionsAvailable = true)
        mountState(state, NO_OP_CALLBACKS.copy(onEdit = {}))
        compose.onNodeWithText("Modifier").assertDoesNotExist()
        compose.onNodeWithContentDescription("Options du message").performClick()
        editMenuItem().assertDoesNotExist()
    }

    @Test
    fun `own previous page recap never offers fallback edit in a one to one thread`() = recapEditMenuAbsent(false, 0)

    @Test
    fun `own previous page recap never offers fallback edit in a group thread`() = recapEditMenuAbsent(true, 0)

    @Test
    fun `own previous page recap without tools never offers edit in a one to one thread`() =
        recapEditMenuAbsent(false, null)

    @Test
    fun `own previous page recap without tools never offers edit in a group thread`() = recapEditMenuAbsent(true, null)

    private fun recapEditMenuAbsent(group: Boolean, quoteRef: Int?) {
        val state = contentState(
            messages = listOf(
                message(101, "Alice", "Previous page recap").copy(quoteRef = quoteRef),
                message(102, "Alice", "Current page body"),
            ),
            page = 2,
            totalPages = 2,
            isMultiRecipient = group,
            canReply = true,
        ).copy(connectedPseudo = "Alice", editActionsAvailable = true)
        mountState(state, NO_OP_CALLBACKS.copy(onEdit = {}))
        compose.onAllNodes(hasText("Modifier")).assertCountEquals(1)
        compose.onAllNodesWithContentDescription("Options du message")[0].performClick()
        editMenuItem().assertDoesNotExist()
    }

    @Test
    fun `open menu follows refreshed edit permission and dispatches the current message`() {
        // Different pseudos isolate toolbar permission from the ownership fallback.
        val original = message(101, "Alice", "Cached body")
        val refreshed = original.copy(isEditable = true, citedCount = 2)
        val state = mutableStateOf(contentState(listOf(original), canReply = true).copy(
            connectedPseudo = "Bob",
            editActionsAvailable = true,
        ))
        var edited: Post? = null
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state.value,
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS.copy(onEdit = { edited = it }),
                )
            }
        }
        compose.onNodeWithContentDescription("Options du message").performClick()
        editMenuItem().assertDoesNotExist()

        compose.runOnIdle {
            val content = state.value.mode as PrivateMessageThreadUiState.Mode.Content
            state.value = state.value.copy(mode = content.copy(thread = content.thread.copy(
                messages = listOf(message(102, "Other", "Other body"), refreshed),
            )))
        }

        compose.onNodeWithText("Cité 2 fois").assertIsDisplayed()
        editMenuItem().assertIsDisplayed().performClick()
        compose.waitUntil(timeoutMillis = 2_000) { edited != null }
        assertEquals(refreshed, edited)
    }

    @Test
    fun `another authors message never offers edit in a one to one thread`() = editMenuAbsent(false)

    @Test
    fun `another authors message never offers edit in a group thread`() = editMenuAbsent(true)

    private fun editMenuAbsent(group: Boolean) {
        val state = contentState(listOf(message(101, "Bob", "Other body")),
            isMultiRecipient = group, canReply = true).copy(connectedPseudo = "Alice", editActionsAvailable = true)
        mountState(state, NO_OP_CALLBACKS.copy(onEdit = {}))
        compose.onNodeWithText("Modifier").assertDoesNotExist()
        compose.onNodeWithContentDescription("Options du message").performClick()
        editMenuItem().assertDoesNotExist()
    }

    @Test
    fun `storage conversation never offers edit even with a cold location cache`() {
        val state = contentState(listOf(message(101, "Alice", "Storage").copy(isEditable = true)), canReply = true)
        val mode = state.mode as PrivateMessageThreadUiState.Mode.Content
        mountState(state.copy(connectedPseudo = "Alice", editActionsAvailable = true,
            mode = mode.copy(thread = mode.thread.copy(
                subject = fr.forumhfr.redface2.core.domain.mpstorage.MpStorageRepository.STORAGE_SUBJECT_HASH))),
            NO_OP_CALLBACKS.copy(onEdit = {}))
        compose.onNodeWithText("Modifier").assertDoesNotExist()
        compose.onNodeWithContentDescription("Options du message").performClick()
        editMenuItem().assertDoesNotExist()
    }

    @Test
    fun `pending submit retries when connected pseudo changes without a new event`() {
        val result = PrivateMessageSubmitResult(18L, 1, "Alice")
        val pending = mutableStateOf<PrivateMessageSubmitResult?>(result)
        val connectedPseudo = mutableStateOf<String?>(null)
        val attempts = mutableListOf<String?>()
        val consumed = mutableListOf<PrivateMessageSubmitResult>()
        compose.setContent {
            PrivateMessageSubmitResultEffect(
                pendingSubmitResult = pending.value,
                connectedPseudo = connectedPseudo.value,
                applySubmitResult = {
                    attempts += connectedPseudo.value
                    connectedPseudo.value != null
                },
                onSubmitResultConsumed = {
                    consumed += it
                    pending.value = null
                },
            )
        }
        compose.runOnIdle {
            assertEquals(listOf<String?>(null), attempts)
            assertTrue(consumed.isEmpty())
            connectedPseudo.value = "Alice"
        }
        compose.runOnIdle {
            assertEquals(listOf(null, "Alice"), attempts)
            assertEquals(listOf(result), consumed)
            connectedPseudo.value = "Bob"
        }
        compose.runOnIdle {
            assertEquals(listOf(null, "Alice"), attempts)
            assertEquals(listOf(result), consumed)
        }
    }

    @Test
    fun `edit acknowledgement is displayed once and never replayed after presentation`() {
        compose.mainClock.autoAdvance = false
        val state = mutableStateOf(contentState(listOf(message(101, "Alice", "Edited body")))
            .copy(connectedPseudo = "Alice"))
        val mounted = mutableStateOf(true)
        val presentations = mutableListOf<Long>()
        val callbacks = NO_OP_CALLBACKS.copy(onEditAcknowledgementPresented = { id ->
            presentations += id
            state.value = state.value.copy(editAcknowledgement = null)
        })
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                if (mounted.value) {
                    PrivateMessageThreadContent(state.value, isMultiRecipientHint = false, callbacks = callbacks)
                }
            }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Message modifié").assertDoesNotExist()

        compose.runOnIdle { state.value = state.value.copy(editAcknowledgement = 18L) }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onAllNodes(hasText("Message modifié")).assertCountEquals(1)
        compose.onNodeWithText("Message modifié").assertIsDisplayed()
        assertEquals(listOf(18L), presentations)
        assertNull(state.value.editAcknowledgement)

        // Clearing the pending id and an unrelated recomposition must leave the visible snackbar.
        compose.runOnIdle { state.value = state.value.copy(showSignatures = true) }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Message modifié").assertIsDisplayed()
        assertEquals(listOf(18L), presentations)
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithText("Message modifié").assertDoesNotExist()

        // A fresh content host after navigation/rotation must not present the acknowledged id again.
        compose.runOnIdle { mounted.value = false }
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle { mounted.value = true }
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithText("Message modifié").assertDoesNotExist()
        assertEquals(listOf(18L), presentations)
    }

    private fun mountState(
        state: PrivateMessageThreadUiState,
        callbacks: PrivateMessageThreadCallbacks = NO_OP_CALLBACKS,
        fontScale: Float = 1f,
        uriHandler: UriHandler? = null,
        hapticFeedback: HapticFeedback? = null,
    ) {
        compose.setContent {
            val baseDensity = LocalDensity.current
            val platformUriHandler = LocalUriHandler.current
            val platformHapticFeedback = LocalHapticFeedback.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale),
                LocalUriHandler provides (uriHandler ?: platformUriHandler),
                LocalHapticFeedback provides (hapticFeedback ?: platformHapticFeedback),
            ) {
                RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                    PrivateMessageThreadContent(
                        state = state,
                        isMultiRecipientHint = false,
                        callbacks = callbacks,
                    )
                }
            }
        }
    }

    private fun mountQuoteBasket(
        state: MutableState<PrivateMessageThreadUiState>,
        basket: MutableState<List<QuoteSelection>>,
        showReader: MutableState<Boolean> = mutableStateOf(true),
        onMultiQuote: (Int, List<QuoteSelection>) -> Unit = { _, _ -> },
    ) {
        val appliedBlockedAuthors = mutableStateOf(emptyMap<String, Long>())
        compose.setContent {
            if (!showReader.value) return@setContent
            val threadState = state.value
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = threadState,
                    isMultiRecipientHint = false,
                    callbacks = NO_OP_CALLBACKS.copy(
                        onQuote = {},
                        onToggleMultiQuote = { selection ->
                            val current = basket.value
                            if (current.isEmpty()) {
                                val mode = threadState.mode as PrivateMessageThreadUiState.Mode.Content
                                appliedBlockedAuthors.value = mode.blockedAuthorsAddedAt.orEmpty()
                            }
                            val remaining = current.filterNot { it.numreponse == selection.numreponse }
                            basket.value = if (remaining == current) current + selection else remaining
                        },
                        onMultiQuote = onMultiQuote,
                        onPruneMultiQuotes = { ids, blockedAuthors ->
                            basket.value = basket.value.filterNot { it.numreponse in ids }
                            appliedBlockedAuthors.value = blockedAuthors
                        },
                    ),
                    presentation = PrivateMessageThreadPresentation(
                        multiQuoteSelections = basket.value,
                        appliedBlockedAuthors = appliedBlockedAuthors.value,
                    ),
                )
            }
        }
    }

    private fun interactiveGestureMessage(): Post = message(101, "Alice", "Réponse").copy(
        quoteRef = 4,
        profileId = 7,
        content = PostContent(
            blocks = listOf(
                PostBlock.Quote(
                    author = "Bob",
                    numreponse = 99,
                    page = 2,
                    content = PostContent(
                        blocks = listOf(
                            PostBlock.Paragraph(
                                inlines = listOf(PostInline.Text("Corps cité")),
                            ),
                        ),
                    ),
                ),
                PostBlock.Paragraph(
                    inlines = listOf(
                        PostInline.Link(
                            url = GESTURE_LINK_URL,
                            children = listOf(PostInline.Text("Lien cible")),
                        ),
                    ),
                ),
                PostBlock.Paragraph(
                    inlines = listOf(
                        PostInline.Link(
                            url = GESTURE_IMAGE_LINK_URL,
                            children = listOf(
                                PostInline.InlineImage(
                                    url = GESTURE_IMAGE_URL,
                                    description = "Image cible",
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )

    private fun multiRecipientState(subject: String): PrivateMessageThreadUiState {
        val base = contentState(
            messages = listOf(message(101, "Alice", "Corps du MP")),
            page = 987,
            totalPages = 1234,
            isMultiRecipient = true,
        )
        val content = base.mode as PrivateMessageThreadUiState.Mode.Content
        return base.copy(
            mode = content.copy(
                thread = content.thread.copy(
                    subject = subject,
                    correspondent = "Ce correspondant ne doit pas remplacer le libellé MultiMP",
                ),
            ),
        )
    }

    private fun textLayout(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        val readLayout = requireNotNull(
            compose.onNodeWithText(text, useUnmergedTree = true)
                .fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action,
        )
        assertTrue("the Text layout for '$text' must be readable", readLayout(layouts))
        return layouts.single()
    }

    @Suppress("LongParameterList") // Test state factory: every argument controls one independent contract.
    private fun contentState(
        messages: List<Post>,
        hiddenNumreponses: Set<Int> = emptySet(),
        blockedAuthorsAddedAt: Map<String, Long>? = emptyMap(),
        page: Int = 1,
        totalPages: Int = 1,
        isMultiRecipient: Boolean = false,
        canReply: Boolean = false,
    ): PrivateMessageThreadUiState {
        val request = PrivateMessageThreadRequest(threadId = THREAD_ID, page = page)
        return PrivateMessageThreadUiState(
            request = request,
            mode = PrivateMessageThreadUiState.Mode.Content(
                thread = PrivateMessageThread(
                    threadId = THREAD_ID,
                    subject = "Sujet",
                    correspondent = "Correspondant",
                    messages = messages,
                    page = page,
                    totalPages = totalPages,
                    canReply = canReply,
                    isMultiRecipient = isMultiRecipient,
                ),
                source = PrivateMessageThreadPage.Source.NETWORK,
                hiddenNumreponses = hiddenNumreponses,
                blockedAuthorsAddedAt = blockedAuthorsAddedAt,
            ),
            page = page,
            totalPages = totalPages,
        )
    }

    private fun message(
        numreponse: Int,
        author: String,
        body: String,
        signature: PostContent? = null,
    ): Post = Post(
        numreponse = numreponse,
        author = author,
        date = Instant.EPOCH.plusSeconds(numreponse.toLong()),
        content = PostContent(
            blocks = listOf(
                PostBlock.Paragraph(inlines = listOf(PostInline.Text(body))),
            ),
        ),
        avatarUrl = null,
        isEditable = false,
        isOwnPost = false,
        quotedAuthors = emptyList(),
        postIndex = null,
        signature = signature,
    )

    private class RecordingHapticFeedback : HapticFeedback {
        val events = mutableListOf<HapticFeedbackType>()

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            events += hapticFeedbackType
        }
    }

    private class RecordingUriHandler : UriHandler {
        val opened = mutableListOf<String>()

        override fun openUri(uri: String) {
            opened += uri
        }
    }

    private companion object {
        val HEADER_ICONS = PostActionPreferences(PostActionPlacement.TOP, PostActionFormat.ICONS)
        const val THREAD_ID = 42
        const val TARGET_INDEX = 10
        const val TARGET_AUTHOR = "Auteur 11"
        const val ANCHOR_TOLERANCE_PX = 0.5f
        const val QUOTE_TARGET_DESCRIPTION = "Ajouter à la citation multiple"
        const val ZOOM_RESET_DESCRIPTION = "Revenir au zoom normal"
        const val FREE_SURFACE_INSET_PX = 24f
        const val HIDDEN_TARGET_NEARBY_INSET_PX = 8f
        const val ANCHORED_PINCH_START_HALF_GAP_PX = 60f
        const val ANCHORED_PINCH_END_HALF_GAP_PX = 150f
        const val ANCHORED_PINCH_STEPS = 10
        const val GESTURE_IMAGE_URL = "https://rehost.diberie.com/Picture/Get/f/mp-double-tap.png"
        const val GESTURE_LINK_URL = "https://example.org/message-link"
        const val GESTURE_IMAGE_LINK_URL = "https://example.org/message-image-link"

        val NO_OP_CALLBACKS = PrivateMessageThreadCallbacks(
            onBack = {},
            onReply = {},
            onRetry = {},
            onRefresh = {},
            onSelectPage = { _, _ -> },
            onOpenRoster = {},
            onDismissRoster = {},
            onRetryRoster = {},
            onManageRecipients = {},
        )
    }
}

private fun Rect.containsPoint(point: Offset): Boolean =
    point.x in left..right && point.y in top..bottom

private fun rectanglesOverlap(first: Rect, second: Rect): Boolean =
    first.left < second.right && second.left < first.right && first.top < second.bottom && second.top < first.bottom
