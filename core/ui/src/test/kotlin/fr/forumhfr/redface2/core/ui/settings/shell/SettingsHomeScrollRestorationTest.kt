package fr.forumhfr.redface2.core.ui.settings.shell

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.ui.R
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
@OptIn(ExperimentalTestApi::class)
class SettingsHomeScrollRestorationTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var listState: LazyListState
    private var restoredHeightIncrease = 0.dp

    @Test
    fun `restores the exact scroll position at the end of the list`() {
        val restoration = setContent()
        val before = scrollToEnd()

        restoration.emulateSavedInstanceStateRestore()

        assertEquals(before, scrollPosition())
    }

    @Test
    fun `restores the exact scroll position in the middle of the list`() {
        val restoration = setContent()
        compose.runOnIdle { listState.requestScrollToItem(index = 10, scrollOffset = 11) }
        val before = scrollPosition()
        assertEquals(10 to 11, before)

        restoration.emulateSavedInstanceStateRestore()

        assertEquals(before, scrollPosition())
    }

    @Test
    fun `restores the end when the search bar and viewport grow together`() {
        val restoration = setContent()
        val before = scrollToEnd()
        val oldPadding = compose.runOnIdle { listState.layoutInfo.beforeContentPadding }
        // Keep the space below the bar constant so the saved position is still the exact end.
        restoredHeightIncrease = 32.dp

        restoration.emulateSavedInstanceStateRestore()

        compose.runOnIdle { assertTrue(listState.layoutInfo.beforeContentPadding > oldPadding) }
        assertEquals(before, scrollPosition())
    }

    private fun setContent(): StateRestorationTester = StateRestorationTester(compose).also { restoration ->
        restoration.setContent {
            // Read the new height only when restoration creates a fresh composition.
            val heightIncrease = remember { restoredHeightIncrease }
            val state = rememberLazyListState()
            listState = state
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                SettingsHomeScreen(
                    groups = GROUPS,
                    searchPlaceholder = "Search settings",
                    menuContentDescription = "Menu",
                    searchContentDescription = "Open settings search",
                    onSearchClick = {},
                    onCategoryClick = {},
                    modifier = Modifier.height(320.dp + heightIncrease),
                    listState = state,
                    accountSlot = { Spacer(Modifier.size(width = 40.dp, height = 56.dp + heightIncrease)) },
                )
            }
        }
    }

    private fun scrollToEnd(): Pair<Int, Int> {
        compose.runOnIdle { listState.requestScrollToItem(listState.layoutInfo.totalItemsCount - 1) }
        return compose.runOnIdle {
            assertTrue(listState.canScrollBackward)
            assertFalse(listState.canScrollForward)
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }
    }

    private fun scrollPosition(): Pair<Int, Int> = compose.runOnIdle {
        listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
    }

    private companion object {
        val GROUPS = listOf(
            SettingsCategoryGroup(
                id = "settings",
                title = "Settings",
                categories = List(24) { index ->
                    SettingsCategoryUi("category-$index", "Category $index", null, R.drawable.ic_ms_settings)
                },
            ),
        )
    }
}
