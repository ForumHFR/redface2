package fr.forumhfr.redface2.feature.flags

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import fr.forumhfr.redface2.core.domain.auth.SessionExpiredException
import fr.forumhfr.redface2.core.domain.error.HfrRestBlock
import fr.forumhfr.redface2.core.domain.error.HfrRestBlockedException
import fr.forumhfr.redface2.core.domain.error.HfrServerException
import fr.forumhfr.redface2.core.domain.flags.FlagCategoryCoverage
import fr.forumhfr.redface2.core.domain.flags.FlagCoverage
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshCategory
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshIssue
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshStatus
import fr.forumhfr.redface2.core.domain.preferences.FontScalePreference
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagFailureKind
import fr.forumhfr.redface2.core.model.FlagSource
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.theme.ReadingDisplaySettings
import java.io.IOException
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
class FlagsRefreshBannerTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `both banners sit below the list without moving the first row`() {
        val content = FlagsContent.Flat(listOf(flagRow()))
        val ready = FlagsListUiState.Success(content)
        val displayed = mutableStateOf(ready)
        val topBarHeight = 64.dp
        mountFlagList(displayed, topBarHeight)

        val firstRow = compose.onNodeWithText("Android")
        val list = compose.onNodeWithTag(FLAGS_LIST_TEST_TAG)
        val banner = compose.onNodeWithTag(FLAGS_STATUS_BANNER_TEST_TAG)
        val initialListBounds = list.getUnclippedBoundsInRoot()
        val initialRowTop = firstRow.getUnclippedBoundsInRoot().top
        assertTrue(initialRowTop >= initialListBounds.top + topBarHeight)
        banner.assertDoesNotExist()

        val refreshFailed = state(FlagRefreshStatus.FAILED).copy(content = content)
        val restBlocked = state(FlagRefreshStatus.FAILED, FlagFailureKind.BLOCKED).copy(content = content)
        val cases = listOf(
            refreshFailed to "Échec · liste du",
            restBlocked to "Requêtes refusées par HFR",
        )
        for ((snapshot, message) in cases) {
            compose.runOnIdle { displayed.value = snapshot }

            summary(message, substring = true).assertIsDisplayed()
            val bounds = banner.assertIsDisplayed().getUnclippedBoundsInRoot()
            assertEquals(initialRowTop, firstRow.getUnclippedBoundsInRoot().top)
            assertEquals(list.getUnclippedBoundsInRoot().bottom, bounds.top)
            assertEquals(initialListBounds.bottom, bounds.bottom)
            assertEquals(initialListBounds.left, bounds.left)
            assertEquals(initialListBounds.right, bounds.right)

            compose.runOnIdle { displayed.value = ready }
            banner.assertDoesNotExist()
            assertEquals(initialRowTop, firstRow.getUnclippedBoundsInRoot().top)
        }
    }

    @Test
    fun `429 shows the remaining seconds and exposes a fixed resume time to TalkBack`() {
        val until = Instant.now().plusSeconds(42)
        val block = HfrRestBlock(until, 429)
        compose.setContent {
            RedfaceTheme { FlagsRestBlockedBanner(block, onRetry = {}) }
        }

        val layout = assertOneLine("HFR limite les requêtes · ", substring = true)
        assertTrue(layout.layoutInput.text.text.matches(Regex("HFR limite les requêtes · [0-9]+ s")))
        compose.onNodeWithText("Réessayer").assertDoesNotExist()
        val description = "HFR limite les requêtes. Nouvel essai possible à ${until.formatInLocalTime("HH:mm:ss")}."
        openDetails(description)
        compose.onNodeWithText(description).assertIsDisplayed()
        compose.onNodeWithText("Réessayer").assertDoesNotExist()
    }

    @Test
    fun `429 beyond 99 seconds shows minutes and padded seconds`() {
        val block = HfrRestBlock(Instant.now().plusSeconds(125), 429)
        compose.setContent {
            RedfaceTheme { FlagsRestBlockedBanner(block, onRetry = {}) }
        }

        val layout = assertOneLine("HFR limite les requêtes · ", substring = true)
        assertTrue(layout.layoutInput.text.text.matches(Regex("HFR limite les requêtes · [0-9]+ min [0-9]{2}")))
    }

    @Test
    fun `403 shows the version message and hides retry`() {
        val block = HfrRestBlock(Instant.now().plusSeconds(30), 403)
        compose.setContent {
            RedfaceTheme { FlagsRestBlockedBanner(block, onRetry = {}) }
        }

        assertOneLine("Version de l’app refusée par HFR")
        compose.onNodeWithText("Réessayer").assertDoesNotExist()
        val description = "HFR refuse les requêtes de cette version de l’app."
        openDetails(description)
        compose.onNodeWithText(description).assertIsDisplayed()
    }

    @Test
    fun `another active block hides retry until the pause ends`() {
        val block = mutableStateOf<HfrRestBlock?>(HfrRestBlock(Instant.now().plusSeconds(30), 503))
        var retried = false
        compose.setContent {
            RedfaceTheme { FlagsRestBlockedBanner(block.value, onRetry = { retried = true }) }
        }

        assertOneLine("Requêtes refusées par HFR")
        compose.onNodeWithText("Réessayer").assertDoesNotExist()
        compose.runOnIdle { block.value = null }
        assertOneLine("Requêtes refusées par HFR")
        compose.onNodeWithText("Réessayer").performClick()
        assertTrue(retried)
    }

    @Test
    fun `global marker never masks schema failures`() {
        mount(withGlobalMarker(state(FlagRefreshStatus.PARTIAL, FlagFailureKind.SCHEMA)))
        assertOneLine("Réponse HFR non reconnue")
        compose.onNodeWithText("Réessayer").assertHasClickAction()
    }

    @Test
    fun `global marker with a category in failure shows the partial banner`() {
        mount(withGlobalMarker(state(FlagRefreshStatus.PARTIAL)))
        assertOneLine("1 catégorie non actualisée")
        compose.onNodeWithText("Réessayer").assertHasClickAction()
    }

    @Test
    fun `global marker without failure and complete coverage both have no banner`() {
        val complete = state(FlagRefreshStatus.COMPLETE).let { state ->
            val bucket = state.coverage.categories.single().copy(failure = null)
            state.copy(coverage = FlagCoverage(listOf(bucket, bucket.copy(source = FlagSource.STICKY))))
        }
        val global = withGlobalMarker(state(FlagRefreshStatus.PARTIAL).copy(coverage = FlagCoverage()))
        val displayed = mutableStateOf(global)
        mountFlagList(displayed, 0.dp)
        val banner = compose.onNodeWithTag(FLAGS_STATUS_BANNER_TEST_TAG)
        banner.assertDoesNotExist()
        compose.runOnIdle { displayed.value = complete }
        banner.assertDoesNotExist()
    }

    @Test
    fun `active HFR pause takes precedence over a global marker without failure`() {
        val global = withGlobalMarker(state(FlagRefreshStatus.PARTIAL).copy(coverage = FlagCoverage()))
        mountFlagList(mutableStateOf(global), restBlock = HfrRestBlock(Instant.now().plusSeconds(30), 403))

        assertOneLine("Version de l’app refusée par HFR")
        compose.onNodeWithText("Réessayer").assertDoesNotExist()
    }

    @Test
    fun `unfinished category verification counts unverified categories`() {
        val initial = state(FlagRefreshStatus.PARTIAL)
        mount(initial.copy(coverage = FlagCoverage(initial.coverage.categories.map {
            it.copy(lastSuccessAt = null, failure = null)
        })))
        assertOneLine("1 catégorie non actualisée")
    }

    private fun withGlobalMarker(state: FlagsListUiState.Success) = state.copy(
        coverage = FlagCoverage(state.coverage.categories + FlagCategoryCoverage(
            0, FlagSource.GLOBAL, Instant.parse("2026-05-03T10:00:00Z"), Instant.parse("2026-05-03T10:00:00Z"),
        )),
    )

    @Test
    fun `partial details show the long message, cache date, named stickies and proxy setting`() {
        val state = state(FlagRefreshStatus.PARTIAL).copy(refreshIssue = FlagRefreshIssue(
            stickyCategories = listOf(FlagRefreshCategory(13, "Discussions")),
        ))
        var retries = 0
        mount(state, onRetry = { retries++ }, userProxyEnabled = true)
        val stickies = "Épinglés non chargés pour la catégorie Discussions."
        compose.onNodeWithText(stickies).assertDoesNotExist()

        openDetails("Liste partiellement actualisée : 1 catégorie non actualisée.")
        compose.onNodeWithText("Liste partiellement actualisée : 1 catégorie non actualisée.").assertIsDisplayed()
        compose.onNodeWithText("Liste du ${requireNotNull(state.cachedAt).formatInLocalTime("dd/MM à HH:mm")}.")
            .assertIsDisplayed()
        compose.onNodeWithText(stickies).assertIsDisplayed()
        compose.onNodeWithText("Requêtes via votre proxy").assertIsDisplayed()
        compose.onNode(hasText("Réessayer") and hasAnyAncestor(isDialog())).performClick()
        assertEquals(1, retries)
        compose.onNodeWithText(stickies).assertDoesNotExist()
    }

    @Test
    fun `details bound the list of named sticky categories`() {
        mount(state(FlagRefreshStatus.PARTIAL).copy(refreshIssue = FlagRefreshIssue(
            stickyCategories = listOf(
                FlagRefreshCategory(13, "Discussions"),
                FlagRefreshCategory(23, "Technologies Mobiles"),
                FlagRefreshCategory(32, "IA"),
            ),
        )))
        openDetails("Liste partiellement actualisée : 1 catégorie non actualisée.")
        compose.onNodeWithText("Épinglés non chargés pour les catégories Discussions, Technologies Mobiles +1.")
            .assertExists()
        compose.onNodeWithText("Requêtes via votre proxy").assertDoesNotExist()
    }

    @Test
    fun `missing sticky labels after a disk reload use a category count in details`() {
        mount(state(FlagRefreshStatus.PARTIAL).copy(refreshIssue = FlagRefreshIssue(
            stickyCategories = listOf(FlagRefreshCategory(23, null)),
        )))
        openDetails("Liste partiellement actualisée : 1 catégorie non actualisée.")
        compose.onNodeWithText("Épinglés non chargés pour 1 catégorie.").assertExists()
    }

    @Test
    fun `unverified migrated snapshot has no failure banner`() {
        mount(state(FlagRefreshStatus.UNVERIFIED).copy(coverage = FlagCoverage()))
        compose.onNodeWithTag(FLAGS_STATUS_BANNER_TEST_TAG).assertDoesNotExist()
        compose.onNodeWithText("Réessayer").assertDoesNotExist()
    }

    @Test
    fun `multiple failed categories use the plural form with an untruncated retry action`() {
        val state = state(FlagRefreshStatus.PARTIAL)
        val failed = state.coverage.categories.single()
        mount(state.copy(coverage = FlagCoverage(listOf(failed, failed.copy(cat = 23), failed.copy(cat = 32)))))
        assertOneLine("3 catégories non actualisées")
        val retry = textLayout(compose.onNodeWithText("Réessayer", useUnmergedTree = true))
        assertEquals(1, retry.lineCount)
        assertFalse(retry.isLineEllipsized(0))
        assertEquals("Réessayer".length, retry.getLineEnd(0))
        assertTrue(retry.getLineRight(0) <= retry.size.width + 1f)
    }

    @Test
    fun `partial warning stays visible with no displayed rows and offers retry`() {
        var retries = 0
        mount(state(FlagRefreshStatus.PARTIAL), onRetry = { retries++ })
        assertOneLine("1 catégorie non actualisée")
        compose.onNodeWithText("Réessayer").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun `failed empty cached list shows its date and retry`() {
        val state = state(FlagRefreshStatus.FAILED)
        mount(state)
        val cache = requireNotNull(state.cachedAt)
        assertOneLine("Échec · liste du ${cache.formatInLocalTime("dd/MM HH:mm")}")
        compose.onNodeWithText("Réessayer").assertHasClickAction()
        val description = "Liste du ${cache.formatInLocalTime("dd/MM à HH:mm")}. Actualisation impossible."
        openDetails(description)
        compose.onNodeWithText(description).assertIsDisplayed()
    }

    @Test
    fun `failure without cache shows the short message and retry`() {
        val displayed = mutableStateOf(state(FlagRefreshStatus.FAILED).copy(cachedAt = null))
        var retries = 0
        mountFlagList(displayed, onRefresh = { retries++ })

        assertOneLine("Actualisation impossible")
        compose.onNodeWithText("Réessayer").performClick()
        assertEquals(1, retries)
        val description = "Actualisation impossible. Les données disponibles sont affichées."
        openDetails(description)
        compose.onNodeWithText(description).assertIsDisplayed()
        compose.onNodeWithText("Liste du", substring = true).assertDoesNotExist()
    }

    @Test
    fun `listless network and server failures show a full screen error with retry`() {
        val displayed = mutableStateOf(FlagsListUiState.Failure(IOException("Offline")))
        var retries = 0
        mountFlagList(displayed, topBarHeight = 64.dp, onRefresh = { retries++ })

        compose.onNodeWithTag(FLAGS_STATUS_BANNER_TEST_TAG).assertDoesNotExist()
        compose.onNodeWithText("Pas de connexion").assertIsDisplayed()
        compose.onNodeWithText("Réessayer").performClick()
        assertEquals(1, retries)

        compose.runOnIdle { displayed.value = FlagsListUiState.Failure(HfrServerException(503, "redacted")) }
        compose.onNodeWithTag(FLAGS_STATUS_BANNER_TEST_TAG).assertDoesNotExist()
        compose.onNodeWithText("HFR est en panne (erreur serveur)").assertIsDisplayed()
        compose.onNodeWithText("Réessayer").assertHasClickAction()
    }

    @Test
    fun `listless session expiry shows a full screen error with the HFR login action`() {
        val displayed = mutableStateOf(FlagsListUiState.Failure(SessionExpiredException("redacted")))
        var logins = 0
        mountFlagList(displayed, topBarHeight = 64.dp, onLogin = { logins++ })

        compose.onNodeWithTag(FLAGS_STATUS_BANNER_TEST_TAG).assertDoesNotExist()
        compose.onNodeWithText("Session HFR expirée. Reconnectez-vous pour actualiser vos drapeaux.")
            .assertIsDisplayed()
        compose.onNodeWithText("Réessayer").assertDoesNotExist()
        compose.onNodeWithText("Se connecter à HFR").performClick()
        assertEquals(1, logins)
    }

    @Test
    fun `listless HFR pause shows only the pause banner`() {
        val displayed = mutableStateOf(FlagsListUiState.Failure(HfrRestBlockedException(403)))
        mountFlagList(displayed, restBlock = HfrRestBlock(Instant.now().plusSeconds(30), 403))

        assertOneLine("Version de l’app refusée par HFR")
        compose.onNodeWithText("Pas de connexion").assertDoesNotExist()
        compose.onNodeWithText("Réessayer").assertDoesNotExist()
    }

    @Test
    fun `session expiry uses a login action and a long reconnect message`() {
        var logins = 0
        mount(state(FlagRefreshStatus.FAILED, FlagFailureKind.SESSION), onLogin = { logins++ })
        assertOneLine("Session HFR expirée")
        compose.onNodeWithText("Réessayer").assertDoesNotExist()
        compose.onNodeWithText("Se connecter").performClick()
        assertEquals(1, logins)
        val description = "Session HFR expirée. Reconnectez-vous pour actualiser vos drapeaux."
        openDetails(description)
        compose.onNodeWithText(description).assertIsDisplayed()
    }

    @Test
    fun `schema failure has a separate label and retry`() {
        mount(state(FlagRefreshStatus.FAILED, FlagFailureKind.SCHEMA))
        assertOneLine("Réponse HFR non reconnue")
        compose.onNodeWithText("Réessayer").assertHasClickAction()
        val description = "Réponse HFR non reconnue. Les données disponibles sont affichées."
        openDetails(description)
        compose.onNodeWithText(description).assertIsDisplayed()
    }

    @Test
    fun `at font scale 1 point 3 retry is a separate accessible icon`() {
        var retries = 0
        mount(state(FlagRefreshStatus.PARTIAL), onRetry = { retries++ }, fonts = MountFonts(system = 1.3f))
        assertOneLine("1 catégorie non actualisée")
        compose.onNodeWithText("Réessayer").assertDoesNotExist()
        compose.onNodeWithContentDescription("Réessayer").assertHasClickAction().performClick()
        assertEquals(1, retries)
    }

    @Test
    fun `at font scale 1 point 3 login is a separate accessible icon`() {
        var logins = 0
        mount(
            state(FlagRefreshStatus.FAILED, FlagFailureKind.SESSION),
            onLogin = { logins++ },
            fonts = MountFonts(system = 1.3f),
        )
        assertOneLine("Session HFR expirée")
        compose.onNodeWithText("Se connecter").assertDoesNotExist()
        compose.onNodeWithContentDescription("Se connecter").assertHasClickAction().performClick()
        assertEquals(1, logins)
    }

    @Test
    fun `the reading font preset combines with the system font scale for the retry icon`() {
        mount(state(FlagRefreshStatus.PARTIAL), fonts = MountFonts(system = 1.15f, app = FontScalePreference.L))

        compose.onNodeWithText("Réessayer").assertDoesNotExist()
        compose.onNodeWithContentDescription("Réessayer").assertIsDisplayed().assertHasClickAction()
    }

    private fun summary(label: String, substring: Boolean = false) =
        compose.onNodeWithText(label, substring = substring, useUnmergedTree = true)

    private fun assertOneLine(label: String, substring: Boolean = false): TextLayoutResult {
        val layout = textLayout(summary(label, substring).assertIsDisplayed())
        assertEquals(1, layout.layoutInput.maxLines)
        assertEquals(1, layout.lineCount)
        return layout
    }

    private fun textLayout(node: SemanticsNodeInteraction): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        val read = requireNotNull(node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action)
        assertTrue(read(layouts))
        return layouts.single()
    }

    private fun openDetails(description: String) {
        val details = compose.onNodeWithContentDescription(description).assertHasClickAction()
        val config = details.fetchSemanticsNode().config
        assertEquals(Role.Button, config[SemanticsProperties.Role])
        assertEquals(LiveRegionMode.Polite, config[SemanticsProperties.LiveRegion])
        assertEquals("Détails", config[SemanticsActions.OnClick].label)
        assertTrue(details.getUnclippedBoundsInRoot().height >= 48.dp)
        details.performClick()
    }

    private fun mount(
        state: FlagsListUiState.Success,
        onRetry: () -> Unit = {},
        onLogin: () -> Unit = {},
        userProxyEnabled: Boolean = false,
        fonts: MountFonts = MountFonts(),
    ) {
        compose.setContent {
            val density = Density(LocalDensity.current.density, fonts.system)
            CompositionLocalProvider(LocalDensity provides density) {
                RedfaceTheme(
                    darkTheme = false,
                    amoledTheme = false,
                    dynamicColor = false,
                    reading = ReadingDisplaySettings(fontScale = fonts.app),
                ) {
                    FlagsRefreshBanner(state, onRetry, onLogin, userProxyEnabled)
                }
            }
        }
    }

    private fun mountFlagList(
        displayed: State<FlagsListUiState>,
        topBarHeight: Dp = 0.dp,
        restBlock: HfrRestBlock? = null,
        onRefresh: () -> Unit = {},
        onLogin: () -> Unit = {},
    ) {
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalFlagsContentTopPadding provides topBarHeight) {
                    FlagListBody(
                        state = FlagsBodyState(
                            selectedTab = FlagTab.Cyan,
                            flagsState = displayed.value,
                            cyanShowsRead = false,
                            isRefreshing = false,
                            removeFlagState = RemoveFlagState.Idle,
                            showDtTab = false,
                            dtListState = DtListUiState.Loading,
                            dtShowsRead = false,
                            dtIsRefreshing = false,
                            restBlock = restBlock,
                        ),
                        actions = AuthenticatedActions(
                            onSelectTab = {},
                            onOpenFlag = {},
                            onRefresh = onRefresh,
                            onLoginRequested = onLogin,
                            onLongPressFlag = {},
                            onOpenCategory = {},
                        ),
                        listState = rememberLazyListState(),
                        manualRefresh = false,
                        onManualRefresh = {},
                    )
                }
            }
        }
    }

    private fun flagRow() = Flag(
        cat = 23,
        subcat = null,
        topicId = 1,
        title = "Android",
        totalPages = 1,
        replyCount = 0,
        type = FlagType.CYAN,
        hasUnread = true,
        lastReadPage = 1,
        lastPostReadId = null,
        firstPostAuthor = "",
        lastReplyAuthor = "",
        lastReplyAt = "",
    ).toFlagRowUiModel(MarkerStyle.STRIPE)

    private fun state(status: FlagRefreshStatus, failure: FlagFailureKind = FlagFailureKind.NETWORK) =
        FlagsListUiState.Success(
            FlagsContent.Flat(emptyList()),
            coverage = FlagCoverage(listOf(FlagCategoryCoverage(13, FlagSource.BUCKET,
                Instant.parse("2026-05-03T10:00:00Z"), Instant.parse("2026-05-03T11:00:00Z"), failure))),
            refreshStatus = status,
            cachedAt = Instant.parse("2026-05-03T10:00:00Z"),
        )
}

/** System font scale and app reading preset for one mounted banner. */
private data class MountFonts(
    val system: Float = 1f,
    val app: FontScalePreference = FontScalePreference.M,
)
