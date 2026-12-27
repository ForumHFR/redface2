package fr.forumhfr.redface2.feature.flags

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** #385/#1827 — the list starts from the top when its unread filter changed, on screen or in Réglages. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class FlagFilterScrollResetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var listsShown by mutableStateOf(true)
    private var filter by mutableStateOf<Pair<FlagTab, Boolean>>(FlagTab.Favorite to false)
    private lateinit var lists: FlagTabListStates

    @Before
    fun setUp() {
        compose.setContent {
            val holder = rememberSaveableStateHolder()
            if (listsShown) {
                holder.SaveableStateProvider("flags") {
                    lists = rememberFlagTabListStates()
                    val tab = filter.first
                    val list = checkNotNull(lists.forTab(tab))
                    FlagScrollEffects(
                        params = FlagScrollEffectParams(
                            selectedTab = tab,
                            renderedTab = tab,
                            tabUnreadFilter = filter,
                            recallListToTop = false,
                            returningTab = null,
                        ),
                        listState = list,
                        onRecallConsumed = {},
                    )
                    LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
                        items(count = 100) { Text("Sujet $it", Modifier.height(48.dp)) }
                    }
                }
            }
        }
        scrollTo(FlagTab.Favorite, 40)
    }

    @Test
    fun `a filter changed while the lists are away brings its list back to the top`() {
        leaveAndReturn { filter = FlagTab.Favorite to true }

        assertEquals(0, list(FlagTab.Favorite).firstVisibleItemIndex)
    }

    @Test
    fun `the position is kept when no filter changed`() {
        leaveAndReturn {}

        assertEquals(40, list(FlagTab.Favorite).firstVisibleItemIndex)
    }

    @Test
    fun `a filter changed for another tab applies when that tab is shown`() {
        show(FlagTab.Red to false)
        scrollTo(FlagTab.Red, 30)
        show(FlagTab.Favorite to false)
        assertEquals(40, list(FlagTab.Favorite).firstVisibleItemIndex)

        leaveAndReturn {}
        show(FlagTab.Red to true)

        assertEquals(0, list(FlagTab.Red).firstVisibleItemIndex)
    }

    private fun leaveAndReturn(meanwhile: () -> Unit) {
        listsShown = false
        compose.waitForIdle()
        meanwhile()
        listsShown = true
        compose.waitForIdle()
    }

    private fun show(tabFilter: Pair<FlagTab, Boolean>) {
        filter = tabFilter
        compose.waitForIdle()
    }

    private fun scrollTo(tab: FlagTab, index: Int) {
        compose.runOnIdle { runBlocking { list(tab).scrollToItem(index) } }
        compose.waitForIdle()
        assertEquals(index, list(tab).firstVisibleItemIndex)
    }

    private fun list(tab: FlagTab): LazyListState = checkNotNull(lists.forTab(tab))
}
