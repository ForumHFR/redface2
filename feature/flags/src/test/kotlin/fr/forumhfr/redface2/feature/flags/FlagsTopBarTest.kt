package fr.forumhfr.redface2.feature.flags

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import fr.forumhfr.redface2.core.domain.flags.FlagCategoryCoverage
import fr.forumhfr.redface2.core.domain.flags.FlagCoverage
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshStatus
import fr.forumhfr.redface2.core.model.FlagFailureKind
import fr.forumhfr.redface2.core.model.FlagSource
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
class FlagsTopBarTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `global-only coverage on an empty tab opens its limits and restores menu focus`() {
        mount(mutableStateOf(snapshot(listOf(global), FlagRefreshStatus.PARTIAL)))
        menu().performClick()
        compose.onNodeWithText("Limites de la requête unique").performClick()

        compose.onNodeWithText("Requête unique : ce qui n’est pas actualisé").assertIsDisplayed()
        compose.onNodeWithText(
            "L’actualisation par requête unique (réglage expérimental) allège la charge sur HFR, mais HFR ne renvoie " +
                "pas tout par cette voie : les sujets épinglés gardent leur dernier état connu, et un drapeau retiré " +
                "ailleurs que dans l’app reste affiché. Pour tout actualiser : Réglages › Compte HFR et à propos › " +
                "Ouvrir le diagnostic › Actualisation expérimentale des drapeaux, puis « Socle ».",
        ).assertIsDisplayed()
        compose.onNodeWithText("Fermer").performClick()
        compose.onNodeWithText("Requête unique : ce qui n’est pas actualisé").assertDoesNotExist()
        menu().assertIsFocused()
    }

    @Test
    fun `coverage with a failed category and complete coverage both omit the limits menu entry`() {
        val category = FlagCategoryCoverage(13, FlagSource.BUCKET, lastSuccess, lastSuccess)
        val failed = category.copy(failure = FlagFailureKind.NETWORK)
        val complete = snapshot(listOf(category, category.copy(source = FlagSource.STICKY)), FlagRefreshStatus.COMPLETE)
        val displayed = mutableStateOf(snapshot(listOf(global, failed), FlagRefreshStatus.PARTIAL))
        mount(displayed)
        menu().performClick()
        val entry = compose.onNodeWithText("Limites de la requête unique")
        entry.assertDoesNotExist()

        compose.runOnIdle { displayed.value = complete }
        entry.assertDoesNotExist()
    }

    @Test
    fun `manual mode shows a read-only label with the time when known and automatic mode hides it`() {
        val today = Instant.now()
        val marker = global.copy(lastSuccessAt = today, lastAttemptAt = today)
        val displayed = mutableStateOf(snapshot(listOf(marker), FlagRefreshStatus.PARTIAL))
        val automatic = mutableStateOf(false)
        mount(displayed, automatic)
        menu().performClick()

        val time = today.formatInLocalTime("HH:mm")
        val timed = compose.onNodeWithText("Actualisation manuelle · dernière à $time")
        timed.assertIsDisplayed().assertHasNoClickAction()

        compose.runOnIdle { displayed.value = snapshot(emptyList(), FlagRefreshStatus.UNVERIFIED) }
        timed.assertDoesNotExist()
        val untimed = compose.onNodeWithText("Actualisation manuelle")
        untimed.assertIsDisplayed().assertHasNoClickAction()

        compose.runOnIdle { automatic.value = true }
        untimed.assertDoesNotExist()
        timed.assertDoesNotExist()
    }

    @Test
    fun `manual mode omits the refresh label on the DT tab`() {
        mount(mutableStateOf(null), automatic = mutableStateOf(false), currentTab = FlagTab.Dt)
        compose.onNodeWithContentDescription("Onglet : DT").performClick()

        compose.onNodeWithText("Cyan").assertIsDisplayed()
        compose.onNodeWithText("Actualisation manuelle", substring = true).assertDoesNotExist()
    }

    @Test
    fun `manual mode shows the date and time for a refresh on another day`() {
        val zone = ZoneId.systemDefault()
        val yesterday = LocalDate.now(zone).minusDays(1)
        val previousRefresh = yesterday.atTime(19, 30).atZone(zone).toInstant()
        val marker = global.copy(lastSuccessAt = previousRefresh, lastAttemptAt = previousRefresh)
        mount(mutableStateOf(snapshot(listOf(marker), FlagRefreshStatus.PARTIAL)), automatic = mutableStateOf(false))
        menu().performClick()

        val date = yesterday.format(DateTimeFormatter.ofPattern("dd/MM"))
        compose.onNodeWithText("Actualisation manuelle · dernière le $date à 19:30")
            .assertIsDisplayed().assertHasNoClickAction()
    }

    private fun menu() = compose.onNodeWithContentDescription("Onglet : Mes sujets")

    private fun mount(
        displayed: State<FlagsListUiState?>,
        automatic: State<Boolean> = mutableStateOf(true),
        currentTab: FlagTab = FlagTab.Cyan,
    ) {
        compose.setContent {
            RedfaceTheme {
                val snapshot = displayed.value
                FlagsTopBar(
                    state = FlagsAppBarState(
                        currentTabColor = Color.Cyan,
                        tabs = listOf(
                            FlagTabEntry(FlagTab.Cyan, "Cyan", Color.Cyan),
                            FlagTabEntry(FlagTab.Dt, "DT", Color.Gray),
                        ),
                        searchEnabled = false,
                        query = "",
                        searchActive = false,
                        currentTab = currentTab,
                        readFilterShowsRead = null,
                        showGlobalLimits = snapshot.showsGlobalLimits,
                        flagsAutoRefresh = automatic.value,
                        lastSuccessfulRefreshAt = snapshot.lastSuccessfulRefreshAt,
                    ),
                    onSelectTab = {},
                    onQueryChange = {},
                    onSearchActiveChange = {},
                    onOpenViewSettings = {},
                    accountMenu = {},
                )
            }
        }
    }

    private fun snapshot(coverage: List<FlagCategoryCoverage>, status: FlagRefreshStatus) =
        FlagsListUiState.Success(FlagsContent.Flat(emptyList()), FlagCoverage(coverage), status)

    private val lastSuccess = Instant.parse("2026-12-05T19:30:00Z")
    private val global = FlagCategoryCoverage(0, FlagSource.LEGACY_UNKNOWN, lastSuccess, lastSuccess)
}
