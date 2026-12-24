package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalTestApi::class)
class PseudoSheenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private var today by mutableStateOf<LocalDate?>(LAST_DAY)
    private var sheens = emptyList<PseudoSheen?>()

    @Test
    fun `silver goes out at midnight after its last day, in an app left open`() {
        mount()
        assertEquals(listOf(PseudoSheen.GOLD, PseudoSheen.SILVER, null), sheens)

        composeTestRule.runOnUiThread { today = LAST_DAY.plusDays(1) }
        composeTestRule.waitForIdle()

        assertEquals(listOf(PseudoSheen.GOLD, null, null), sheens)
    }

    @Test
    fun `without a date there is no silver`() {
        today = null
        mount()

        assertEquals(listOf(PseudoSheen.GOLD, null, null), sheens)
    }

    private fun mount() {
        composeTestRule.setContent {
            RedfaceTheme(today = today) {
                sheens = listOf("XaTriX", "styx42", "Someone").map { rememberPseudoSheen(it) }
            }
        }
        composeTestRule.waitForIdle()
    }

    private companion object {
        val LAST_DAY: LocalDate = LocalDate.of(2026, 12, 27)
    }
}
