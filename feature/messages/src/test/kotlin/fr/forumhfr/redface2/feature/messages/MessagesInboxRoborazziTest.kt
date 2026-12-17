package fr.forumhfr.redface2.feature.messages

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import fr.forumhfr.redface2.core.model.messages.PrivateMessageSummary
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.testing.captureRoboImage
import io.mockk.every
import io.mockk.mockk
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h760dp-port-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class MessagesInboxRoborazziTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun periodHeadingsLight() = captureInbox(dark = false, name = "messages_inbox_period_headers_light")

    @Test
    fun periodHeadingsDark() = captureInbox(dark = true, name = "messages_inbox_period_headers_dark")

    private fun captureInbox(dark: Boolean, name: String) {
        val clock = Clock.fixed(Instant.parse("2026-12-15T12:00:00Z"), ZoneOffset.UTC)
        val conversations = listOf(
            PrivateMessageSummary(
                threadId = 1,
                correspondent = "PlumeBleue",
                subject = "Balade en forêt",
                date = Instant.parse("2026-12-12T10:00:00Z"),
                hasUnread = true,
            ),
            PrivateMessageSummary(
                threadId = 2,
                correspondent = "NuageVert",
                subject = "Photos du marché",
                date = Instant.parse("2026-12-03T11:00:00Z"),
                hasUnread = false,
            ),
            PrivateMessageSummary(
                threadId = 3,
                correspondent = "",
                subject = "Atelier de novembre",
                date = Instant.parse("2026-11-28T15:00:00Z"),
                hasUnread = true,
                isMultiRecipient = true,
            ),
            PrivateMessageSummary(
                threadId = 4,
                correspondent = "ÉtoileDorée",
                subject = "Recettes à partager",
                date = Instant.parse("2025-11-18T16:30:00Z"),
                hasUnread = false,
            ),
        )
        val inboxState = MessagesUiState(
            mode = MessagesUiState.Mode.Content(conversations, clock.instant()),
            totalPages = 2,
        )
        val viewModel = mockk<MessagesViewModel>(relaxed = true) {
            every { state } returns MutableStateFlow(inboxState)
        }

        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
                RedfaceTheme(darkTheme = dark, amoledTheme = false, dynamicColor = false) {
                    MessagesScreen(
                        onOpenThread = { _, _, _, _, _ -> },
                        onComposeNew = {},
                        viewModel = viewModel,
                    )
                }
            }
        }

        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        for (label in listOf("Décembre", "Novembre", "2025")) {
            compose.onNodeWithText(label).assertIsDisplayed().assert(heading)
        }
        compose.onRoot().captureRoboImage(filePath = "src/test/screenshots/$name.png")
    }
}
