package fr.forumhfr.redface2.core.ui.account

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
@OptIn(ExperimentalTestApi::class)
class RedfaceAccountMenuAlignmentTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the status and the version start with the actions`() {
        compose.setContent {
            RedfaceTheme(darkTheme = false) {
                RedfaceAccountMenu(
                    authState = AuthState.Anonymous,
                    versionName = "1.2.3",
                    versionCode = 4,
                    onLogin = {},
                    onLogout = {},
                    onOpenDiagnostics = {},
                    onReportContent = {},
                )
            }
        }
        compose.onNodeWithContentDescription("Ouvrir le menu compte").performClick()

        val action = start("Diagnostic")
        assertEquals(action, start("Anonyme"), TOLERANCE_DP)
        assertEquals(action, start("Redface 2 — v1.2.3 (build 4)"), TOLERANCE_DP)
    }

    private fun start(text: String): Float =
        compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().left.value

    private companion object {
        /** One physical pixel is a third of a dp here. */
        const val TOLERANCE_DP = 0.4f
    }
}
