package fr.forumhfr.redface2.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuite
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldLayout
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.core.net.toUri
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.ui.NavDisplay
import fr.forumhfr.redface2.BuildConfig
import fr.forumhfr.redface2.R
import fr.forumhfr.redface2.core.domain.blacklist.canonicalizePseudo
import fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest
import fr.forumhfr.redface2.core.ui.R as CoreUiR
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.write.QuoteScope
import fr.forumhfr.redface2.core.model.write.QuoteSelection
import fr.forumhfr.redface2.core.model.messages.PrivateMessageSummary
import fr.forumhfr.redface2.core.domain.preferences.ImmersiveNavBarReveal
import fr.forumhfr.redface2.core.domain.preferences.shouldRevealNavBar
import fr.forumhfr.redface2.core.domain.preferences.StartScreenChoice
import fr.forumhfr.redface2.core.domain.preferences.ThemeMode
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.account.RedfaceAccountMenu
import fr.forumhfr.redface2.core.ui.browser.LocalAlwaysAskLinkApp
import fr.forumhfr.redface2.core.ui.browser.openUrlInExternalBrowser
import fr.forumhfr.redface2.core.ui.debug.DebugBoundsOverlay
import fr.forumhfr.redface2.core.ui.post.LocalNeighbourImagePolicy
import fr.forumhfr.redface2.core.ui.post.sharePostImageUrl
import fr.forumhfr.redface2.core.ui.theme.ChristmasSnowfall
import fr.forumhfr.redface2.core.ui.theme.NewYearFireworks
import fr.forumhfr.redface2.core.ui.theme.SeasonalStatusBar
import fr.forumhfr.redface2.core.ui.theme.ReadingDisplaySettings
import fr.forumhfr.redface2.core.ui.theme.rememberForumToday
import fr.forumhfr.redface2.core.ui.viewer.ImageViewerRequest
import fr.forumhfr.redface2.core.ui.viewer.ImageViewerScreen
import fr.forumhfr.redface2.core.ui.viewer.SystemBarsOwnerEffect
import fr.forumhfr.redface2.feature.auth.LoginScreen
import fr.forumhfr.redface2.feature.editor.PostEditorMode
import fr.forumhfr.redface2.feature.editor.PostEditorTarget
import fr.forumhfr.redface2.feature.editor.PostEditorRequest
import fr.forumhfr.redface2.feature.editor.TopicFormRequest
import fr.forumhfr.redface2.feature.editor.PostEditorScreen
import fr.forumhfr.redface2.feature.editor.TopicFormMode
import fr.forumhfr.redface2.feature.editor.TopicFormScreen
import fr.forumhfr.redface2.feature.flags.FlagTopicReturn
import fr.forumhfr.redface2.feature.flags.FlagsRoute
import fr.forumhfr.redface2.feature.flags.FlagsViewSettingsScreen
import fr.forumhfr.redface2.feature.flags.flagsViewSettingsSearchTerms
import fr.forumhfr.redface2.feature.forum.CategoryRequest
import fr.forumhfr.redface2.feature.forum.ForumCategoryScreen
import fr.forumhfr.redface2.feature.forum.ForumScreen
import fr.forumhfr.redface2.feature.messages.MessagesScreen
import fr.forumhfr.redface2.feature.messages.PrivateMessageComposeScreen
import fr.forumhfr.redface2.feature.messages.PrivateMessageReplyRequest
import fr.forumhfr.redface2.feature.messages.PrivateMessageReplyScreen
import fr.forumhfr.redface2.feature.messages.PrivateMessageSubmitResult
import fr.forumhfr.redface2.feature.messages.PrivateMessageThreadRequest
import fr.forumhfr.redface2.feature.messages.PrivateMessageThreadScreen
import fr.forumhfr.redface2.feature.profile.ProfilePreviewSheet
import fr.forumhfr.redface2.feature.profile.ProfileRoute
import fr.forumhfr.redface2.feature.profile.ProfileViewModel
import fr.forumhfr.redface2.feature.search.SearchScreen
import fr.forumhfr.redface2.feature.settings.NetworkStatsScreen
import fr.forumhfr.redface2.feature.settings.MyImagesScreen
import fr.forumhfr.redface2.feature.settings.SanctionsScreen
import fr.forumhfr.redface2.feature.settings.SettingsAccountAboutScreen
import fr.forumhfr.redface2.feature.settings.SettingsColorsScreen
import fr.forumhfr.redface2.feature.settings.SettingsCategoryDetailScreen
import fr.forumhfr.redface2.feature.settings.SettingsDisplayScreen
import fr.forumhfr.redface2.feature.settings.SettingsImagesScreen
import fr.forumhfr.redface2.feature.settings.SettingsMaintenanceScreen
import fr.forumhfr.redface2.feature.settings.SettingsBlacklistScreen
import fr.forumhfr.redface2.feature.settings.SettingsProxyScreen
import fr.forumhfr.redface2.feature.settings.SettingsScreen
import fr.forumhfr.redface2.feature.topic.ModerationAlertLinkIntent
import fr.forumhfr.redface2.feature.topic.ModerationAlertLinkTarget
import fr.forumhfr.redface2.feature.topic.ModerationAlertLinkViewModel
import fr.forumhfr.redface2.feature.topic.TopicRequest
import fr.forumhfr.redface2.feature.topic.PostImageActionsViewModel
import fr.forumhfr.redface2.feature.topic.TopicScreen
import fr.forumhfr.redface2.feature.topic.TopicScrollAnchor
import fr.forumhfr.redface2.core.model.write.PostSubmitOperation
import fr.forumhfr.redface2.feature.topic.R as TopicR
import java.security.MessageDigest
import java.time.Instant
import kotlinx.serialization.Serializable
import androidx.compose.material3.ExperimentalMaterial3Api

@Serializable
sealed interface RedfaceNavKey : NavKey

@Serializable
data object FlagsListRoute : RedfaceNavKey

@Serializable
data object ForumRoute : RedfaceNavKey

@Serializable
data object SearchRoute : RedfaceNavKey

/**
 * Author-only search pushed from the profile's « Derniers messages » button. A separate
 * route (NOT a parameter on [SearchRoute]) so the search tab root stays a serializable
 * `data object` — saved back stacks from previous app versions keep restoring — and so
 * the pushed screen gets its own nav-entry ViewModelStore, leaving the tab's idle
 * search state untouched. The entry pre-fills the author field and fires immediately
 * (cf. `SearchViewModel.initialPseudo`).
 */
@Serializable
data class SearchUserPostsRoute(val pseudo: String) : RedfaceNavKey

@Serializable
data object MessagesRoute : RedfaceNavKey

/** Restorable, self-contained fullscreen image viewer destination (#182). */
@Serializable
data class ImageViewerRoute(
    val sourceUrl: String,
    val previewUrl: String,
    val externalUrl: String,
    val description: String? = null,
    val diskCache: Boolean = true,
) : RedfaceNavKey {
    init {
        require(sourceUrl.isNotBlank()) { "Image viewer source URL must not be blank" }
    }
}

@Serializable
data class PrivateMessageThreadRoute(
    val threadId: Int,
    val page: Int = 1,
    /**
     * DEAD since #1040 lot 6 (PR 2) — the editor outcome now reaches the retained conversation
     * ViewModel through an in-memory, account/thread-scoped handoff. Kept unread for navigation
     * serialization compatibility: removing a route field is outside this PR.
     */
    val submitSignal: Long? = null,
) : RedfaceNavKey

/** Private edit restoration carries coordinates only, never a body, subject or token. */
@Serializable
data class PrivateMessageEditRoute(
    val threadId: Int,
    val page: Int,
    val numreponse: Int,
) : RedfaceNavKey {
    init { require(threadId > 0 && page > 0 && numreponse > 0) }
    override fun toString(): String = "PrivateMessageEditRoute([redacted])"
}

@Serializable
data class PrivateMessageReplyRoute(
    val threadId: Int,
    val page: Int = 1,
    /**
     * #618 — when true, the reply composer auto-opens its « Gérer les destinataires » bottom sheet on
     * mount (once the form has loaded and the owner-only member editor is available). Set by the
     * « Gérer les destinataires » entry of the conversation's Participants sheet; `false` on the
     * normal « Répondre » path. A plain serializable Boolean — kotlinx-serialization handles it with
     * no custom NavType.
     */
    val openRecipientManager: Boolean = false,
    /**
     * #1074 — legacy quote coordinates, kept so an older serialised back stack still decodes. Since
     * #1450 (ED-132 v0.7.8) they are never written nor read: the quote request is durable in the
     * owner's draft row, enqueued before this route is pushed.
     */
    val quotedNumreponse: Int? = null,
    /** Legacy HFR reference, including zero for a recap; paired with [quotedNumreponse]. */
    val quoteRef: Int? = null,
    /** #868-#870, ED-88 — true for a « Citer N » launch: its durable quote delivery empties the basket. */
    val consumesQuoteBasket: Boolean = false,
) : RedfaceNavKey {
    init {
        require((quotedNumreponse == null) == (quoteRef == null)) {
            "Private-message quote target and ref must be present together"
        }
        require(!openRecipientManager || quotedNumreponse == null) {
            "Private-message quote cannot open the recipient manager"
        }
        quotedNumreponse?.let { require(it > 0) { "Private-message quote target must be positive" } }
        quoteRef?.let { require(it >= 0) { "Private-message quote ref must be non-negative" } }
    }
}

/**
 * #301 follow-up — standalone new-conversation composer, pushed from the MP list's « Nouveau »
 * button. [prefilledRecipient] rides HFR's `dest=` GET parameter and seeds the recipients field
 * (future « envoyer un MP à ce membre » entry points) ; the list button passes none.
 */
@Serializable
data class PrivateMessageComposeRoute(
    val prefilledRecipient: String? = null,
) : RedfaceNavKey

/**
 * Full-screen editor routes hide the navigation suite so their IME-pinned submit bar sits at the
 * window bottom (and to avoid dropping the draft on a tab switch). Extracted from `RedfaceApp` to
 * keep its cyclomatic complexity in check.
 */
internal fun NavKey?.hidesNavigationSuite(): Boolean =
    isEditorRoute() || this is ImageViewerRoute || this is ReportContentRoute

private fun NavKey?.isEditorRoute(): Boolean = when (this) {
    is PostEditorRoute, is TopicFormRoute, is PrivateMessageReplyRoute,
    is PrivateMessageEditRoute, is PrivateMessageComposeRoute -> true
    else -> false
}

/** One seasonal animation per kind of view; none over a full-screen editor or the image viewer. */
private fun NavKey?.seasonalViewKey(): String? = takeUnless { it.hidesNavigationSuite() }?.javaClass?.name

/** Settings above a live editor keep tab switching unavailable even when another route covers them. */
internal fun List<NavKey>.hidesNavigationSuite(): Boolean {
    val editorIndex = indexOfFirst { it.isEditorRoute() }
    val settingsCoverEditor = editorIndex >= 0 && indexOfLast { it is SettingsCategoryRoute } > editorIndex
    return lastOrNull().hidesNavigationSuite() || settingsCoverEditor
}

/**
 * #494 — type de barre de navigation à passer au [NavigationSuiteScaffoldLayout]. Sur téléphone l'adaptatif
 * renvoie `NavigationBar` (80dp) ; on lui substitue `ShortNavigationBarCompact` (M3 Expressive, ~64dp,
 * icône au-dessus du label, labels conservés, cible tactile ≥48dp). Les autres formes (rail/drawer sur
 * largeur medium/expanded) restent telles quelles ; la navigation est masquée (`None`) sur les routes
 * plein écran (éditeur, #624). Pure (l'`adaptiveType` composable est résolu côté appelant) + extraite
 * pour garder la complexité cyclomatique de `RedfaceApp` sous le seuil.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
private fun resolveNavLayoutType(
    hidesNavigationSuite: Boolean,
    adaptiveType: NavigationSuiteType,
): NavigationSuiteType = when {
    hidesNavigationSuite -> NavigationSuiteType.None
    adaptiveType == NavigationSuiteType.NavigationBar -> NavigationSuiteType.ShortNavigationBarCompact
    else -> adaptiveType
}

/**
 * #529 — modifier appliqué au CONTENU du [NavigationSuiteScaffoldLayout]. Quand la suite est une barre du
 * BAS (téléphone), cette barre possède déjà `WindowInsets.navigationBars` : on consomme l'inset pour
 * le sous-arbre de contenu, de sorte que les `.navigationBarsPadding()` des écrans (toujours requis
 * pour les dispositions rail/drawer, où la suite est sur le côté et laisse l'inset bas) se résolvent
 * à 0 sous une barre du bas, au lieu de laisser une bande sombre de la couleur `Surface` au-dessus de
 * la barre (le « vide noir »). Le type custom `ShortNavigationBarCompact` ne consomme pas cet inset
 * pour le contenu côté scaffold, d'où la bande. Extrait (la branche reste hors de `RedfaceApp`).
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
private fun navSuiteContentInsetModifier(
    navLayoutType: NavigationSuiteType,
    navigationBarInsets: WindowInsets,
): Modifier = if (
    navLayoutType == NavigationSuiteType.ShortNavigationBarCompact ||
    navLayoutType == NavigationSuiteType.NavigationBar
) {
    // BOTTOM edge only : a side navigation bar (landscape / compact multi-window with 3-button
    // nav) reports a horizontal navigationBars inset too — consuming the whole thing would zero the
    // screens' horizontal `.navigationBarsPadding()` and run content under the side bar (Codex review).
    Modifier.consumeWindowInsets(navigationBarInsets.only(WindowInsetsSides.Bottom))
} else {
    Modifier
}

@Serializable
data class CategoryRoute(
    val cat: Int,
    val subcat: Int? = null,
    val page: Int = 1,
    /**
     * #206 workaround (« Exact post-création »). When the listing is reached right after a
     * successful create-topic POST, this carries the **exact posted title**. HFR redirects
     * a create to the category listing and never returns the new topic id (#214), so direct
     * navigation is impossible — instead the listing highlights the row whose title matches
     * this value (trimmed, case-insensitive). `null` on every normal navigation path (forum
     * tap, deep link, sub-category switch) → no highlight.
     */
    val highlightTitle: String? = null,
) : RedfaceNavKey

@Serializable
data class TopicRoute(
    val cat: Int,
    val post: Int,
    val page: Int = 1,
    val scrollTo: Int? = null,
    /**
     * DEAD since #895 étape 4 (PR 2) — the historical #200 post-submit rebuild signal. The
     * editor outcome now reaches the RETAINED topic ViewModel through [TopicSubmitNavState]
     * (transient, never serialized) and the route is frozen at entry. The field is kept, unread,
     * for serialization compat : a back stack persisted by an older build must keep
     * deserialising (same stance as the removed quote args on [PostEditorRoute]).
     */
    val submitSignal: Long? = null,
    /**
     * #231 — `true` when this route is pushed from a drapeau/flag tap. The topic screen
     * still shows the cached page instantly but always refreshes afterwards (bypassing the
     * 60s snappy-cache TTL), so opening a followed topic to catch up never shows it stale.
     * `false` on ordinary navigation (forum / deep link / back-nav) to keep the cache snappy.
     */
    val forceRefresh: Boolean = false,
    /**
     * DEAD since #895 étape 4 (PR 2) — the historical #226 overflow-landing marker of the
     * route-replace era. The anti-chase guarantee now lives in
     * `TopicViewModel.applySubmitResult` (single internal redirect budget). Kept, unread, for
     * serialization compat like [submitSignal].
     */
    val postSubmitOverflowLanding: Boolean = false,
    /**
     * #750 — `true` when [page] is untrusted: HFR email-notification links always say `page=1`
     * while the real target travels as `numreponse`. Forwarded to `TopicRequest.resolveScrollToPage`
     * so the ViewModel resolves the actual page (server-side redirect probe, #277 mechanism) before
     * the first load. Inbound links with an anchor on page 1 and favourite resumes that need to
     * relocate a post use it. The default keeps older serialised back stacks readable.
     */
    val resolveScrollToPage: Boolean = false,
    /** #293 — open this post's moderation alert on entry; default preserves older saved stacks. */
    val moderationAlertFor: Int? = null,
    /** #394 — the flag action permits a nearby landing if the last-read post was deleted. */
    val resumeFlagReading: Boolean = false,
) : RedfaceNavKey

internal fun flagTopicRoute(flag: Flag, page: Int, resumeReading: Boolean): TopicRoute {
    if (flag.isPositionStale) {
        val target = flag.favoriteResumePostId.takeIf { resumeReading }
        val opensLastPage = !resumeReading && page == flag.totalPages.coerceAtLeast(1)
        val resumePage = flag.lastReadPage.takeIf { target != null } ?: 1
        return TopicRoute(
            cat = flag.cat,
            post = flag.topicId,
            page = if (resumeReading) resumePage else page,
            scrollTo = target,
            forceRefresh = target != null || opensLastPage,
            resolveScrollToPage = target != null,
            resumeFlagReading = target != null,
        )
    }
    return TopicRoute(
        cat = flag.cat,
        post = flag.topicId,
        page = page,
        // A clamped resume keeps the original anchor. An explicit page keeps it only on lastReadPage.
        scrollTo = flag.lastPostReadId
            ?.takeIf { (resumeReading || page == flag.lastReadPage) && it in 1L..Int.MAX_VALUE.toLong() }
            ?.toInt(),
        forceRefresh = true,
        resumeFlagReading = resumeReading,
    )
}

@Serializable
data class PostEditorRoute(
    val mode: PostEditorMode,
    val cat: Int,
    val topicId: Int? = null,
    val numreponse: Int? = null,
    /**
     * Page index of the topic the user is replying to. Required by HFR's
     * `message.php` reply form URL (cf. `docs/specs/protocol-hfr.md` § POST `bddpost.php`)
     * — Phase 2C captures the value from the active topic state.
     */
    val page: Int? = null,
    /**
     * Sub-category id of the topic. Required by HFR's reply contract; carried
     * over from `Topic.subcat` parsed from the loaded topic page. Phase 2C-A
     * refuses to open the editor when this is null.
     */
    val subcat: Int? = null,
    /**
     * #790 (#604 lot 2) — `true` when this editor is the ESCALATION of a quick-reply sheet: the
     * shared #405 draft row was just written by the sheet, so the editor auto-applies it instead
     * of surfacing the restore banner (the escalation continues the same composition act). The
     * text itself never rides the route — only this flag does. Defaulted so older serialised
     * back stacks deserialise.
     *
     * #604 lot 3 — the quote args (`quotedNumreponse`/`quoteRef`/`extraQuoteNumreponses`) left
     * this route : citations are CARDS handed over in memory (cf. `MultiQuoteNavState.
     * pendingEditorQuotes`), transient by decision. Removing serialised fields is
     * restore-safe — the decoder reads the class descriptor's elements and simply never
     * touches extra keys an older back stack may have stored.
     */
    val resumeSharedDraft: Boolean = false,
) : RedfaceNavKey

@Serializable
data class TopicFormRoute(
    val mode: TopicFormMode,
    val cat: Int? = null,
    val subcat: Int? = null,
    val topicId: Int? = null,
    /** Phase 2D #148 — `page` of the topic the user opened the FP editor from. Always 1 for EditFirstPost. */
    val page: Int? = null,
    /** Phase 2D #148 — `numreponse` of the first post being edited. Required for [TopicFormMode.EditFirstPost]. */
    val numreponse: Int? = null,
) : RedfaceNavKey

@Serializable
data object LoginRoute : RedfaceNavKey

@Serializable
data object DiagnosticsRoute : RedfaceNavKey

@Serializable
data object NetworkStatsRoute : RedfaceNavKey

@Serializable
data object SettingsRoute : RedfaceNavKey

/**
 * #459 PR3 — « Mes images uploadées » screen (lists previously uploaded images + delete). Reached
 * from the Settings screen ; lives in `:feature:settings` (settings-adjacent), opaque route.
 */
@Serializable
data object MyImagesRoute : RedfaceNavKey

/** #294 — authenticated history of the active HFR account, loaded on demand. */
@Serializable
data object SanctionsRoute : RedfaceNavKey

/**
 * #6 — read-only MPStorage inspector (debug). Reached from the Settings screen, only when the DT
 * section is enabled. Opaque route, no params (the screen owns its own fetch).
 */
@Serializable
data object MpStorageInspectorRoute : RedfaceNavKey

/**
 * #494 — settings sub-pages reached from the redesigned catalogue. Each is a distinct nav entry (a
 * distinct `ViewModelStore`), so each binds its own `SettingsViewModel`; DataStore is the single
 * source of truth so the instances stay consistent. Opaque routes, no params.
 */
@Serializable
data object SettingsProxyRoute : RedfaceNavKey

@Serializable
data object SettingsMaintenanceRoute : RedfaceNavKey

@Serializable
data object SettingsDisplayRoute : RedfaceNavKey

@Serializable
data object SettingsColorsRoute : RedfaceNavKey

/** Drapeaux display settings, drawn by `:feature:flags` like the quick sheet of its own screen. */
@Serializable
data object SettingsFlagsViewRoute : RedfaceNavKey

@Serializable
data object SettingsAppIconRoute : RedfaceNavKey

@Serializable
data object SettingsImagesRoute : RedfaceNavKey

@Serializable
data object SettingsAccountAboutRoute : RedfaceNavKey

/** #509 — sous-page « Utilisateurs masqués » (blacklist). */
@Serializable
data object SettingsBlacklistRoute : RedfaceNavKey

/** #494 v2 — détail générique d'une catégorie de réglages (cf. SettingsCategoryDetailScreen). */
@Serializable
data class SettingsCategoryRoute(val categoryId: String) : RedfaceNavKey

/**
 * Phase 2 finish (#208) — full profile page route.
 *
 * Navigation is always [userId]-first. [pseudo] and [avatarUrl] are display hints shown
 * while the profile is loading — they can be pre-populated from the topic page tap site
 * so the user sees a meaningful placeholder immediately.
 *
 * Architecture note (MVP limitation): the ModalBottomSheet preview ([ProfilePreviewSheet])
 * is hoisted in [RedfaceApp] as an overlay composable, while this route is a back-stack
 * nav entry with its own [androidx.lifecycle.ViewModelStore]. They are **two separate
 * [ProfileViewModel] instances** — each fetches the profile independently. This means
 * navigating from the sheet to the full page triggers a second network request. This is
 * the accepted MVP trade-off; no shared ViewModel or caching across the two entry points
 * is implemented yet.
 *
 * Caching follow-up (tracked by #625). Candidate approaches: (a) shared `Singleton` Room-
 * backed cache keyed by `userId`, (b) repository-level in-memory `Cache<Int, UserProfile>`
 * with a short TTL, (c) hoisting the ViewModel to a `LocalViewModelStoreOwner` shared by
 * the sheet and the page.
 *
 * [ProfileViewModel] uses `@AssistedInject` (not SavedStateHandle) to receive [userId],
 * [pseudo], and [avatarUrl] at construction time.
 */
@Serializable
data class ProfileFullRoute(
    val userId: Int,
    val pseudo: String,
    val avatarUrl: String? = null,
) : RedfaceNavKey

internal enum class TopLevelDestination(
    val labelRes: Int,
    val iconRes: Int,
    val rootRoute: RedfaceNavKey,
) {
    Flags(R.string.nav_flags, CoreUiR.drawable.ic_ms_flag, FlagsListRoute),
    Forum(R.string.nav_forum, CoreUiR.drawable.ic_ms_forum, ForumRoute),
    Search(R.string.nav_search, CoreUiR.drawable.ic_ms_search, SearchRoute),
    Messages(R.string.nav_messages, CoreUiR.drawable.ic_ms_mail, MessagesRoute),
    Settings(R.string.nav_settings, CoreUiR.drawable.ic_ms_settings, SettingsRoute),
}

/** #458 — maps the persisted cold-start choice onto the navigation's own destination enum. */
private fun StartScreenChoice.toTopLevelDestination(): TopLevelDestination = when (this) {
    StartScreenChoice.FLAGS -> TopLevelDestination.Flags
    StartScreenChoice.FORUM -> TopLevelDestination.Forum
    StartScreenChoice.MESSAGES -> TopLevelDestination.Messages
}

// #812 — the stable identity of an auth state, used to detect real SESSION TRANSITIONS
// (login, logout, account switch) : the session-clearing effect must ignore the re-emission
// that follows an activity recreation, whose identity compares equal. Anonymous is safe as
// an identity (never a loading placeholder) : observeAuthState() filters the cookie jar's
// un-loaded null state, so its FIRST emission is already the persisted-session verdict.
// userId is the canonical key (gate Codex) ; pseudo only backs the rare cookie sets without
// `md_id`. Pure — pinned by test.
internal fun authIdentityKey(auth: AuthState?): String? = when (auth) {
    null -> null
    AuthState.Anonymous -> "anon"
    is AuthState.Authenticated -> "auth:${auth.userId ?: "pseudo:${auth.pseudo}"}"
}

// #812 — a transition needs a KNOWN previous identity that differs : the first delivery of a
// cold start (previous == null) and a post-recreation re-delivery (equal) are both no-ops.
internal fun isAuthTransition(previous: String?, identity: String): Boolean =
    previous != null && previous != identity

// #603 PR6 / #679 — what a bottom-bar tap should do, given the tapped tab, the current tab and the
// Drapeaux stack depth. Pure (no callbacks → no LongParameterList, fully testable); the host maps the
// result to an action via [runTopLevelTap].
internal enum class TopLevelTapAction { ReselectFlags, PopFlagsToRoot, Switch }

// A tap on a DIFFERENT tab switches. A re-tap of the already-selected Drapeaux tab depends on its stack:
//   - at the tab ROOT ([flagsAtRoot]) → open the quick-config sheet (ReselectFlags) ;
//   - from a SUB-SCREEN (a topic opened from the list) → pop the tab back to its root (PopFlagsToRoot),
//     NOT arm the sheet. #679: arming from a sub-screen made the sheet pop open on return to the list.
// A re-tap of any other already-selected tab is a plain Switch (no special-case).
internal fun topLevelTapAction(
    tapped: TopLevelDestination,
    current: TopLevelDestination,
    flagsAtRoot: Boolean,
): TopLevelTapAction {
    val reselectFlags = current == tapped && tapped == TopLevelDestination.Flags
    return when {
        reselectFlags && flagsAtRoot -> TopLevelTapAction.ReselectFlags
        reselectFlags -> TopLevelTapAction.PopFlagsToRoot
        else -> TopLevelTapAction.Switch
    }
}

// #679 — dispatch a [topLevelTapAction] to the host's side effects. Kept out of RedfaceApp's body so the
// `when` does not count against its cyclomatic-complexity budget (at detekt's ceiling).
private fun runTopLevelTap(
    action: TopLevelTapAction,
    onReselectFlags: () -> Unit,
    onPopFlagsToRoot: () -> Unit,
    onSwitch: () -> Unit,
) = when (action) {
    TopLevelTapAction.ReselectFlags -> onReselectFlags()
    TopLevelTapAction.PopFlagsToRoot -> onPopFlagsToRoot()
    TopLevelTapAction.Switch -> onSwitch()
}

/**
 * #666 — the bottom-nav item label, or null (icon-only) when the user turned labels off. A plain
 * helper (not in [RedfaceApp]) so the toggle adds no branch to the host's cyclomatic-complexity budget.
 */
private fun navItemLabel(
    show: Boolean,
    content: @Composable () -> Unit,
): (@Composable () -> Unit)? = content.takeIf { show }

/**
 * #666 follow-up — height of the icon-only compact bottom bar. The adaptive
 * [NavigationSuiteType.ShortNavigationBarCompact] keeps reserving the label-row height (~64 dp) even with
 * labels hidden, so the bar looked needlessly tall in icon-only mode (« ça sert à rien », XaTriX).
 *
 * 52 dp (XaTriX, 2026-06-27) — a centered 24 dp icon then has 14 dp of breathing room above and below
 * (mirrors the icon-to-top gap of the labelled bar). The bar is built from a custom item ([CompactBarItem]),
 * NOT `NavigationBarItem`: the latter carries the standard 80 dp NavigationBar's internal metrics and would
 * not compact to this height (Codex review). 52 dp keeps a ≥ 48 dp touch target (Material minimum).
 */
private val CompactIconBarHeight = 52.dp

// #666 follow-up — the M3 active-indicator pill behind the selected icon (matches the adaptive bar's
// indicator). 32 dp tall fits inside the 52 dp bar; centering it leaves the icon's 14 dp top/bottom gap.
private val CompactIndicatorWidth = 56.dp
private val CompactIndicatorHeight = 32.dp

/**
 * #666 follow-up — true only for the phone bottom-bar layout ([NavigationSuiteType.ShortNavigationBarCompact])
 * with the labels hidden; that is the single case where the suite is swapped for the shorter icon-only bar.
 * Every other layout (rail / drawer on wide windows, or labels still on) keeps the adaptive suite. Pure →
 * unit-tested (`ShouldUseCompactIconBarTest`).
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
internal fun shouldUseCompactIconBar(
    navBarLabels: Boolean,
    navLayoutType: NavigationSuiteType,
): Boolean = !navBarLabels && navLayoutType == NavigationSuiteType.ShortNavigationBarCompact

/**
 * #666 follow-up — the bottom navigation suite slot. When the phone bottom-bar layout has its labels turned
 * off (see [shouldUseCompactIconBar]) it renders the shorter icon-only [IconOnlyBottomBar]; every other case defers to
 * the adaptive [NavigationSuite] (bottom bar with labels on phones, rail / drawer on wider windows),
 * preserving the previous behaviour exactly. Extracted from [RedfaceApp] so the extra branch stays off that
 * composable's cyclomatic-complexity budget (it sits at detekt's ceiling).
 *
 * NB — the icon-only bar is built from a CUSTOM item ([CompactBarItem] in [IconOnlyBottomBar]), not
 * `NavigationBarItem` (which keeps the 80 dp bar's internal metrics and would not compact) nor the expressive
 * `ShortNavigationBar` (the whole `ExperimentalMaterial3ExpressiveApi` surface is `internal` in compose-bom
 * 2026.05.01 — same gotcha as `PullToRefreshDefaults.LoadingIndicator`). The labels-on branch keeps the
 * adaptive suite's short bar.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun RedfaceBottomNavigationSuite(
    navLayoutType: NavigationSuiteType,
    navBarLabels: Boolean,
    currentDestination: TopLevelDestination,
    mpUnreadCount: Int?,
    onItemClick: (TopLevelDestination) -> Unit,
) {
    val compactIconOnly = shouldUseCompactIconBar(navBarLabels, navLayoutType)
    if (compactIconOnly) {
        IconOnlyBottomBar(
            currentDestination = currentDestination,
            mpUnreadCount = mpUnreadCount,
            onItemClick = onItemClick,
        )
    } else {
        NavigationSuite(layoutType = navLayoutType) {
            TopLevelDestination.entries.forEach { destination ->
                item(
                    selected = currentDestination == destination,
                    onClick = { onItemClick(destination) },
                    icon = {
                        TopLevelDestinationIcon(
                            destination = destination,
                            mpUnreadCount = mpUnreadCount,
                        )
                    },
                    // #666 — null label = icon-only items when labels are off (helper keeps this off
                    // RedfaceApp's cyclomatic-complexity budget via takeIf).
                    label = navItemLabel(navBarLabels) {
                        Text(text = stringResource(destination.labelRes))
                    },
                )
            }
        }
    }
}

/**
 * #666 follow-up — the label-less compact bottom bar, [CompactIconBarHeight] (52 dp) tall. Phone + labels-off
 * only. Built from a CUSTOM item ([CompactBarItem]), not `NavigationBarItem`: the latter carries the standard
 * 80 dp NavigationBar's internal metrics and stays visually tall even inside a fixed-height [Row] (Codex
 * review), and the expressive short bar is `internal` in this bom (see [RedfaceBottomNavigationSuite]).
 * Window-inset handling mirrors the standard suite so #529 (no dark band) still holds: the [Surface] paints the
 * container colour across the whole region — including behind the system navigation bar — while the [Row] is
 * pushed above the system insets via [windowInsetsPadding] (bottom + horizontal: a landscape / multi-window
 * side bar also reports a horizontal inset). [selectableGroup] keeps the items a single a11y tab group.
 */
@Composable
private fun IconOnlyBottomBar(
    currentDestination: TopLevelDestination,
    mpUnreadCount: Int?,
    onItemClick: (TopLevelDestination) -> Unit,
) {
    Surface(
        color = NavigationBarDefaults.containerColor,
        tonalElevation = NavigationBarDefaults.Elevation,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.navigationBars.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                )
                .height(CompactIconBarHeight)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopLevelDestination.entries.forEach { destination ->
                CompactBarItem(
                    destination = destination,
                    selected = currentDestination == destination,
                    mpUnreadCount = mpUnreadCount,
                    onClick = { onItemClick(destination) },
                )
            }
        }
    }
}

/**
 * #666 follow-up — one item of [IconOnlyBottomBar]. Custom (not `NavigationBarItem`, which keeps the 80 dp
 * bar's internal metrics — Codex review) so the bar can be a true [CompactIconBarHeight]: the 24 dp icon is
 * centered in the 52 dp item (→ 14 dp top/bottom gap, the value XaTriX asked for), with the M3 active-indicator
 * pill behind it when selected. A11y: [TopLevelDestinationIcon] carries no contentDescription, so the item
 * itself supplies the accessible name + the tab role/selected state ([selectableGroup] groups them).
 */
@Composable
private fun RowScope.CompactBarItem(
    destination: TopLevelDestination,
    selected: Boolean,
    mpUnreadCount: Int?,
    onClick: () -> Unit,
) {
    val label = stringResource(destination.labelRes)
    val iconColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(width = CompactIndicatorWidth, height = CompactIndicatorHeight)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            )
        }
        CompositionLocalProvider(LocalContentColor provides iconColor) {
            TopLevelDestinationIcon(destination = destination, mpUnreadCount = mpUnreadCount)
        }
    }
}

/** #667 — target tab + remaining history when back is pressed at a secondary tab's root. */
internal data class TabBackResult(
    val target: TopLevelDestination,
    val history: List<TopLevelDestination>,
)

/**
 * #667 — visited-tab history (MRU stack of top-level tabs, most-recently-left LAST, excluding the
 * current tab). New history after switching the active tab from [current] to [target]: a reselect
 * (target == current) is a no-op; otherwise the left tab becomes the most-recent previous and any
 * stale occurrence of either tab is dropped so the history stays a deduplicated MRU. Pure → tested.
 */
internal fun tabHistoryOnSwitch(
    history: List<TopLevelDestination>,
    current: TopLevelDestination,
    target: TopLevelDestination,
): List<TopLevelDestination> =
    if (target == current) {
        history
    } else {
        history.filterNot { it == current || it == target } + current
    }

/**
 * #667 — target + remaining history when back is pressed at a secondary tab's root: pop the
 * most-recent visited tab (the popped tab is NOT re-pushed — back is a pop, not a forward nav, which
 * is what avoids the ping-pong Codex flagged), or [fallback] (Flags) when the history is empty.
 */
internal fun tabBackTarget(
    history: List<TopLevelDestination>,
    fallback: TopLevelDestination,
): TabBackResult =
    if (history.isEmpty()) {
        TabBackResult(fallback, emptyList())
    } else {
        TabBackResult(history.last(), history.dropLast(1))
    }

/**
 * #1251 — HFR links tapped from rendered app content reuse the target tab's existing stack. Re-opening
 * the exact top [NavKey] is a no-op. Targeting an older key returns to it by dropping the entries above
 * it, matching Back semantics and keeping a single nav3 owner for that key. A same-topic link with a
 * different page, anchor or moderationAlertFor is a distinct [TopicRoute] key, so it is pushed
 * instead of collapsed. Since #1287, a modo.php tap opens root information first; only Form/JoinPrompt
 * navigate with moderationAlertFor. The explicit ViewPost action navigates without that trigger.
 */
internal fun inAppRouteBackStackAfterOpen(
    backStack: List<NavKey>,
    route: NavKey,
): List<NavKey> {
    if (backStack.lastOrNull() == route) return backStack
    val existingIndex = backStack.lastIndexOf(route)
    return when {
        existingIndex >= 0 -> backStack.take(existingIndex + 1)
        else -> backStack + route
    }
}

internal data class InAppRouteBackStackResult(
    val destination: TopLevelDestination,
    val backStack: List<NavKey>,
)

/**
 * Resolves the destination tab for an in-app HFR link without resetting any tab stack. Topic links keep
 * the reader's current tab continuity; flags and category links honor their canonical destination.
 */
internal fun inAppRouteBackStackAfterOpen(
    currentDestination: TopLevelDestination,
    parsed: ParsedDeepLink,
    backStackFor: (TopLevelDestination) -> List<NavKey>,
): InAppRouteBackStackResult {
    val destination = when (parsed.route) {
        is TopicRoute -> currentDestination
        is CategoryRoute -> TopLevelDestination.Forum
        FlagsListRoute -> TopLevelDestination.Flags
        else -> parsed.destination
    }
    val targetBackStack = backStackFor(destination)
    val updatedBackStack = if (parsed.route == FlagsListRoute) {
        targetBackStack.take(1).ifEmpty { listOf(destination.rootRoute) }
    } else {
        inAppRouteBackStackAfterOpen(targetBackStack, parsed.route)
    }
    return InAppRouteBackStackResult(destination, updatedBackStack)
}

/**
 * #667 — back at a secondary tab's root returns to the previous tab instead of letting the system
 * finish the Activity. Extracted from [RedfaceApp] to keep it under detekt's complexity threshold.
 * Enabled only at the ROOT (size == 1) of a tab other than the home Flags tab.
 */
@Composable
private fun TabRootBackHandler(
    currentDestination: TopLevelDestination,
    activeBackStackSize: Int,
    onRootBack: () -> Unit,
) {
    BackHandler(
        enabled = currentDestination != TopLevelDestination.Flags && activeBackStackSize == 1,
    ) { onRootBack() }
}

/** #313 — badge cap : beyond this the badge shows « 9+ » (page-1 proxy, cf. MpUnreadBadgeViewModel). */
private const val MAX_BADGE_COUNT = 9

/**
 * #313 — navigation item icon : the text glyph, plus the unread-MP count badge on the
 * « Messages » destination only, and only when the ViewModel resolved a positive count
 * ([mpUnreadCount] is null for 0/disabled/anonymous/failure). Capped at « 9+ » : page 1
 * of the inbox is the source, an exact two-digit count carries no extra signal at badge size.
 */
@Composable
private fun TopLevelDestinationIcon(destination: TopLevelDestination, mpUnreadCount: Int?) {
    val icon: @Composable () -> Unit = {
        Icon(painter = painterResource(destination.iconRes), contentDescription = null)
    }
    if (destination != TopLevelDestination.Messages || mpUnreadCount == null) {
        icon()
        return
    }
    BadgedBox(
        badge = {
            Badge {
                Text(
                    text = if (mpUnreadCount > MAX_BADGE_COUNT) {
                        stringResource(R.string.nav_messages_badge_overflow)
                    } else {
                        mpUnreadCount.toString()
                    },
                )
            }
        },
    ) {
        icon()
    }
}

internal data class ParsedDeepLink(
    val destination: TopLevelDestination,
    val route: RedfaceNavKey,
)

/**
 * Holds the pending profile bottom sheet request, if any.
 *
 * Null = no sheet visible. Non-null = a profile sheet is open for the given user.
 * [avatarUrl] is a display hint populated from the topic page tap.
 *
 * Review feedback I3: [origin] captures the [TopLevelDestination] the user was on
 * **when the sheet was opened**, not « the tab currently focused ». Without this,
 * switching tabs while the sheet is open and then tapping « Voir le profil complet »
 * would push [ProfileFullRoute] onto the wrong tab's back stack, hijacking the
 * other tab's navigation history. The fix is to preserve the origin and route the
 * full-page entry there instead of the active tab.
 *
 * The [Saver] allows [rememberSaveable] to survive configuration changes (rotation).
 * Fields: [Int] userId, [String] pseudo, [String?] avatarUrl, [String] origin tag —
 * all primitive-compatible. The save lambda is typed `(ProfileSheetRequest?) -> List<Any?>`
 * because `listSaver` is parameterised on the original (nullable) type, so the legacy
 * null check is necessary even though in practice `rememberSaveable` only invokes save
 * on a non-null value. Review feedback M2: the inner expression is simplified to a single
 * `?:` instead of an if/else.
 */
private data class ProfileSheetRequest(
    val userId: Int,
    val pseudo: String,
    val avatarUrl: String?,
    val origin: TopLevelDestination,
) {
    companion object {
        val Saver = listSaver<ProfileSheetRequest?, Any?>(
            save = { req ->
                req?.let { listOf(it.userId, it.pseudo, it.avatarUrl, it.origin.name) }
                    ?: listOf(null, null, null, null)
            },
            restore = { list ->
                val userId = list[0] as? Int ?: return@listSaver null
                val pseudo = list[1] as? String ?: return@listSaver null
                val avatarUrl = list[2] as? String
                val originName = list[3] as? String ?: return@listSaver null
                val origin = runCatching { TopLevelDestination.valueOf(originName) }
                    .getOrNull()
                    ?: return@listSaver null
                ProfileSheetRequest(userId, pseudo, avatarUrl, origin)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3AdaptiveApi::class)
// Root shell composable — aggregates theme resolution, immersive-bar wiring and deep-link dispatch.
// Stays at detekt's method threshold even after extracting the deep-link `when` (applyDeepLinkResolution).
@Suppress("CyclomaticComplexMethod")
@Composable
internal fun RedfaceApp(intentDelivery: IntentDelivery?, flagTopicReturn: FlagTopicReturn) {
    // #286 — resolve the persisted theme selection before applying RedfaceTheme. SYSTEM (default)
    // keeps the historical isSystemInDarkTheme() behaviour; LIGHT/DARK force the app theme.
    val themeViewModel: AppThemeViewModel = hiltViewModel()
    val themeMode by themeViewModel.themeMode.collectAsStateWithLifecycle()
    // #883/#978 — accent, Material You and surface tones are resolved as one atomic preference set.
    val themeColorPreferences by themeViewModel.themeColorPreferences.collectAsStateWithLifecycle()
    // #1207 — force Android's « Ouvrir avec… » chooser for explicit external-link actions.
    val alwaysAskLinkApp by themeViewModel.alwaysAskLinkApp.collectAsStateWithLifecycle()
    // #287 — reading presets (density + font scale) resolved at the root and bundled for RedfaceTheme.
    val displayDensity by themeViewModel.displayDensity.collectAsStateWithLifecycle()
    val fontScale by themeViewModel.fontScale.collectAsStateWithLifecycle()
    val postLineSpacing by themeViewModel.postLineSpacing.collectAsStateWithLifecycle()
    // #332 — « fold long quotes » reading preference, provided to the post renderer via RedfaceTheme.
    val foldLongQuotes by themeViewModel.foldLongQuotes.collectAsStateWithLifecycle()
    // #105 — « afficher l'ascenseur » reading preference, provided to the reading scrollbar via RedfaceTheme.
    val showScrollbar by themeViewModel.showScrollbar.collectAsStateWithLifecycle()
    // #991 — maximum fImage width, provided to all post image paths via RedfaceTheme.
    val postImageMaxWidth by themeViewModel.postImageMaxWidth.collectAsStateWithLifecycle()
    // #985 — content-image corner preset, provided to the same paths via RedfaceTheme.
    val postImageCorners by themeViewModel.postImageCorners.collectAsStateWithLifecycle()
    // #989 — cell delimiter of the smiley picker, seeded into the theme below.
    val smileyPickerDecoration by themeViewModel.smileyPickerDecoration.collectAsStateWithLifecycle()
    // #666 — show/hide the labels under the bottom-nav icons (resolved at the shell for the suite below).
    val navBarLabels by themeViewModel.navBarLabels.collectAsStateWithLifecycle()
    // #445 — debug bounds overlay preference (the dev-channel gate + render live in
    // [DevDebugBoundsOverlay], emitted last so it paints over everything; off by default).
    val debugBoundsOverlay by themeViewModel.debugBoundsOverlay.collectAsStateWithLifecycle()
    // #518 — immersive mode: hide the bottom Android system navigation bar (3 buttons or gesture pill,
    // device-dependent). Off by default; applied on the host window below.
    val hideSystemNavBar by themeViewModel.hideSystemNavBar.collectAsStateWithLifecycle()
    // #518 follow-up — in-app back button shown while immersive mode is active (companion to the above).
    val immersiveBackButton by themeViewModel.immersiveBackButton.collectAsStateWithLifecycle()
    // #518 follow-up — the in-app back FAB fires the SAME dispatcher the system back button drives, so a
    // press follows nav3's onBack (pop the active tab's back stack). Resolved here in composable scope;
    // null only on the @Preview path (no host Activity), where the FAB also never renders.
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    // #518 follow-up — scroll-driven reveal of the hidden system nav bar. The MODE is the user preference;
    // the raw scroll FACTS are reported up by the active topic screen. RedfaceApp is the SINGLE writer of
    // the window system bars (#1388): every other surface — the fullscreen image viewer included — only
    // publishes an intent, and [SystemBarsOwnerEffect] below folds mode + facts + intent through the pure
    // appSystemBars. topicNavBarScroll resets when the active route is no longer a topic.
    val immersiveNavBarReveal by themeViewModel.immersiveNavBarReveal.collectAsStateWithLifecycle()
    var topicNavBarScroll by remember { mutableStateOf(NavBarScrollFacts()) }
    // Reveal decision + scroll-report gate are pure helpers so RedfaceApp stays under detekt's complexity.
    val navBarRevealed = navBarRevealedByScroll(immersiveNavBarReveal, topicNavBarScroll)
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    // #286 — the system bar ICON contrast follows the EFFECTIVE app theme, not the OS night mode
    // (MainActivity's enableEdgeToEdge() derives it from the OS uiMode, so a forced LIGHT/DARK would
    // otherwise keep the OS contrast: light icons on a forced-light background = invisible). It used
    // to be asserted here from a SideEffect; #1388 folded it into `appSystemBars`, because the image
    // viewer needs light icons over its black backdrop whatever the theme — and because two writers
    // of the same window is exactly the bug class this lot removed. `darkTheme` is now an INPUT of
    // [SystemBarsOwnerEffect] below, the single writer.
    val today = rememberForumToday()
    RedfaceTheme(
        darkTheme = darkTheme,
        themeColorPreferences = themeColorPreferences,
        today = today,
        alwaysAskLinkApp = alwaysAskLinkApp,
        reading = ReadingDisplaySettings(
            density = displayDensity,
            fontScale = fontScale,
            postLineSpacing = postLineSpacing,
            foldLongQuotes = foldLongQuotes,
            showScrollbar = showScrollbar,
            postImageMaxWidth = postImageMaxWidth,
            postImageCorners = postImageCorners,
            smileyPickerDecoration = smileyPickerDecoration,
            navigationBarHidden = hideSystemNavBar,
        ),
    ) {
        // #458 — cold-start screen, read synchronously from the bootstrap mirror and frozen for
        // the session. Only the INITIAL values below consume it: rememberSaveable and
        // rememberNavBackStack restore saved state first, so rotations / process restores keep
        // the user where they were, and a Settings change only applies on the next launch.
        val startScreenViewModel: StartScreenViewModel = hiltViewModel()
        val startScreen = startScreenViewModel.startScreen
        // #1287 — Activity owner, outside NavDisplay: retain the info sheet across rotation on every tab.
        val moderationAlertLinkViewModel: ModerationAlertLinkViewModel = hiltViewModel()

        val flagsBackStack = rememberNavBackStack(FlagsListRoute)
        val forumStartCat = startScreen.forumCatId
            ?.takeIf { startScreen.screen == StartScreenChoice.FORUM }
        // SINGLE rememberNavBackStack call site on purpose (review Codex PR #464): two
        // conditional calls would occupy different saveable slots, so flipping the preference
        // between launches could orphan the saved Forum stack and reset it to the seed instead
        // of restoring. The pre-stacked category listing means back from it lands on the forum
        // root, like a manual navigation would.
        val forumInitialStack = if (forumStartCat != null) {
            arrayOf<NavKey>(ForumRoute, CategoryRoute(cat = forumStartCat))
        } else {
            arrayOf<NavKey>(ForumRoute)
        }
        // The spread copies a 1-2 element array once per cold start — the price of keeping the
        // single call site (rememberNavBackStack only has a vararg overload).
        @Suppress("SpreadOperator")
        val forumBackStack = rememberNavBackStack(*forumInitialStack)
        val searchBackStack = rememberNavBackStack(SearchRoute)
        val messagesBackStack = rememberNavBackStack(MessagesRoute)
        // #494 v2 — Réglages est désormais une destination top-level à part entière (5e onglet),
        // avec sa propre pile (sa racine = SettingsRoute), au lieu d'être poussé sur l'onglet actif.
        val settingsBackStack = rememberNavBackStack(SettingsRoute)

        var currentDestination by rememberSaveable {
            mutableStateOf(startScreen.screen.toTopLevelDestination())
        }

        // #667 — visited-tab history (MRU) so back at a secondary tab's root returns to the previously
        // visited tab instead of falling through to the system (which closed the app). Saveable across
        // rotation/process death; stored as enum names.
        var tabHistory by rememberSaveable(
            stateSaver = listSaver(
                save = { it.map(TopLevelDestination::name) },
                // Defensive restore (Codex review): drop names that no longer resolve so a renamed/removed
                // tab in a future version cannot crash the process-death restore.
                restore = { names -> names.mapNotNull { runCatching { TopLevelDestination.valueOf(it) }.getOrNull() } },
            ),
        ) { mutableStateOf(emptyList<TopLevelDestination>()) }

        // #603 PR6 — re-tap of the already-selected Drapeaux tab raises this counter; threaded to
        // FlagsRoute, which opens its quick-config sheet on each increment. Deliberately a plain
        // `remember` (NOT rememberSaveable): a saved non-zero counter would re-open the sheet after a
        // config change without a new tap (Codex review). Resetting to 0 on recreation is the safe
        // event semantics — a tap mid-rotation is a negligible loss.
        var flagsQuickConfigRequest by remember { mutableStateOf(0) }

        // #1301 — a successful POST from the flags list is owed one bounded acknowledgement. The
        // pending id is saveable so a recreation between the editor handoff and the snackbar cannot
        // erase that acknowledgement; the effect clears only the exact id it actually handled.
        var flagsSubmitAckRequest by rememberSaveable { mutableStateOf(0L) }
        var flagsSubmitAckSequence by rememberSaveable { mutableStateOf(0L) }
        var flagsSubmitAckOperation by rememberSaveable { mutableStateOf(PostSubmitOperation.Publish) }
        var flagsSubmitAckAccount by rememberSaveable { mutableStateOf<String?>(null) }

        // Phase 2 finish (#208) — profile bottom sheet state, hoisted to `:app` so that
        // `:feature:topic` never depends on `:feature:profile`. The sheet is opened from
        // any TopicScreen tap on an avatar/author with a non-null profileId.
        // rememberSaveable + custom Saver keeps the sheet open across configuration changes
        // (e.g. rotation) — without it the sheet would silently close on every rotation.
        var profileSheetRequest by rememberSaveable(stateSaver = ProfileSheetRequest.Saver) {
            mutableStateOf<ProfileSheetRequest?>(null)
        }

        val backStacks = remember(
            flagsBackStack,
            forumBackStack,
            searchBackStack,
            messagesBackStack,
            settingsBackStack,
        ) {
            mapOf(
                TopLevelDestination.Flags to flagsBackStack,
                TopLevelDestination.Forum to forumBackStack,
                TopLevelDestination.Search to searchBackStack,
                TopLevelDestination.Messages to messagesBackStack,
                TopLevelDestination.Settings to settingsBackStack,
            )
        }

        var flagsTabArrivalPending by rememberSaveable { mutableStateOf(false) }
        var tabArrival by rememberSaveable { mutableStateOf(0L) }
        fun activateTab(target: TopLevelDestination) {
            if (target != currentDestination) {
                flagsTabArrivalPending = target == TopLevelDestination.Flags
                tabArrival++
            }
            currentDestination = target
        }

        // #667 — a reselect of the current tab leaves the visited-tab history untouched.
        val switchTab: (TopLevelDestination) -> Unit = { target ->
            tabHistory = tabHistoryOnSwitch(tabHistory, currentDestination, target)
            activateTab(target)
        }
        // #667 — back at a secondary tab's root: pop the most-recent visited tab (fallback Flags). A pop,
        // NOT a forward switch (no re-push), so successive backs walk the history out without oscillating.
        val onRootTabBack: () -> Unit = {
            val result = tabBackTarget(tabHistory, TopLevelDestination.Flags)
            tabHistory = result.history
            activateTab(result.target)
        }

        val context = LocalContext.current
        // #1203 — consume deliveries, not action+URI identities: a deliberate re-tap of the same
        // link gets a new ID, while recreation restores both the current and last-resolved IDs.
        // A reset can replace a stack with equal routes in a single frame. Give the replacement
        // new entry identities, even when Nav3 never observes the intermediate empty stack.
        var stackVersions by rememberSaveable { mutableStateOf(IntArray(TopLevelDestination.entries.size)) }
        var lastResolvedDeepLinkDeliveryId by rememberSaveable { mutableStateOf<Long?>(null) }
        LaunchedEffect(intentDelivery?.id) {
            val delivery = intentDelivery ?: return@LaunchedEffect
            if (!shouldApplyDeepLinkDelivery(delivery.id, lastResolvedDeepLinkDeliveryId)) {
                return@LaunchedEffect
            }
            lastResolvedDeepLinkDeliveryId = delivery.id

            val replaced = applyDeepLinkResolution(delivery.intent, context, switchTab, backStacks, flagTopicReturn)
            if (replaced != null) stackVersions = stackVersions.afterReset(replaced)
        }

        // Issue #198 — global account menu hoisted out of `Messages` and re-injected into
        // every main screen as a trailing top-bar slot. Single ViewModel instance shared by
        // every tab (Hilt hands back the same scoped instance for an identical owner).
        val accountViewModel: AppAccountViewModel = hiltViewModel()
        val accountSession by accountViewModel.accountSession.collectAsStateWithLifecycle()
        val (authState, accountAvatarUrl) = accountSession
        val authenticatedCanonicalPseudo = (authState as? AuthState.Authenticated)
            ?.pseudo
            ?.let(::canonicalizePseudo)
        // #718 — GLOBAL avatar appearance (border + background) for the top-bar account badge.
        val accountAvatarAppearance by accountViewModel.avatarAppearance.collectAsStateWithLifecycle()
        // #313 — unread-MP badge on the « Messages » nav item. Same shared-instance logic as the
        // account ViewModel above. The ON_START hook refreshes the count when the app comes back
        // to the foreground (MPs received while backgrounded) ; the first start is skipped by the
        // ViewModel (the auth-flip fetch covers the cold start).
        val mpBadgeViewModel: MpUnreadBadgeViewModel = hiltViewModel()
        val mpUnreadCount by mpBadgeViewModel.unreadCount.collectAsStateWithLifecycle()
        LifecycleEventEffect(Lifecycle.Event.ON_START) {
            mpBadgeViewModel.onAppForegrounded()
        }
        // #531 — optimistic « read » marks of the inbox, now keyed by the conversation DATE seen at
        // open-time (was a bare Set<Int>). Storing the date lets a fresh page-1 network result RECONCILE
        // the mark: HFR re-flagging a thread unread is only honoured when its server date is STRICTLY
        // newer than the date recorded here (a true new MP), never on an identical date (an echo of the
        // pre-read dot — see reconcileReadMarks). Same lifecycle as before: in-memory only, purged on
        // every auth transition; membership (`threadId in map`) drives the list read-override.
        // Held by a ViewModel, in step with the retained readers: they report a read only once, so a
        // rotation must not lose it.
        val privateMessageReadState = viewModel<PrivateMessageReadState>()
        var readPrivateMessageThreadIds by privateMessageReadState::readDates
        // Ephemeral, in-memory only (NOT persisted in any Navigation route): threads the user
        // opened from the inbox as multi-recipient (MultiMP / "DT"). Lets the thread screen show
        // "Interlocuteurs multiples" even when the current page reveals a single other author.
        // Purged on every auth transition, exactly like readPrivateMessageThreadIds, so private
        // metadata never outlives the session / account.
        var multiRecipientThreadIds by privateMessageReadState::multiRecipient
        // #453 (Codex review) — threads that were UNREAD when opened from the inbox. The badge
        // decrement on first read must fire ONLY for these: opening an already-read conversation has
        // nothing to subtract. In-memory only and purged on auth transition, like the sets above —
        // it is private metadata (it reveals a conversation carried an unread message) and must never
        // outlive the session, hence it stays OUT of the opaque PrivateMessageThreadRoute.
        var unreadOnOpenThreadIds by privateMessageReadState::unreadOnOpen
        // #531 — conversation DATE captured at the moment a thread is opened from the inbox, used as
        // the read-mark value once the thread loads (onThreadLoaded). The route is opaque (threadId +
        // page only) and the date is private metadata, so it is held here in memory — purged on every
        // auth transition like the hints above — rather than carried in PrivateMessageThreadRoute.
        var openThreadDates by privateMessageReadState::openDates
        // #531 (Codex BLOCKER 1) — highest inbox load generation already reconciled, held OUTSIDE the
        // MessagesScreen composition so the once-per-fetch guarantee survives the screen re-entering
        // composition (thread → back re-runs the reconcile effect on a stale page-1 Content for the
        // SAME generation). The handler ignores `generation <= lastReconciledGeneration`. Reset to 0
        // on every auth transition, in lockstep with the read-mark purge and with the ViewModel's own
        // generation reset (clearPrivateState rebuilds the state, so the generation restarts at 0 on
        // Anonymous) — keeping a positive value here would then silently swallow the next session's
        // first reconcile.
        var lastReconciledGeneration by privateMessageReadState::lastReconciledGeneration
        // Requests page 1 after a successful new conversation or an explicit report message check.
        // Keep this opaque counter across rotation, in step with the retained inbox ViewModel.
        var privateMessageSentSignal by rememberSaveable { mutableStateOf<Long?>(null) }
        // #1040 lot 6 — successful reply outcome owed to the RETAINED conversation ViewModel.
        // Keyed by canonical account + thread, never serialized; the event counter prevents replay.
        var privateMessagePendingSubmit by remember {
            mutableStateOf<PrivateMessagePendingSubmit?>(null)
        }
        var privateMessageSubmitEventId by remember { mutableStateOf(0L) }

        // Bug fix (build 89) — per-topic title cache keyed by (cat, post). Historical trigger: a page
        // change used to replace the TopicRoute (new nav entry → new ViewModel → Loading with no
        // topic), flashing the generic « Sujet » title in the top bar. Since #895 étape 4 in-topic
        // page changes keep the entry; the cache still serves FRESH entries on an already-visited
        // topic (TopicRequest.titleHint — reopening from a list, a deep link, back navigation).
        // Hoisted above NavDisplay so it survives the entry recreation; keyed by (cat, post) so
        // titles never bleed across categories.
        var topicTitleCache by remember { mutableStateOf(emptyMap<TopicTitleKey, String>()) }

        // #307 — per-page scroll anchors keyed by (cat, post, page), twin of topicTitleCache. The
        // topic screen saves its read position here on departure (under its CANONICAL page, #895) ;
        // the next ENTRY on the same page restores it (unless the route carries a scrollTo, cf.
        // resolveTopicScrollRestoration). Serves cross-entry restores only since #895 étape 4 —
        // in-topic page changes stay inside the retained ViewModel. RAM/session only, like titles.
        var topicScrollAnchorCache by remember { mutableStateOf(emptyMap<TopicScrollKey, TopicScrollAnchor>()) }
        // The relay survives recreation between publication and consumption by the retained topic.
        val topicSubmitRelay = rememberSaveable(saver = TopicSubmitRelay.Saver) { TopicSubmitRelay() }
        // #291/#1074 — multi-quote basket: selections retained in tap order, keyed by a typed
        // scope so the selection survives the editor round-trip and re-entering the topic
        // (and, pre-#895 étape 4, the per-page entry swap — the original trigger for hoisting it
        // here) while another topic or private conversation never sees it. One basket at a time
        // (selecting in another scope resets it — quoting is a single-target act). Plain remember:
        // losing it on process death just means re-selecting, like the markers above.
        var multiQuoteBasket by remember { mutableStateOf<MultiQuoteBasket?>(null) }
        // #604/#1074 — scoped quote selections handed to the NEXT full-screen editor (mockup P3):
        // set immediately before pushing a topic or MP editor (« Citer N » or a sheet escalation),
        // consumed ONCE by
        // the editor entry (read into the request, then cleared) so a later editor can never
        // resurrect a stale citation set. In-memory on purpose — the cards are transient by
        // decision (lot 2) : a process death keeps the #405 draft text but drops the cards.
        // #868-#870 — carries `consumesBasket` too (cf. EditorQuotesHandoff).
        var pendingEditorQuotes by remember { mutableStateOf<EditorQuotesHandoff?>(null) }
        // #465 — per-topic MANUAL poll-expansion choice, keyed by (cat, post) (one poll per topic),
        // twin of topicTitleCache / topicScrollAnchorCache. Historical trigger: a page change
        // replaced the TopicRoute (new nav entry → new ViewModel), re-seeding a `rememberSaveable`
        // toggle inside the poll card to the global default on every page. Since #895 étape 4 the
        // entry survives page changes; hoisting still makes the choice survive leaving and
        // reopening the topic within the session. Absence of a key = follow the automatic policy
        // (`topicPollsExpanded` plus the unanswered-poll opt-in); the toggle records the manual
        // choice here. RAM/session only, never serialized into a route.
        var topicPollExpansionCache by remember { mutableStateOf(emptyMap<TopicPollKey, Boolean>()) }

        // #812 — the session-clearing block below must run on real SESSION TRANSITIONS only
        // (login, logout, account switch), never on the re-emission that follows an activity
        // recreation : LaunchedEffect restarts on every rotation, and the un-guarded reset was
        // wiping the Messages back stack (an open conversation silently fell back to the list)
        // plus every read-state cache. rememberSaveable makes the guard itself survive the
        // recreation, so the first post-restore delivery compares equal and is a no-op.
        var lastAuthIdentity by rememberSaveable { mutableStateOf<String?>(null) }
        LaunchedEffect(authState) {
            val identity = authIdentityKey(authState) ?: return@LaunchedEffect
            val previous = lastAuthIdentity
            lastAuthIdentity = identity
            // First delivery of a cold start (fresh stacks, nothing to clear) or the same
            // session re-delivered after a recreation (restored stacks must survive) — not a
            // transition, nothing to reset.
            if (!isAuthTransition(previous, identity)) return@LaunchedEffect
            readPrivateMessageThreadIds = emptyMap()
            multiRecipientThreadIds = emptySet()
            unreadOnOpenThreadIds = emptySet()
            openThreadDates = emptyMap()
            // #531 — stay in lockstep with the VM's generation reset (clearPrivateState on
            // logout ; reload from generation 1 on a fresh authentication).
            lastReconciledGeneration = 0
            privateMessageSentSignal = null
            privateMessagePendingSubmit = null
            // #291 — a write intention armed under another session must not survive the
            // transition (Codex review: stale « Citer N » after logout/login).
            multiQuoteBasket = null
            pendingEditorQuotes = null
            // #895 étape 4 — same rule for a submit outcome armed under another session.
            topicSubmitRelay.clear()
            flagsSubmitAckRequest = 0L
            flagsSubmitAckAccount = null
            profileSheetRequest = null
            clearSessionRoutes(backStacks)
            if (previous != authIdentityKey(AuthState.Anonymous)) {
                // A hidden entry can also own private UI state (quick reply, search, login).
                // Changing the keys lets the existing decorators dispose both stores on logout.
                stackVersions = stackVersions.afterReset()
            }
        }

        // #624 — the post/topic editor pins an « Envoyer » bar above the keyboard. Inside the bottom-nav
        // scaffold that bar sat ABOVE the navigation component, so the window-relative IME inset overshot
        // it by the nav bar height (the bar floated mid-screen with a gap). Hiding the navigation for editor
        // routes makes the editor full-screen: its submit bar then sits at the window bottom and the IME
        // inset lands exactly on the keyboard. Bonus UX: no tab switching mid-compose (would drop the draft).
        val activeBackStack = backStacks.getValue(currentDestination)
        val topRoute = activeBackStack.lastOrNull()
        // #518 follow-up — only a topic screen reports scroll facts; clear them whenever the active top
        // route is something else (other tab, editor, profile…) so a stale « at bottom » never keeps the
        // nav bar revealed off-topic. Returning to a topic re-emits its current facts on first frame. The
        // branch lives in the helper composable to keep RedfaceApp under detekt's complexity threshold.
        ResetNavBarScrollOffTopic(topRoute) { topicNavBarScroll = NavBarScrollFacts() }
        // #518 / #1388 — THE single writer of the window system bars. It reads the viewer's published
        // intent from the composition, so an overlay above the viewer, a predictive back or an activity
        // re-creation never hands the window to a second writer. `viewerRouteActive` only seeds the very
        // first frame (before the viewer has published), hence the top route here.
        SystemBarsOwnerEffect(
            immersive = hideSystemNavBar,
            navBarRevealed = navBarRevealed,
            viewerRouteActive = topRoute is ImageViewerRoute,
            darkTheme = darkTheme,
        )
        val adaptiveType = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfo())
        val navLayoutType = resolveNavLayoutType(activeBackStack.hidesNavigationSuite(), adaptiveType)
        // #529 — consume the bottom nav-bar inset for the content only under a bottom-bar layout
        // (see navSuiteContentInsetModifier). Read in composable scope, branch lives in the helper.
        val contentInsetModifier = navSuiteContentInsetModifier(navLayoutType, WindowInsets.navigationBars)

        // #603 PR6 / #679 — bottom-bar tap routing (see [topLevelTapAction]). Hoisted to a val so the per-item
        // onClick in RedfaceBottomNavigationSuite carries no extra branch and RedfaceApp stays under detekt's
        // ceiling. `flagsAtRoot` is read at tap time (current stack depth), so a re-tap from a sub-screen
        // pops the tab to its root instead of arming the quick-config sheet (#679).
        val onNavItemClick: (TopLevelDestination) -> Unit = { destination ->
            runTopLevelTap(
                action = topLevelTapAction(
                    tapped = destination,
                    current = currentDestination,
                    flagsAtRoot = flagsBackStack.size <= 1,
                ),
                onReselectFlags = { flagsQuickConfigRequest++ },
                onPopFlagsToRoot = { popFlagsToRoot(flagsBackStack) },
                onSwitch = { switchTab(destination) },
            )
        }
        val openInAppRoute: (ParsedDeepLink) -> Unit = remember(currentDestination, backStacks, switchTab) {
            { parsed -> openRouteInApp(currentDestination, parsed, backStacks, switchTab) }
        }
        // #666 follow-up — NavigationSuiteScaffoldLayout (not the higher-level NavigationSuiteScaffold) so
        // the navigationSuite slot can swap a shorter icon-only bar in when labels are off (Option A). The
        // content slot below is unchanged (#529 content-inset handling stays put).
        NavigationSuiteScaffoldLayout(
            navigationSuite = {
                RedfaceBottomNavigationSuite(
                    navLayoutType = navLayoutType,
                    navBarLabels = navBarLabels,
                    currentDestination = currentDestination,
                    mpUnreadCount = mpUnreadCount,
                    onItemClick = onNavItemClick,
                )
            },
            layoutType = navLayoutType,
        ) {
            // #398 — no global side gutter here. Each screen owns its own lateral rhythm
            // (listings keep their 16/24 dp content padding, readers compensate explicitly),
            // so the nav host no longer steals 8 dp/side from every screen. The Surface is kept
            // for the theme background/elevation; only its horizontal padding was removed.
            // #529 — consumes the bottom nav-bar inset under a bottom-bar layout (no-op otherwise).
            val activeBackStack = backStacks.getValue(currentDestination)
            // #667 — at a secondary tab's ROOT, NavDisplay's own back handler is disabled (size == 1)
            // and the back would finish the Activity (bug). Intercept here to return to the previous
            // tab instead; Flags (home) keeps the default exit. Composed ABOVE NavDisplay, so NavDisplay
            // still wins while it can pop (size > 1); the immersive back FAB (#518) routes through the
            // same dispatcher, so it is covered. RedfaceNavHost.onRootBack is a belt-and-suspenders for a
            // future nav3 that might invoke onBack at the root.
            TabRootBackHandler(
                currentDestination = currentDestination,
                activeBackStackSize = activeBackStack.size,
                onRootBack = onRootTabBack,
            )
            Box(modifier = Modifier.fillMaxSize()) {
                Surface(modifier = contentInsetModifier) {
                    val platformUriHandler = LocalUriHandler.current
                    val alwaysAskLinkApp = LocalAlwaysAskLinkApp.current
                    val uriHandlerForTab: (TopLevelDestination) -> UriHandler = { origin ->
                        HfrInAppUriHandler(
                            context = context,
                            openRouteInApp = { parsed -> openRouteInApp(origin, parsed, backStacks, switchTab) },
                            openModerationAlert = { target ->
                                moderationAlertLinkViewModel.onIntent(ModerationAlertLinkIntent.Open(target))
                            },
                            platformUriHandler = platformUriHandler,
                            alwaysAskExternalApp = alwaysAskLinkApp,
                        )
                    }
                    val accountMenu: @Composable (NavBackStack<NavKey>) -> Unit = { stack ->
                        RedfaceAccountMenu(
                            authState = authState,
                            versionName = BuildConfig.VERSION_NAME,
                            versionCode = BuildConfig.VERSION_CODE,
                            onLogin = { stack.add(LoginRoute) },
                            onLogout = accountViewModel::logout,
                            onOpenDiagnostics = { stack.add(DiagnosticsRoute) },
                            onReportContent = {
                                openReportFromAccount(stack)
                            },
                            avatarUrl = accountAvatarUrl,
                            avatarAppearance = accountAvatarAppearance,
                        )
                    }
                    CompositionLocalProvider(
                        LocalNeighbourImagePolicy provides themeViewModel.neighbourImagePolicy,
                    ) {
                        RedfaceNavHost(
                            backStacks = backStacks,
                            currentDestination = currentDestination,
                            tabArrival = tabArrival,
                            stackVersions = stackVersions,
                            uriHandlerForTab = uriHandlerForTab,
                            // #667 — invoked if NavDisplay ever calls onBack at the root (defensive; the
                            // parent BackHandler above handles it in the current nav3 where it does not).
                            onRootBack = onRootTabBack,
                            tabAccountMenu = accountMenu,
                            isAuthenticated = authState is AuthState.Authenticated,
                            flagsTabArrivalPending = flagsTabArrivalPending,
                            onFlagsTabArrivalConsumed = { flagsTabArrivalPending = false },
                            flagsQuickConfigRequest = flagsQuickConfigRequest,
                            // #603 bug fix — reset the counter once FlagsRoute handled it, so a re-mount
                            // (return from a category/topic) does not replay the sheet open (Codex review).
                            onFlagsQuickConfigConsumed = { flagsQuickConfigRequest = 0 },
                            flagsSubmitAckNavState = FlagsSubmitAckNavState(
                                request = flagsSubmitAckRequest.takeIf {
                                    flagsSubmitAckAccount == authenticatedCanonicalPseudo
                                } ?: 0L,
                                operation = flagsSubmitAckOperation,
                                onPublish = { operation, owner ->
                                    if (owner != null && owner == authenticatedCanonicalPseudo) {
                                        flagsSubmitAckSequence += 1L
                                        flagsSubmitAckRequest = flagsSubmitAckSequence
                                        flagsSubmitAckOperation = operation
                                        flagsSubmitAckAccount = owner
                                    }
                                },
                                onConsumed = { consumedId ->
                                    if (flagsSubmitAckRequest == consumedId) {
                                        flagsSubmitAckRequest = 0L
                                    }
                                },
                            ),
                            onCheckReportMessages = {
                                openMessagesForReport(
                                    messagesBackStack,
                                    requestInboxRefresh = {
                                        privateMessageSentSignal = (privateMessageSentSignal ?: 0L) + 1L
                                    },
                                    switchTab = switchTab,
                                )
                            },
                            privateMessageNavState = PrivateMessageNavState(
                                // #531 — the screen only needs membership, so it gets the marked thread ids;
                                // the dates stay nav-internal, consumed by reconcileReadMarks below.
                                readThreadIds = readPrivateMessageThreadIds.keys,
                                multiRecipientThreadIds = multiRecipientThreadIds,
                                onThreadLoaded = { threadId ->
                                    // #453 (Codex review) — decrement the badge ONLY when the conversation was
                                    // unread when opened AND this is its first read of the session (predicate
                                    // extracted to keep this composable under detekt's complexity threshold).
                                    val decrement = shouldDecrementUnreadBadge(
                                        threadId = threadId,
                                        unreadOnOpen = unreadOnOpenThreadIds,
                                        alreadyRead = readPrivateMessageThreadIds.keys,
                                    )
                                    if (decrement) {
                                        mpBadgeViewModel.onThreadRead(threadId)
                                    }
                                    // (C1, 4-flavor MAJOR) the per-open unread flag is a PER-OPEN pending
                                    // too: CONSUME it here once the decrement decision is made. Without
                                    // this, a later re-fire / re-open keeps `threadId in unreadOnOpen`,
                                    // and after #531 drops the read mark the thread re-decrements the
                                    // badge from a stale unread state. A genuinely-unread re-open rearms
                                    // it via onThreadOpenedUnread.
                                    unreadOnOpenThreadIds = unreadOnOpenThreadIds - threadId
                                    // #531 — record the mark keyed by the conversation date captured at
                                    // open-time (openThreadDates). reconcileReadMarks later compares the
                                    // server date against it. (Codex MAJOR 3) the open-time date is a
                                    // PER-OPEN pending: CONSUME it here so a later re-open of the same
                                    // thread WITHOUT a fresh inbox date can't reuse this stale baseline —
                                    // (W1) but withReadMark now preserves an already-stored real baseline
                                    // before falling back to the MAX sentinel.
                                    readPrivateMessageThreadIds = readPrivateMessageThreadIds
                                        .withReadMark(threadId, openThreadDates)
                                    openThreadDates = openThreadDates - threadId
                                },
                                // #531 — fresh page-1 network result: drop the marks HFR now reports as
                                // genuinely unread again (server date strictly newer than the open-time date).
                                // (Codex BLOCKER 1) dedupe by generation OUTSIDE the screen composition: the
                                // reconcile effect can refire for the same generation on a stale page-1
                                // Content, so ignore an already-reconciled generation; otherwise record it
                                // BEFORE reconciling.
                                onReconcileReadMarks = { generation, conversations ->
                                    val pass = reconcilePass(
                                        marks = readPrivateMessageThreadIds,
                                        lastReconciled = lastReconciledGeneration,
                                        generation = generation,
                                        freshConversations = conversations,
                                    )
                                    lastReconciledGeneration = pass.lastReconciled
                                    readPrivateMessageThreadIds = pass.marks
                                    openThreadDates = openThreadDates + pass.newerDates
                                },
                                onThreadOpenedAsMulti = { threadId ->
                                    multiRecipientThreadIds = multiRecipientThreadIds + threadId
                                },
                                onThreadOpenedUnread = { threadId ->
                                    unreadOnOpenThreadIds = unreadOnOpenThreadIds + threadId
                                },
                                onThreadOpenedAt = { threadId, date ->
                                    openThreadDates = openThreadDates + (threadId to date)
                                },
                                sentSignal = privateMessageSentSignal,
                                onConversationSent = {
                                    privateMessageSentSignal = (privateMessageSentSignal ?: 0L) + 1L
                                },
                            ),
                            privateMessageSubmitNavState = PrivateMessageSubmitNavState(
                                account = authenticatedCanonicalPseudo,
                                pending = privateMessagePendingSubmit,
                                onPublish = { threadId, page, operation, submittingAccount ->
                                    authenticatedCanonicalPseudo?.takeIf {
                                        it.isNotBlank() && it == submittingAccount
                                    }?.let { account ->
                                        // A retained nav-entry ViewModel survives activity recreation,
                                        // while this plain remember counter does not. Seed from wall time
                                        // so the first post-recreation event cannot reuse the last small
                                        // id remembered by that ViewModel; maxOf keeps rapid sends strict.
                                        privateMessageSubmitEventId = maxOf(
                                            privateMessageSubmitEventId + 1,
                                            System.currentTimeMillis(),
                                        )
                                        privateMessagePendingSubmit = PrivateMessagePendingSubmit(
                                            account = account,
                                            threadId = threadId,
                                            result = PrivateMessageSubmitResult(
                                                eventId = privateMessageSubmitEventId,
                                                page = page,
                                                account = account,
                                                operation = operation,
                                            ),
                                        )
                                    }
                                },
                                onConsumed = { eventId ->
                                    if (privateMessagePendingSubmit?.result?.eventId == eventId) {
                                        privateMessagePendingSubmit = null
                                    }
                                },
                            ),
                            topicTitleNavState = TopicTitleNavState(
                                titles = topicTitleCache,
                                onTitleLoaded = { cat, post, title ->
                                    topicTitleCache = topicTitleCache.withTitle(TopicTitleKey(cat, post), title)
                                },
                            ),
                            topicScrollNavState = TopicScrollNavState(
                                anchors = topicScrollAnchorCache,
                                onAnchorSaved = { cat, post, page, anchor ->
                                    topicScrollAnchorCache = topicScrollAnchorCache.withScrollAnchor(
                                        TopicScrollKey(cat, post, page),
                                        anchor,
                                    )
                                },
                            ),
                            topicSubmitNavState = TopicSubmitNavState(
                                account = authenticatedCanonicalPseudo,
                                pending = topicSubmitRelay.pending?.takeIf {
                                    it.result.account == authenticatedCanonicalPseudo
                                },
                                onPublish = { cat, post, targetPage, scrollTo, quotes, operation, owner ->
                                    if (owner != null && owner == authenticatedCanonicalPseudo) {
                                        topicSubmitRelay.publish(
                                            cat, post, targetPage, scrollTo, quotes, operation, owner,
                                        )
                                    }
                                },
                                onConsumed = topicSubmitRelay::consume,
                            ),
                            multiQuoteNavState = MultiQuoteNavState(
                                basket = multiQuoteBasket,
                                onToggle = { scope, selection ->
                                    multiQuoteBasket = multiQuoteBasket.toggled(scope, selection)
                                },
                                onTogglePrivateMessage = { scope, selection, blockedAuthorsAddedAt ->
                                    multiQuoteBasket = multiQuoteBasket.toggled(scope, selection, blockedAuthorsAddedAt)
                                },
                                onPrunePrivateMessage = { scope, numreponses, blockedAuthorsAddedAt ->
                                    multiQuoteBasket = multiQuoteBasket.withoutSelections(
                                        scope, numreponses, blockedAuthorsAddedAt,
                                    )
                                },
                                onClear = { multiQuoteBasket = null },
                                onConsume = { scope -> multiQuoteBasket = multiQuoteBasket.consumedBy(scope) },
                                pendingEditorQuotes = pendingEditorQuotes,
                                onEditorQuotesHandoff = { pendingEditorQuotes = it },
                            ),
                            topicPollNavState = TopicPollNavState(
                                expansions = topicPollExpansionCache,
                                onExpansionChanged = { cat, post, expanded ->
                                    topicPollExpansionCache = topicPollExpansionCache.withPollExpansion(
                                        TopicPollKey(cat, post),
                                        expanded,
                                    )
                                },
                            ),
                            immersiveNavBarNavState = ImmersiveNavBarNavState(
                                // #518 follow-up — observe scroll only when immersive is on AND a scroll-driven
                                // mode is selected (helper keeps the && out of RedfaceApp's complexity budget).
                                active = immersiveScrollReportActive(hideSystemNavBar, immersiveNavBarReveal),
                                onScrollFacts = { atBottom, scrollingUp ->
                                    topicNavBarScroll = NavBarScrollFacts(atBottom, scrollingUp)
                                },
                            ),
                            onOpenProfile = { origin, userId, pseudo, avatarUrl ->
                                // Review feedback I3: capture the **origin** tab so that
                                // « Voir le profil complet » lands on the correct back stack
                                // even if the user switches tabs while the sheet is open.
                                profileSheetRequest = ProfileSheetRequest(
                                    userId = userId,
                                    pseudo = pseudo,
                                    avatarUrl = avatarUrl,
                                    origin = origin,
                                )
                            },
                        )
                    }
                }
                // #518 follow-up — in-app back affordance for immersive mode: a discreet FAB that
                // fires the SAME back action as the system button (OnBackPressedDispatcher), so the
                // hidden Android nav bar never has to be swiped back in. Visibility predicate is a pure
                // helper (keeps RedfaceApp under detekt's complexity threshold); the composable no-ops
                // when not visible so the `.align`/`.padding` BoxScope modifier stays at this call site.
                ImmersiveBackButton(
                    visible = shouldShowImmersiveBackButton(
                        hideSystemNavBar = hideSystemNavBar,
                        immersiveBackButton = immersiveBackButton,
                        backStackSize = activeBackStack.size,
                        topRoute = topRoute,
                    ),
                    onBack = { backDispatcher?.onBackPressed() },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                )
            }
        }

        // Phase 2 finish (#208) — profile bottom sheet, rendered as an overlay on top of
        // the current tab. The sheet is not a Navigation entry, so its Hilt ViewModel uses
        // the Activity store. `ProfilePreviewSheet` supplies `key = "profile-$userId"` to
        // avoid reusing the first opened profile for every subsequent tap. Reopening the
        // same userId intentionally reuses that Activity-scoped state in this MVP.
        // `profileSheetRequest` drives visibility; setting it to null dismisses the sheet.
        profileSheetRequest?.let { request ->
            // key = userId recreates the Compose sheet slot when the target profile changes.
            // It does not by itself change the ViewModelStoreOwner; the Hilt key in the sheet
            // is what scopes one VM per userId.
            androidx.compose.runtime.key(request.userId) {
                ProfilePreviewSheet(
                    userId = request.userId,
                    pseudoHint = request.pseudo,
                    avatarUrlHint = request.avatarUrl,
                    onDismiss = { profileSheetRequest = null },
                    onOpenFullProfile = { userId, pseudo, avatarUrl ->
                        profileSheetRequest = null
                        // Review feedback I3: route the full-page entry to the back
                        // stack of the **origin** tab — the tab the user was on when
                        // the sheet was opened — not the tab currently focused. The
                        // user can switch tabs while the sheet is up ; tapping
                        // « Voir le profil complet » must land where they started.
                        backStacks.getValue(request.origin).add(
                            ProfileFullRoute(
                                userId = userId,
                                pseudo = pseudo,
                                avatarUrl = avatarUrl,
                            ),
                        )
                        // Switch back to the origin tab so the new entry is visible.
                        activateTab(request.origin)
                    },
                )
            }
        }

        ModerationAlertLinkHost(moderationAlertLinkViewModel, topicTitleCache, openInAppRoute)

        // Seasonal look: one dark status bar over every screen, matching the single icon contrast.
        SeasonalStatusBar(viewerRouteActive = topRoute is ImageViewerRoute)
        ChristmasSnowfall(viewKey = topRoute.seasonalViewKey())
        NewYearFireworks(viewKey = topRoute.seasonalViewKey(), today = today)
        // #445 — debug bounds overlay, emitted LAST so it paints on top of every sibling (the nav
        // scaffold + the profile sheet). The root content is Box-stacked by z-order = emission order,
        // so no explicit wrapper is needed.
        DevDebugBoundsOverlay(enabled = debugBoundsOverlay)
    }
}

/**
 * #445 — renders the [DebugBoundsOverlay] only when [enabled] AND the build is the DEV channel
 * ([BuildConfig.FLAVOR]). Both gates live here (not in [RedfaceApp]) so the channel check can NEVER be
 * bypassed and so [RedfaceApp] stays a single call site. Off the dev channel, or when the preference is
 * off, the overlay composable is never composed — zero cost.
 */
@Composable
private fun DevDebugBoundsOverlay(enabled: Boolean) {
    if (enabled && BuildConfig.FLAVOR == DEV_CHANNEL) {
        DebugBoundsOverlay()
    }
}

/**
 * #518 follow-up — whether to show the in-app immersive « back » FAB. Pure predicate, extracted so
 * [RedfaceApp] stays under detekt's cyclomatic-complexity threshold. Shown only when:
 * - immersive mode hides the system navigation bar ([hideSystemNavBar]), AND
 * - the companion option is on ([immersiveBackButton]), AND
 * - there is a back entry in the active tab ([backStackSize] > 1) — never an app-exit at a tab root, AND
 * - the current route is not a full-screen editor ([topRoute] does not hide the navigation suite): those
 *   own the bottom region for their IME-pinned submit bar, so a bottom-start FAB would overlap it. A
 *   3-button user there can still swipe-reveal the bar; gesture users keep the edge back gesture.
 */
private fun shouldShowImmersiveBackButton(
    hideSystemNavBar: Boolean,
    immersiveBackButton: Boolean,
    backStackSize: Int,
    topRoute: NavKey?,
): Boolean = hideSystemNavBar &&
    immersiveBackButton &&
    backStackSize > 1 &&
    !topRoute.hidesNavigationSuite()

/**
 * #518 follow-up — discreet in-app « back » affordance for immersive mode. A [SmallFloatingActionButton]
 * pinned bottom-start that fires [onBack] — wired in [RedfaceApp] to the host's `OnBackPressedDispatcher`,
 * i.e. the EXACT action of the system back button (nav3 pops the active tab's back stack). It lets a user
 * navigate back without swiping the hidden Android navigation bar in. Low-key secondary-container colours
 * so it does not fight the content. No-ops when [visible] is false (the visibility rule lives in
 * [shouldShowImmersiveBackButton]); the early return keeps the BoxScope `.align`/`.padding` modifier at
 * the single call site rather than duplicated here.
 */
@Composable
private fun ImmersiveBackButton(
    visible: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val description = stringResource(R.string.immersive_back_description)
    SmallFloatingActionButton(
        onClick = onBack,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier.semantics { contentDescription = description },
    ) {
        Icon(
            painter = painterResource(CoreUiR.drawable.ic_arrow_back),
            contentDescription = null,
        )
    }
}

// #445 — the `channel` product flavor whose BuildConfig.FLAVOR gates the debug bounds overlay. Matches
// the `dev` flavor name in app/build.gradle.kts; prod/beta never expose the overlay.
private const val DEV_CHANNEL: String = "dev"

/**
 * Ephemeral private-message navigation state, held in memory by the nav host and purged on every
 * auth transition. NONE of it is serialized into a Navigation route: [PrivateMessageThreadRoute]
 * stays opaque (threadId + page only) so private metadata never survives logout / account change
 * / process restore in the back stack.
 *
 * @property readThreadIds threads already opened (optimistic read marking in the inbox list).
 * @property multiRecipientThreadIds threads opened from the inbox as multi-recipient (MultiMP /
 *   "DT") — a UI hint so the thread header reads "Interlocuteurs multiples" even when the current
 *   page shows a single other author.
 * @property onThreadLoaded marks a thread read once its first page has successfully loaded.
 * @property onThreadOpenedAsMulti records that a thread was opened from a multi-recipient row.
 * @property onThreadOpenedUnread records that a thread was UNREAD when opened, so [onThreadLoaded]
 *   knows it may decrement the unread badge (an already-read conversation must not, #453).
 * @property onThreadOpenedAt #531 — records the conversation date seen when a thread is opened from
 *   the inbox; that date becomes the read mark's value so a later, strictly-newer server date can
 *   reconcile (re-unread) it (see [reconcileReadMarks]).
 * @property onReconcileReadMarks #531 — invoked on each fresh page-1 network result with the load
 *   GENERATION and the server conversations; drops the optimistic read marks HFR now reports as
 *   genuinely unread again. Deduped by generation in the host (Codex BLOCKER 1) so a re-fired effect
 *   on the same generation reconciles at most once.
 */
private data class PrivateMessageNavState(
    val readThreadIds: Set<Int>,
    val multiRecipientThreadIds: Set<Int>,
    val onThreadLoaded: (Int) -> Unit,
    val onThreadOpenedAsMulti: (Int) -> Unit,
    val onThreadOpenedUnread: (Int) -> Unit = {},
    val onThreadOpenedAt: (threadId: Int, date: Instant) -> Unit = { _, _ -> },
    val onReconcileReadMarks: (generation: Int, conversations: List<PrivateMessageSummary>) -> Unit =
        { _, _ -> },
    /** Inbox refresh request after a new conversation or an explicit report message check. */
    val sentSignal: Long? = null,
    /** #301 follow-up — bumps [sentSignal] when the composer reports a successful send. */
    val onConversationSent: () -> Unit = {},
)

/**
 * #453 (Codex review) — the unread badge decrements on a thread's first read of the session ONLY
 * when that thread was actually unread when opened ([unreadOnOpen]). Opening an already-read
 * conversation subtracts nothing, and re-opening one ([alreadyRead]) must not subtract twice.
 * Extracted from [onThreadLoaded] so the boolean connective stays out of RedfaceApp's cyclomatic
 * complexity budget. `internal` (like the other nav-state helpers) so the [ReadMarkReconcileTest]
 * can model the C1 consume-on-load sequence without a Compose host.
 */
internal fun shouldDecrementUnreadBadge(
    threadId: Int,
    unreadOnOpen: Set<Int>,
    alreadyRead: Set<Int>,
): Boolean = threadId in unreadOnOpen && threadId !in alreadyRead

/**
 * #531 — reconciles the optimistic inbox read marks ([marks]: threadId → date seen at open-time)
 * against a FRESH page-1 network result ([freshConversations]). Returns the set of marked thread ids
 * to DROP: a conversation that the server still reports unread, that we had marked read, AND whose
 * server date is STRICTLY after the recorded open-time date — i.e. a genuine new MP arrived after the
 * user last read it, so the server's "unread" must win over our optimistic mark.
 *
 * Gating rationale (Codex): the comparison is `isAfter`, never `>=`. An identical date is the echo of
 * the pre-read dot (the server response that motivated the read, observed again on refresh) — dropping
 * the mark there would make a just-read thread re-blink unread (a regression). A conversation absent
 * from [freshConversations] is never inferred unread (no page-1 entry, no decision). A conversation the
 * server reports read (`!hasUnread`) leaves its mark untouched (it would be redundant anyway).
 *
 * Pure and Compose-free so it is unit-testable; the caller only runs it on a genuine network success
 * (not a recomposition / cached page), driven by [MessagesUiState.networkLoadGeneration].
 */
internal fun reconcileReadMarks(
    marks: Map<Int, Instant>,
    freshConversations: List<PrivateMessageSummary>,
): Set<Int> = freshConversations.asSequence()
    .filter { conversation ->
        conversation.hasUnread &&
            marks[conversation.threadId]?.let { conversation.date.isAfter(it) } == true
    }
    .map { it.threadId }
    .toSet()

/**
 * #531 — applies [reconcileReadMarks] to drop the now-genuinely-unread marks from this read-mark map.
 * Returns the SAME instance when nothing is reconciled, so a routine page-1 refresh (the common case:
 * no new MP) neither allocates a new map nor triggers a [RedfaceApp] recomposition. Folds the empty-set
 * guard out of the composable to keep it under detekt's cyclomatic-complexity budget.
 */
internal fun Map<Int, Instant>.withoutReconciled(
    freshConversations: List<PrivateMessageSummary>,
): Map<Int, Instant> {
    val stale = reconcileReadMarks(this, freshConversations)
    return if (stale.isEmpty()) this else this - stale
}

/**
 * #531 (Codex BLOCKER 1) — result of a generation-deduped reconcile pass. Both fields are returned so
 * the caller updates its two pieces of state atomically (the high-water generation and the read-mark
 * map). When [generation] is not newer than [lastReconciled], [marks] is the input map unchanged and
 * [lastReconciled] is unchanged too — the pass was a no-op.
 *
 * [newerDates] holds the inbox date of each thread whose mark was dropped. A thread kept open in another
 * tab can be read again without a new open: its next mark needs that date, not the sentinel.
 */
internal data class ReconcilePass(
    val marks: Map<Int, Instant>,
    val lastReconciled: Int,
    val newerDates: Map<Int, Instant> = emptyMap(),
)

/**
 * #531 (Codex BLOCKER 1) — once-per-generation reconciliation, hoisted OUT of the MessagesScreen
 * composition. The reconcile effect can re-fire for the SAME [generation] when the screen re-enters
 * composition (thread → back lands on a stale page-1 [MessagesUiState.Mode.Content]); keying the
 * effect alone does not guard that. So the host keeps a high-water mark ([lastReconciled]) and this
 * pure function:
 *  - ignores `generation <= lastReconciled` (returns the inputs untouched → idempotent re-fire), else
 *  - advances the high-water mark to [generation] AND applies [withoutReconciled].
 *
 * Compose-free so the dedupe + idempotence are unit-testable without a UI host.
 */
internal fun reconcilePass(
    marks: Map<Int, Instant>,
    lastReconciled: Int,
    generation: Int,
    freshConversations: List<PrivateMessageSummary>,
): ReconcilePass = if (generation <= lastReconciled) {
    ReconcilePass(marks, lastReconciled)
} else {
    val kept = marks.withoutReconciled(freshConversations)
    val newerDates = freshConversations
        .filter { it.threadId in marks && it.threadId !in kept }
        .associate { it.threadId to it.date }
    ReconcilePass(kept, generation, newerDates)
}

/**
 * #531 (Codex BLOCKER 2) — baseline used for a read mark when NO real open-time date was captured (the
 * DT / deep-link open path never records one). It is [Instant.MAX] on purpose: `serverDate.isAfter(MAX)`
 * is ALWAYS false, so such a mark is NEVER dropped by [reconcileReadMarks] — it only ever clears on the
 * auth purge. This is the conservative choice: a just-read thread with no baseline must never be
 * re-flagged unread on a mere echo of its dot. (The original [Instant.EPOCH] was the inverse: every
 * server date exceeded it, so any dot echo re-unread the thread.)
 */
private val NO_RECONCILE_BASELINE: Instant = Instant.MAX

/**
 * #531 — adds an optimistic read mark for [threadId], keyed by the conversation date captured at
 * open-time ([openDates]). A thread with no captured date falls back to [NO_RECONCILE_BASELINE]
 * ([Instant.MAX]), so it is never reconciled back to unread (see that constant). Extracted to keep
 * [RedfaceApp]'s Elvis out of its cyclomatic-complexity budget.
 *
 * (W1, 4-flavor MAJOR) — `onThreadLoaded` fires once per network load (page change, PTR),
 * not once per visit, and the per-open [openDates] entry is consumed after the first fire. A later
 * re-fire in the SAME visit must NOT clobber a real baseline already stored for this thread: prefer
 * an existing real mark ([this] [threadId]) before falling back to the MAX sentinel. Order:
 * fresh open-time date → already-stored mark → sentinel.
 */
internal fun Map<Int, Instant>.withReadMark(
    threadId: Int,
    openDates: Map<Int, Instant>,
): Map<Int, Instant> =
    this + (threadId to (openDates[threadId] ?: this[threadId] ?: NO_RECONCILE_BASELINE))

/**
 * Bug fix (build 89) — per-topic title cache plumbed into [RedfaceNavHost]. Historical trigger: a
 * topic page change replaced the TopicRoute (new nav entry → new ViewModel → Loading with no topic
 * yet), flashing the generic « Sujet » title in the top app bar. Since #895 étape 4 in-topic page
 * changes keep the entry — the cache serves fresh ENTRIES on an already-visited topic. The `var`
 * backing [titles] lives in [RedfaceApp] so it survives the entry recreation; [onTitleLoaded]
 * writes the freshly-loaded title back and the next entry reads it via TopicRequest.titleHint.
 * Keyed by `(cat, post)` ([TopicTitleKey]) — a topic id is unique only per HFR category — so titles
 * never bleed across categories. Same read-map + onLoaded-callback shape as
 * [PrivateMessageNavState].
 *
 * @property titles last known title per topic, fed into TopicRequest.titleHint.
 * @property onTitleLoaded records a topic's title once its page has loaded.
 */
private data class TopicTitleNavState(
    val titles: Map<TopicTitleKey, String>,
    val onTitleLoaded: (cat: Int, post: Int, title: String) -> Unit,
)

/**
 * #307 — per-page scroll-anchor cache plumbed into [RedfaceNavHost], twin of [TopicTitleNavState].
 * The `var` backing [anchors] lives in [RedfaceApp] so it survives the nav-entry recreation;
 * [onAnchorSaved] records the read position (under its CANONICAL page — the in-VM engine may have
 * switched pages since entry, #895 étape 4) when a topic screen leaves the composition, and the
 * next ENTRY landing on the same `(cat, post, page)` ([TopicScrollKey]) restores it — unless the
 * route carries a higher-priority `scrollTo` (cf. [resolveTopicScrollRestoration]). In-topic page
 * changes never consult this cache (the engine keeps its own per-page RAM anchors) : it serves
 * CROSS-ENTRY restores only (reopen the same topic page later in the session). Same read-map +
 * on-event-callback shape as [TopicTitleNavState] / [PrivateMessageNavState]; in-memory only
 * (session-scoped), never serialized into a route.
 *
 * @property anchors last saved read position per visited topic page.
 * @property onAnchorSaved records a page's read position when its screen is disposed.
 */
private data class TopicScrollNavState(
    val anchors: Map<TopicScrollKey, TopicScrollAnchor>,
    val onAnchorSaved: (cat: Int, post: Int, page: Int, anchor: TopicScrollAnchor) -> Unit,
)

/**
 * #895 étape 4 (PR 2) — whether [below] (the nav entry under the editor being popped) is the
 * topic a successful submit targeted. Publishing without this guard would arm an outcome that a
 * LATER unrelated open of the same topic would consume — e.g. an editor opened straight from the
 * Flags list (`onReplyFlag`) pops back to the LIST, not to a topic entry.
 */
internal fun isTopicEntryFor(below: Any?, cat: Int, topicId: Int): Boolean {
    val topic = below as? TopicRoute ?: return false
    return topic.cat == cat && topic.post == topicId
}

/**
 * #895 étape 4 (PR 2) — post-submit handoff bundle threaded into [RedfaceNavHost], same
 * hoisted-state shape as [TopicScrollNavState]. Replaces the historical route-replace +
 * `submitSignal` rebuild (PR #420 stance : one-shot intentions are transient nav state, never
 * route fields).
 *
 * @property pending the one submit outcome currently owed to a topic entry, or `null`.
 * @property onPublish arms the outcome for `(cat, post)` — called BEFORE the editor pop so the
 *   revealed topic entry finds it on first recomposition ; stamps a fresh monotonic eventId.
 * @property onConsumed clears the slot once the topic screen applied the result.
 */
private data class TopicSubmitNavState(
    val account: String?,
    val pending: TopicPendingSubmit?,
    val onPublish: (Int, Int, Int?, Int?, List<Int>, PostSubmitOperation, String?) -> Unit,
    val onConsumed: (Long) -> Unit,
)

/**
 * #1301 — the bounded « message published » acknowledgement owed to the FLAGS list, twin of
 * [TopicSubmitNavState] for the one screen that can host an editor without being the target topic
 * (cf. [SubmitHandoff]). The list refreshes nothing and navigates nowhere; the operation selects
 * its success label and the host purges the pending id on session transitions.
 *
 * @property request raised by the editor entry BEFORE its pop; `0` means nothing is owed.
 * @property onPublish arms the acknowledgement.
 * @property onConsumed clears this exact id as soon as the snackbar is actually presented.
 */
private data class FlagsSubmitAckNavState(
    val request: Long,
    val operation: PostSubmitOperation,
    val onPublish: (PostSubmitOperation, String?) -> Unit,
    val onConsumed: (Long) -> Unit,
)

/**
 * #1040 lot 6 — one successful MP-reply outcome, scoped to the canonical authenticated pseudo and
 * conversation. The payload stays opaque (event id + page); no private subject/correspondent enters
 * navigation state. Plain memory only and purged on every authentication transition.
 */
internal data class PrivateMessagePendingSubmit(
    val account: String,
    val threadId: Int,
    val result: PrivateMessageSubmitResult,
) {
    fun matches(account: String?, threadId: Int): Boolean =
        account != null && this.account == account && this.threadId == threadId
}

/** The entry below an MP editor must be the exact conversation that accepted the reply. */
internal fun isPrivateMessageThreadEntryFor(below: Any?, threadId: Int): Boolean =
    (below as? PrivateMessageThreadRoute)?.threadId == threadId

/**
 * Editor→retained-conversation handoff. [onPublish] runs before the guarded editor pop and stamps a
 * monotonic event id; [onConsumed] compare-and-clears the single slot after the ViewModel applies it.
 */
private data class PrivateMessageSubmitNavState(
    val account: String?,
    val pending: PrivateMessagePendingSubmit?,
    val onPublish: (threadId: Int, page: Int, operation: PostSubmitOperation, account: String?) -> Unit,
    val onConsumed: (eventId: Long) -> Unit,
)

/**
 * #291 — multi-quote nav bundle threaded into [RedfaceNavHost], same shape as the other
 * hoisted-state bundles ([TopicScrollNavState], `TopicTitleNavState`).
 *
 * #604 lot 3 — also carries the editor quote HANDOFF : [pendingEditorQuotes] is set (via
 * [onEditorQuotesHandoff]) right before a topic editor is pushed with citations (« Citer N » or a
 * sheet escalation), read once by that editor entry into its assisted request, then cleared (null).
 * Never serialised into the route — the selections are transient by decision. The MP reply no
 * longer uses it (#1450): its request is durable and its route only carries `consumesQuoteBasket`.
 *
 * #868/#869/#870 — the handoff also says whether the editor session CONSUMED the hoisted basket
 * ([EditorQuotesHandoff.consumesBasket]): only a « Citer N » launch (or a sheet escalation of one)
 * does. The basket is no longer cleared at editor OPEN — it survives a back/cancel so the
 * selection re-arms the « Citer N » FAB. ED-88 (#1616) — a basket-consuming session empties it as
 * soon as its citations are DURABLE in the draft (sealed C/Q transaction), and at the latest on its
 * SUBMIT SUCCESS for a topic editor with quote cards. The MP reply requires a sealed delivery that
 * covers the current basket; a failed or dormant delivery leaves it armed.
 */
private data class MultiQuoteNavState(
    val basket: MultiQuoteBasket?,
    val onToggle: (scope: QuoteScope, selection: QuoteSelection) -> Unit,
    val onTogglePrivateMessage: (QuoteScope.PrivateMessage, QuoteSelection, Map<String, Long>) -> Unit,
    val onPrunePrivateMessage: (QuoteScope.PrivateMessage, Set<Int>, Map<String, Long>) -> Unit,
    val onClear: () -> Unit,
    val onConsume: (scope: QuoteScope) -> Unit,
    val pendingEditorQuotes: EditorQuotesHandoff? = null,
    val onEditorQuotesHandoff: (EditorQuotesHandoff?) -> Unit = {},
)

/**
 * #868-#870/#1074 — what a full-screen editor opening receives: its scoped quote selections, and
 * whether
 * a successful submit of THAT session must empty the hoisted multi-quote basket. `consumesBasket`
 * is decided by the OPEN PATH (« Citer N » / escalation of a basket-armed sheet = true ; « Citer »
 * simple, #823 long-press and plain replies = false) — never inferred from the quote count. The
 * [scope] is checked by the receiving editor before exposing the selections, so a handoff for one
 * topic or private conversation cannot bleed into another writing target.
 */
internal data class EditorQuotesHandoff(
    val scope: QuoteScope,
    val quotes: List<QuoteSelection>,
    val consumesBasket: Boolean,
    val consumesInlineBasket: Boolean = consumesBasket && quotes.isEmpty(),
)

/** Returns this handoff only when it belongs to the editor's exact [scope]. */
internal fun EditorQuotesHandoff?.forScope(scope: QuoteScope?): EditorQuotesHandoff? =
    this?.takeIf { scope != null && it.scope == scope }

/**
 * #465 — per-topic poll-expansion bundle threaded into [RedfaceNavHost], same shape and survival
 * rationale as the other hoisted-state bundles ([TopicScrollNavState], [TopicTitleNavState]):
 * state owned by the topic screen dies when its entry leaves the back stack, so hoisting makes the
 * choice survive leaving and reopening the topic (and survived the per-page entry swap back when
 * page changes replaced the route, pre-#895 étape 4 — the original trigger). The `var` backing
 * [expansions] lives in [RedfaceApp]. A `null` lookup (no entry for the topic) means « follow the
 * automatic poll policy »; [onExpansionChanged] records the user's manual toggle.
 *
 * @property expansions the manual collapse/expand choice per topic the user has toggled.
 * @property onExpansionChanged records a topic's manual poll choice when the card is tapped.
 */
private data class TopicPollNavState(
    val expansions: Map<TopicPollKey, Boolean>,
    val onExpansionChanged: (cat: Int, post: Int, expanded: Boolean) -> Unit,
)

/**
 * #518 follow-up — raw scroll facts of the active topic, reported UP so RedfaceApp (the single owner of
 * the window navigation bar) can decide whether to reveal the hidden bar (cf. [shouldRevealNavBar]).
 * Plain booleans, structural equality so re-reporting identical facts is a recomposition no-op.
 */
private data class NavBarScrollFacts(
    val atBottom: Boolean = false,
    val scrollingUp: Boolean = false,
)

/**
 * #518 follow-up — immersive nav-bar reveal plumbing threaded into [RedfaceNavHost], same hoisted-bundle
 * shape as [TopicScrollNavState]. [active] (immersive on AND mode != MANUAL) gates the topic screen's
 * scroll observer so it is a no-op otherwise; [onScrollFacts] bubbles the facts up to the `var` in
 * [RedfaceApp].
 */
private data class ImmersiveNavBarNavState(
    val active: Boolean,
    val onScrollFacts: (atBottom: Boolean, scrollingUp: Boolean) -> Unit,
)

/**
 * #518 follow-up — whether the scroll position currently asks for the hidden system nav bar to come
 * back ([shouldRevealNavBar]). Fed to the pure `appSystemBars` policy, which combines it with the
 * immersive setting and the viewer intent. Extracted so the unpacking stays out of RedfaceApp's
 * cyclomatic-complexity budget.
 */
private fun navBarRevealedByScroll(
    mode: ImmersiveNavBarReveal,
    scroll: NavBarScrollFacts,
): Boolean = shouldRevealNavBar(mode, scroll.atBottom, scroll.scrollingUp)

/**
 * #518 follow-up — whether the topic screen should report its scroll facts: immersive on AND a
 * scroll-driven reveal mode selected (MANUAL / immersive-off makes the reporter a no-op). Extracted
 * to keep the `&&` out of RedfaceApp's complexity budget.
 */
private fun immersiveScrollReportActive(
    hideSystemNavBar: Boolean,
    mode: ImmersiveNavBarReveal,
): Boolean = hideSystemNavBar && mode != ImmersiveNavBarReveal.MANUAL

/**
 * #518 follow-up — clears the reported scroll facts whenever the active top route is NOT a topic, so a
 * stale « at bottom » can never keep the nav bar revealed off-topic. The `topRoute is TopicRoute` guard
 * (and thus its branch) lives here rather than in RedfaceApp's body, keeping the latter under detekt's
 * cyclomatic-complexity threshold.
 */
@Composable
private fun ResetNavBarScrollOffTopic(topRoute: NavKey?, onReset: () -> Unit) {
    LaunchedEffect(topRoute) {
        if (topRoute !is TopicRoute) onReset()
    }
}

/**
 * #291 — multi-quote selection, hoisted to RedfaceApp (same survival rationale as
 * [TopicScrollNavState]: state owned by the topic screen dies when its entry leaves the back stack
 * — the editor round-trip, reopening the topic ; and, pre-#895 étape 4, every page change swapped
 * the entry). [selections] keeps SELECTION ORDER — the quotes are concatenated
 * in the order the user tapped them, not post order. #604 lot 2 enriched the entries from bare
 * numreponses to card snapshots captured at selection time so the quote cards never re-parse a
 * post. #1074 types both the owning [scope] and every selection's locator; uniqueness is the
 * `(scope, numreponse)` pair because HFR only guarantees `numreponse` inside one category.
 * [appliedBlockedAuthors] maps canonical pseudos to their block timestamps in the last blacklist
 * applied to the MP basket. It follows the selections across reader compositions.
 */
internal data class MultiQuoteBasket(
    val scope: QuoteScope,
    val selections: List<QuoteSelection>,
    val appliedBlockedAuthors: Map<String, Long> = emptyMap(),
) {
    fun matches(scope: QuoteScope): Boolean = this.scope == scope
}

/**
 * Toggles [selection] in the basket for [scope] — presence is keyed on the numreponse inside that
 * scope, so re-tapping a selected post removes it whatever snapshot/locator the caller rebuilt.
 * Selecting in a DIFFERENT scope replaces the basket (one quoting act at a time); removing the last
 * entry clears it to null so the « Citer N » affordance disappears instead of advertising an empty
 * selection. Seed a new MP basket with the blacklist under which its first selection was visible.
 * Further toggles preserve the applied snapshot so pending author purges can still run.
 */
internal fun MultiQuoteBasket?.toggled(
    scope: QuoteScope,
    selection: QuoteSelection,
    blockedAuthorsOnSelection: Map<String, Long> = emptyMap(),
): MultiQuoteBasket? {
    val current = this?.takeIf { it.matches(scope) }
        ?: return MultiQuoteBasket(scope, listOf(selection), blockedAuthorsOnSelection)
    val next = if (current.selections.any { it.numreponse == selection.numreponse }) {
        current.selections.filterNot { it.numreponse == selection.numreponse }
    } else {
        current.selections + selection
    }
    return if (next.isEmpty()) null else current.copy(selections = next)
}

/**
 * ED-88 (#1616) — true when this basket was shipped by the writing session of [scope] : that session
 * was opened by « Citer N » or escalated from one ([consumesBasket], decided by the open path), and
 * the basket is still that target's. The caller empties it on the durable delivery of the citations
 * and, as a safety net, on the successful submit. A basket re-armed elsewhere is never touched.
 */
internal fun MultiQuoteBasket?.isConsumedBy(scope: QuoteScope?, consumesBasket: Boolean): Boolean =
    consumesBasket && scope != null && this?.matches(scope) == true

/** A durable delivery can clear only the selections it actually includes. */
internal fun MultiQuoteBasket?.isConsumedBy(delivery: PendingInlineQuoteRequest, consumesBasket: Boolean): Boolean =
    consumesBasket && this != null && delivery.covers(scope, selections)

/** Apply a possibly buffered delivery to the basket at collection time, scoped to its sender. */
internal fun MultiQuoteBasket?.consumedBy(scope: QuoteScope): MultiQuoteBasket? =
    takeUnless { it.isConsumedBy(scope, consumesBasket = true) }

/** Applies a scoped purge and, for an MP update, remembers its blacklist with the surviving selections. */
internal fun MultiQuoteBasket?.withoutSelections(
    scope: QuoteScope,
    numreponses: Set<Int>,
    appliedBlockedAuthors: Map<String, Long>? = null,
): MultiQuoteBasket? {
    val current = this?.takeIf { it.matches(scope) } ?: return this
    val remaining = current.selections.filterNot { selection ->
        selection.numreponse in numreponses
    }
    return remaining.takeIf { it.isNotEmpty() }?.let {
        current.copy(selections = it, appliedBlockedAuthors = appliedBlockedAuthors ?: current.appliedBlockedAuthors)
    }
}

/**
 * Composite cache key for [TopicTitleNavState]. A topic id (`post`) is unique only **per HFR
 * category**, not globally — two categories can theoretically expose the same id (cf. the same
 * `(cat, topicId)` composite key in `SearchScreen`), so keying by `post` alone could flash the
 * wrong title across categories while a page loads. Keyed by `(cat, post)` to stay correct.
 */
internal data class TopicTitleKey(val cat: Int, val post: Int)

// Upper bound on the per-topic title cache (display hint only). A long reading session opens many
// topics; capping at a generous size keeps the map from growing unbounded for the app's lifetime.
// Eviction is FIFO (oldest insertions dropped) — losing a stale hint just falls back to « Sujet »
// for one loading frame, which is harmless.
internal const val TOPIC_TITLE_CACHE_MAX = 128

/**
 * Inserts [title] for [key] into the per-topic title cache, evicting the oldest entries past
 * [TOPIC_TITLE_CACHE_MAX]. `Map + pair` preserves insertion order (LinkedHashMap), so dropping from
 * the front evicts the least-recently-inserted titles. Extracted from [RedfaceApp] to keep that
 * composable under the cyclomatic-complexity budget.
 */
internal fun Map<TopicTitleKey, String>.withTitle(key: TopicTitleKey, title: String): Map<TopicTitleKey, String> {
    // Short-circuit when the title is unchanged: a page change within the same topic re-emits the
    // identical loaded title, and re-inserting it would allocate a fresh map + trigger a global
    // RedfaceApp recomposition for nothing.
    if (this[key] == title) return this
    val updated = this + (key to title)
    return if (updated.size > TOPIC_TITLE_CACHE_MAX) {
        updated.entries.drop(updated.size - TOPIC_TITLE_CACHE_MAX).associate { it.toPair() }
    } else {
        updated
    }
}

/** Renders the existing topic image-action effects for the app-owned viewer entry. */
@Composable
private fun ImageViewerSaveEffectHost(viewModel: PostImageActionsViewModel) {
    val context = LocalContext.current
    val shareFailedFeedback = stringResource(CoreUiR.string.post_image_menu_share_failed)
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            val messageRes = when (effect) {
                PostImageActionsViewModel.SaveImageEffect.SAVED -> TopicR.string.topic_image_menu_saved
                PostImageActionsViewModel.SaveImageEffect.FAILED_FETCH ->
                    TopicR.string.topic_image_menu_save_failed_fetch
                PostImageActionsViewModel.SaveImageEffect.FAILED_STORAGE ->
                    TopicR.string.topic_image_menu_save_failed_storage
                PostImageActionsViewModel.SaveImageEffect.FAILED_TOO_LARGE ->
                    TopicR.string.topic_image_menu_save_failed_too_large
                is PostImageActionsViewModel.ShareImageEffect -> {
                    sharePostImageUrl(context, effect.url, shareFailedFeedback)
                    null
                }
            }
            if (messageRes != null) {
                Toast.makeText(context, messageRes, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

private const val ROUTE_METADATA = "redface.route"

internal fun NavKey.contentKeySuffix(): String {
    if (this !is PrivateMessageEditRoute) return toString()
    // The route redacts every edit identically, and NavEntry.toString() also prints contentKey.
    val digest = MessageDigest.getInstance("SHA-256").digest("$threadId:$page:$numreponse".toByteArray())
    return "PrivateMessageEditRoute:${digest.toHexString()}"
}

/** A deep link replaces one stack. Leaving an authenticated session invalidates all of them. */
internal fun IntArray.afterReset(tab: TopLevelDestination? = null): IntArray =
    IntArray(size) { index -> if (tab == null || tab.ordinal == index) this[index] + 1 else this[index] }

/**
 * #1034 — each tab owns a permanent pair of decorators. Only the active entries reach NavDisplay.
 * The activity's ViewModel store is shared across decorators, so even identical routes need
 * distinct, saveable content keys. A stack version changes on replacement, never on a tab switch.
 */
@Composable
internal fun TabNavDisplay(
    backStacks: Map<TopLevelDestination, NavBackStack<NavKey>>,
    currentDestination: TopLevelDestination,
    stackVersions: IntArray,
    onRootBack: () -> Unit,
    content: @Composable (TopLevelDestination, NavBackStack<NavKey>, NavKey, () -> Boolean) -> Unit,
) {
    val activeStack = backStacks.getValue(currentDestination)
    // #1296 — read live ownership even in an outgoing entry's disposal callback.
    val currentBackStack by rememberUpdatedState(activeStack)
    val currentContent by rememberUpdatedState(content)
    var activeEntries: List<NavEntry<NavKey>> = emptyList()
    for (tab in TopLevelDestination.entries) {
        key(tab.name) {
            val stack = backStacks.getValue(tab)
            val version = stackVersions[tab.ordinal]
            val currentVersion by rememberUpdatedState(version)
            val entries = remember(stack, stack.toList(), version) {
                stack.mapIndexed { index, route ->
                    NavEntry<NavKey>(
                        key = route,
                        contentKey = "${tab.name}:$version:$index:${route.contentKeySuffix()}",
                        metadata = mapOf(ROUTE_METADATA to route),
                    ) {
                        // Resolve the provider at render time. An unchanged stack must still see
                        // the latest account, tab arrival, submit handoffs and other host state.
                        currentContent(tab, stack, route) {
                            currentBackStack === stack && currentVersion == version &&
                                stack.lastIndex == index && stack.lastOrNull() == route
                        }
                    }
                }
            }
            val decorated = rememberDecoratedNavEntries(
                entries = entries,
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
            )
            if (tab == currentDestination) activeEntries = decorated
        }
    }

    // Still let the decorators observe the pop if clear() and add(root) span two frames.
    if (activeEntries.isEmpty()) return
    NavDisplay(
        entries = activeEntries,
        sceneStrategies = listOf(SinglePaneSceneStrategy()),
        onBack = {
            if (activeStack.size > 1) activeStack.removeAt(activeStack.lastIndex) else onRootBack()
        },
        transitionSpec = { navForwardTransform(initialState, targetState) },
        popTransitionSpec = { navBackTransform(initialState, targetState) },
        predictivePopTransitionSpec = { navBackTransform(initialState, targetState) },
    )
}

@Composable
@Suppress("CyclomaticComplexMethod", "LongParameterList") // One entry per top-level route + per-screen
// navigation callbacks ; splitting the host would just push the same `when` shape one level deeper
// without reducing complexity. Param count: each nav-state bundle has a distinct owner/call-site.
private fun RedfaceNavHost(
    backStacks: Map<TopLevelDestination, NavBackStack<NavKey>>,
    currentDestination: TopLevelDestination,
    tabArrival: Long,
    stackVersions: IntArray,
    uriHandlerForTab: (TopLevelDestination) -> UriHandler,
    // #667 — called when back is pressed at the active tab's root (size == 1). Defensive: in the current
    // nav3 NavDisplay disables its own back handler at the root, so RedfaceApp's parent BackHandler
    // fires instead; this keeps the behaviour correct if a future nav3 invokes onBack at the root.
    onRootBack: () -> Unit,
    tabAccountMenu: @Composable (NavBackStack<NavKey>) -> Unit,
    isAuthenticated: Boolean,
    flagsTabArrivalPending: Boolean,
    onFlagsTabArrivalConsumed: () -> Unit,
    // #603 PR6 — increments on each Drapeaux-tab re-tap; FlagsRoute opens its quick-config sheet on change.
    flagsQuickConfigRequest: Int,
    // #603 bug fix — FlagsRoute calls this once it has handled a request, resetting the counter to 0 so a
    // re-mount under the back stack does not re-open the sheet with a stale value (Codex review).
    onFlagsQuickConfigConsumed: () -> Unit,
    // #1301 — bounded acknowledgement owed to the flags list when an editor opened there submits.
    flagsSubmitAckNavState: FlagsSubmitAckNavState,
    onCheckReportMessages: () -> Unit,
    privateMessageNavState: PrivateMessageNavState,
    // #1040 lot 6 — successful reply handoff to the retained conversation ViewModel.
    privateMessageSubmitNavState: PrivateMessageSubmitNavState,
    // Bug fix (build 89) — per-topic title cache threaded down from RedfaceApp (where the `var`
    // lives so it survives entry recreation — reopening a topic; in-topic page changes stopped
    // recreating the entry with #895 étape 4). Bundled to keep the param count in check.
    topicTitleNavState: TopicTitleNavState,
    // #307 — per-page scroll-anchor cache, same hoisting rationale as topicTitleNavState.
    topicScrollNavState: TopicScrollNavState,
    // #895 étape 4 (PR 2) — post-submit handoff (editor → retained topic ViewModel), same rationale.
    topicSubmitNavState: TopicSubmitNavState,
    // #291 — multi-quote basket, same hoisting rationale (survives the editor round-trip and
    // topic re-entry).
    multiQuoteNavState: MultiQuoteNavState,
    // #465 — per-topic poll-expansion cache, same hoisting rationale (survives topic re-entry).
    topicPollNavState: TopicPollNavState,
    // #518 follow-up — immersive nav-bar reveal: the topic reports scroll facts up through this bundle.
    immersiveNavBarNavState: ImmersiveNavBarNavState,
    onOpenProfile: (TopLevelDestination, Int, String, String?) -> Unit,
) {
    TabNavDisplay(backStacks, currentDestination, stackVersions, onRootBack) { tab, backStack, navKey, isCurrentRoute ->
        val accountMenu: @Composable () -> Unit = { tabAccountMenu(backStack) }
        val uriHandler = remember(tab, uriHandlerForTab) { uriHandlerForTab(tab) }
        val openImageViewer: (ImageViewerRequest) -> Unit = { request ->
            backStack.add(
                ImageViewerRoute(
                    sourceUrl = request.sourceUrl,
                    previewUrl = request.previewUrl,
                    externalUrl = request.externalUrl,
                    description = request.description,
                    diskCache = request.diskCache,
                ),
            )
        }
        val provider = entryProvider<NavKey> {
            entry<ImageViewerRoute> { route ->
                val imageActionsViewModel: PostImageActionsViewModel = hiltViewModel()
                ImageViewerSaveEffectHost(imageActionsViewModel)
                ImageViewerScreen(
                    request = ImageViewerRequest(
                        sourceUrl = route.sourceUrl,
                        previewUrl = route.previewUrl,
                        externalUrl = route.externalUrl,
                        description = route.description,
                        diskCache = route.diskCache,
                    ),
                    onClose = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    onSave = imageActionsViewModel::saveImage,
                )
            }
            entry<FlagsListRoute> {
                FlagsRoute(
                    isCurrentRoute = isCurrentRoute(),
                    fromTabSwitch = flagsTabArrivalPending,
                    onTabSwitchConsumed = onFlagsTabArrivalConsumed,
                    onOpenFlag = { flag, page, resumeReading ->
                        // #762 — seed the title cache from the row so the topic's top bar shows
                        // the real title during the very first load (the cache was otherwise only
                        // fed by onTitleLoaded AFTER a page parse, i.e. from the second page on).
                        topicTitleNavState.onTitleLoaded(flag.cat, flag.topicId, flag.title)
                        backStack.add(flagTopicRoute(flag, page, resumeReading))
                    },
                    // #15 — long-press sheet « Poster un message » : open the reply editor. HFR appends
                    // the reply at the END of the topic, so open on the last page (Codex), not the
                    // last-read page. subcat carries the flag's sub-forum for the POST target.
                    onReplyFlag = { flag ->
                        backStack.add(
                            PostEditorRoute(
                                mode = PostEditorMode.Reply,
                                cat = flag.cat,
                                topicId = flag.topicId,
                                page = flag.totalPages.coerceAtLeast(1),
                                subcat = flag.subcat,
                            ),
                        )
                    },
                    onLoginRequested = {
                        backStack.add(LoginRoute)
                    },
                    // #414 — category band tap: push the listing INSIDE the Flags tab so back
                    // returns to the flags list (less surprising than switching to the Forum tab).
                    onOpenCategory = { catId ->
                        backStack.add(CategoryRoute(cat = catId, subcat = null, page = 1))
                    },
                    // #6 — DT (MultiMP) row tap: open the existing PrivateMessageThread route inside
                    // the Flags tab. DT rows are always multi-recipient, so record the hint (the
                    // route itself stays opaque, like the Messages tab does, cf. onOpenThread).
                    onOpenMultiMp = { threadId, page, wasUnread, openedAt ->
                        privateMessageNavState.onThreadOpenedAsMulti(threadId)
                        // Badge fix — record the unread-on-open state so the badge decrements on
                        // first read, exactly like the Messages tab's onOpenThread. Without this the
                        // DT path never fed `unreadOnOpenThreadIds`, so shouldDecrementUnreadBadge
                        // was always false for a DT-opened conversation and the MP badge stayed high.
                        if (wasUnread) {
                            privateMessageNavState.onThreadOpenedUnread(threadId)
                        }
                        openedAt?.let { privateMessageNavState.onThreadOpenedAt(threadId, it) }
                        backStack.add(PrivateMessageThreadRoute(threadId = threadId, page = page))
                    },
                    quickConfigRequest = flagsQuickConfigRequest,
                    onQuickConfigConsumed = onFlagsQuickConfigConsumed,
                    // #1301 — « Poster un message » sends from here; the list is what the editor pop
                    // reveals, so it is the screen that owes the reader the confirmation.
                    submitAcknowledgement = flagsSubmitAckNavState.request,
                    submitOperation = flagsSubmitAckNavState.operation,
                    onSubmitAcknowledged = flagsSubmitAckNavState.onConsumed,
                    topBarActions = accountMenu,
                )
            }
            entry<DiagnosticsRoute> {
                fr.forumhfr.redface2.feature.flags.DiagnosticsScreen(
                    versionName = BuildConfig.VERSION_NAME,
                    versionCode = BuildConfig.VERSION_CODE,
                    channel = BuildConfig.FLAVOR,
                    onClose = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                )
            }
            entry<LoginRoute> {
                LoginScreen(
                    onAuthenticated = {
                        finishLogin(backStack)
                    },
                    onCancel = {
                        finishLogin(backStack)
                    },
                )
            }
            entry<ForumRoute> {
                ForumScreen(
                    isCurrentRoute = isCurrentRoute,
                    onOpenCategory = { category ->
                        backStack.add(CategoryRoute(cat = category.id, subcat = null, page = 1))
                    },
                    topBarActions = accountMenu,
                )
            }
            entry<SearchRoute> {
                SearchScreen(
                    onOpenTopic = { cat, post, page, scrollTo ->
                        // #277 — the callback receives the FINAL values : `page` was resolved
                        // by SearchViewModel through HFR's server-side redirect when the row
                        // carried a matched numreponse (the search href always says page=1).
                        backStack.add(
                            TopicRoute(
                                cat = cat,
                                post = post,
                                page = page,
                                scrollTo = scrollTo,
                            ),
                        )
                    },
                    topBarActions = accountMenu,
                )
            }
            entry<SearchUserPostsRoute> { route ->
                // Profile « Derniers messages » : same screen as the search tab, but
                // pushed onto the current tab's stack with the author pre-filled and the
                // search fired at construction. `onBack` gives the pushed entry its back
                // affordance (the tab root never sets it).
                SearchScreen(
                    onOpenTopic = { cat, post, page, scrollTo ->
                        backStack.add(
                            TopicRoute(
                                cat = cat,
                                post = post,
                                page = page,
                                scrollTo = scrollTo,
                            ),
                        )
                    },
                    initialPseudo = route.pseudo,
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                )
            }
            entry<MessagesRoute> {
                MessagesScreen(
                    isCurrentRoute = isCurrentRoute,
                    readThreadIds = privateMessageNavState.readThreadIds,
                    onOpenThread = { threadId, isMultiRecipient, openAtPage, wasUnread, openedAtDate ->
                        // Record the multi-recipient hint in memory only; the route stays opaque.
                        if (isMultiRecipient) {
                            privateMessageNavState.onThreadOpenedAsMulti(threadId)
                        }
                        // #453 (Codex review) — remember the unread-on-open state so the badge only
                        // decrements for a conversation that actually had something unread.
                        if (wasUnread) {
                            privateMessageNavState.onThreadOpenedUnread(threadId)
                        }
                        // #531 — capture the conversation date seen now, so the read mark recorded on
                        // load can later be reconciled against a strictly-newer server date.
                        privateMessageNavState.onThreadOpenedAt(threadId, openedAtDate)
                        backStack.add(
                            PrivateMessageThreadRoute(
                                threadId = threadId,
                                // #430 — web parity: open on the conversation's last page (the
                                // inbox "Pages" link), not page 1. The ViewModel may still land
                                // further via the locally saved reading position.
                                page = openAtPage,
                            ),
                        )
                    },
                    onReconcileReadMarks = privateMessageNavState.onReconcileReadMarks,
                    onComposeNew = { backStack.add(PrivateMessageComposeRoute()) },
                    sentSignal = privateMessageNavState.sentSignal,
                    tabArrival = tabArrival,
                    topBarActions = accountMenu,
                )
            }
            entry<PrivateMessageComposeRoute> { route ->
                PrivateMessageComposeScreen(
                    onOpenEditorSettings = { openEditorSettings(backStack) },
                    initialRecipient = route.prefilledRecipient,
                    onSubmitSucceeded = {
                        // Pop the composer, then bump the sent signal so the MP list refreshes —
                        // the created thread id is unknown (the bddpost success response of a new
                        // conversation is not topic-shaped), so there is no thread to land on.
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                        privateMessageNavState.onConversationSent()
                    },
                    // #803 pattern (state-hygiene audit 2026-07-05) — invoked only on
                    // CloseCommitted, after the ViewModel flushed the private draft. The screen
                    // routes the system back AND the header arrow through the ViewModel first.
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                )
            }
            entry<PrivateMessageThreadRoute> { route ->
                val privateMessageQuoteScope = QuoteScope.PrivateMessage(route.threadId)
                val basket = multiQuoteNavState.basket?.takeIf { it.matches(privateMessageQuoteScope) }
                PrivateMessageThreadScreen(
                    isCurrentRoute = isCurrentRoute,
                    request = PrivateMessageThreadRequest(
                        threadId = route.threadId,
                        page = route.page,
                    ),
                    isMultiRecipientHint = route.threadId in privateMessageNavState.multiRecipientThreadIds,
                    onLoaded = {
                        privateMessageNavState.onThreadLoaded(route.threadId)
                    },
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    pendingSubmitResult = privateMessageSubmitNavState.pending
                        ?.takeIf { pending ->
                            isCurrentRoute() && pending.matches(privateMessageSubmitNavState.account, route.threadId)
                        }
                        ?.result,
                    onSubmitResultConsumed = { result ->
                        privateMessageSubmitNavState.onConsumed(result.eventId)
                    },
                    onEdit = { threadId, page, numreponse ->
                        backStack.add(PrivateMessageEditRoute(threadId, page, numreponse))
                    },
                    onReply = { threadId, page ->
                        backStack.add(PrivateMessageReplyRoute(threadId = threadId, page = page))
                    },
                    onQuote = { threadId, page, _ ->
                        backStack.add(
                            PrivateMessageReplyRoute(
                                threadId = threadId,
                                page = page,
                            ),
                        )
                    },
                    multiQuoteSelections = basket?.selections.orEmpty(),
                    appliedBlockedAuthors = basket?.appliedBlockedAuthors.orEmpty(),
                    onToggleMultiQuote = { selection, blockedAuthors ->
                        multiQuoteNavState.onTogglePrivateMessage(privateMessageQuoteScope, selection, blockedAuthors)
                    },
                    onMultiQuote = { threadId, page ->
                        backStack.add(PrivateMessageReplyRoute(threadId = threadId, page = page,
                            consumesQuoteBasket = true))
                    },
                    onClearMultiQuote = multiQuoteNavState.onClear,
                    onPruneMultiQuotes = { numreponses, blockedAuthors ->
                        multiQuoteNavState.onPrunePrivateMessage(privateMessageQuoteScope, numreponses, blockedAuthors)
                    },
                    // #618 — owner-only « Gérer les destinataires » entry from the Participants sheet:
                    // open the reply composer with its recipient-manager sheet auto-opened.
                    onManageRecipients = { threadId, page ->
                        backStack.add(
                            PrivateMessageReplyRoute(
                                threadId = threadId,
                                page = page,
                                openRecipientManager = true,
                            ),
                        )
                    },
                    // #1042 — same app-level profile sheet as the topic (#208): tapping a message's
                    // avatar/pseudo opens ProfilePreviewSheet as an overlay on the current tab.
                    onOpenProfile = { id, pseudo, avatar -> onOpenProfile(tab, id, pseudo, avatar) },
                    onOpenImageViewer = openImageViewer,
                    topBarActions = accountMenu,
                )
            }
            entry<PrivateMessageEditRoute> { route ->
                val submitAccount = rememberSubmitAccount(privateMessageSubmitNavState.account)
                PostEditorScreen(
                    request = PostEditorRequest(
                        mode = PostEditorMode.Edit,
                        target = PostEditorTarget.PrivateMessage(route.threadId),
                        cat = null, topicId = null, subcat = null,
                        page = route.page, numreponse = route.numreponse,
                    ),
                    onOpenEditorSettings = { openEditorSettings(backStack) },
                    onClose = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                    onSubmitSucceeded = { _, _, _, _ ->
                        val below = backStack.getOrNull(backStack.lastIndex - 1)
                        if (isPrivateMessageThreadEntryFor(below, route.threadId)) {
                            // Edit the originating page in place, regardless of HFR's redirect page.
                            privateMessageSubmitNavState.onPublish(
                                route.threadId, route.page, PostSubmitOperation.Edit, submitAccount,
                            )
                        }
                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                    },
                )
            }
            entry<PrivateMessageReplyRoute> { route ->
                val submitAccount = rememberSubmitAccount(privateMessageSubmitNavState.account)
                PrivateMessageReplyScreen(
                    onOpenEditorSettings = { openEditorSettings(backStack) },
                    request = PrivateMessageReplyRequest(
                        threadId = route.threadId,
                        page = route.page,
                        openRecipientManager = route.openRecipientManager,
                    ),
                    onSubmitSucceeded = { threadId, page ->
                        // #1040 lot 6 — arm the opaque result BEFORE popping, and only when the
                        // entry directly below is this conversation. The revealed entry therefore
                        // retains its ViewModel/anchor map and force-refetches exactly once.
                        val below = backStack.getOrNull(backStack.lastIndex - 1)
                        if (isPrivateMessageThreadEntryFor(below, threadId)) {
                            privateMessageSubmitNavState.onPublish(
                                threadId, page, PostSubmitOperation.Publish, submitAccount,
                            )
                        }
                        // One guarded pop only: the conversation route/key and its ViewModel stay.
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    // ED-88 (#1616) — « Citer N » clears the current basket once a durable
                    // delivery covers all of its selections.
                    onQuotesDelivered = { delivery ->
                        if (multiQuoteNavState.basket.isConsumedBy(delivery, route.consumesQuoteBasket)) {
                            multiQuoteNavState.onClear()
                        }
                    },
                    // #803 pattern (state-hygiene audit 2026-07-05) — invoked only on
                    // CloseCommitted, after the ViewModel flushed the private draft. The screen
                    // routes the system back AND the header arrow through the ViewModel first.
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                )
            }
            entry<SettingsRoute> {
                SettingsScreen(
                    onOpenProxy = { backStack.add(SettingsProxyRoute) },
                    onOpenMaintenance = { backStack.add(SettingsMaintenanceRoute) },
                    onOpenDisplay = { backStack.add(SettingsDisplayRoute) },
                    onOpenAppIcon = { backStack.add(SettingsAppIconRoute) },
                    onOpenColors = { backStack.add(SettingsColorsRoute) },
                    onOpenDiagnostics = { backStack.add(DiagnosticsRoute) },
                    debugOverlayAvailable = BuildConfig.FLAVOR == DEV_CHANNEL,
                    onOpenFlagsView = { backStack.add(SettingsFlagsViewRoute) },
                    flagsViewSearchTerms = flagsViewSettingsSearchTerms(),
                    onOpenImages = { backStack.add(SettingsImagesRoute) },
                    onOpenAccountAbout = { backStack.add(SettingsAccountAboutRoute) },
                    onOpenSanctions = { backStack.add(SanctionsRoute) },
                    isAuthenticated = isAuthenticated,
                    onOpenBlacklist = { backStack.add(SettingsBlacklistRoute) },
                    // #494 v2 — catégories sans sous-page dédiée → détail générique.
                    onOpenCategory = { categoryId -> backStack.add(SettingsCategoryRoute(categoryId)) },
                    topBarActions = accountMenu,
                )
            }
            entry<SettingsCategoryRoute> { key ->
                SettingsCategoryDetailScreen(
                    categoryId = key.categoryId,
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    onOpenProxy = { backStack.add(SettingsProxyRoute) },
                    onOpenMaintenance = { backStack.add(SettingsMaintenanceRoute) },
                    onOpenDisplay = { backStack.add(SettingsDisplayRoute) },
                    onOpenAppIcon = { backStack.add(SettingsAppIconRoute) },
                    onOpenColors = { backStack.add(SettingsColorsRoute) },
                    onOpenDiagnostics = { backStack.add(DiagnosticsRoute) },
                    onOpenFlagsView = { backStack.add(SettingsFlagsViewRoute) },
                    onOpenImages = { backStack.add(SettingsImagesRoute) },
                    onOpenAccountAbout = { backStack.add(SettingsAccountAboutRoute) },
                    onOpenSanctions = { backStack.add(SanctionsRoute) },
                    isAuthenticated = isAuthenticated,
                    onOpenBlacklist = { backStack.add(SettingsBlacklistRoute) },
                    topBarActions = accountMenu,
                )
            }
            entry<SettingsBlacklistRoute> {
                SettingsBlacklistScreen(
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    topBarActions = accountMenu,
                )
            }
            entry<SettingsProxyRoute> {
                SettingsProxyScreen(
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    topBarActions = accountMenu,
                )
            }
            entry<NetworkStatsRoute> {
                NetworkStatsScreen(
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                )
            }
            entry<SettingsMaintenanceRoute> {
                SettingsMaintenanceScreen(
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    onOpenDiagnostics = { backStack.add(DiagnosticsRoute) },
                    onOpenNetworkStats = { backStack.add(NetworkStatsRoute) },
                    onOpenMpStorageInspector = { backStack.add(MpStorageInspectorRoute) },
                    // #445 — expose the debug bounds overlay toggle on the dev channel only.
                    debugOverlayAvailable = BuildConfig.FLAVOR == DEV_CHANNEL,
                    topBarActions = accountMenu,
                )
            }
            entry<SettingsDisplayRoute> {
                SettingsDisplayScreen(
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    onOpenColors = { backStack.add(SettingsColorsRoute) },
                    onOpenAppIcon = { backStack.add(SettingsAppIconRoute) },
                    topBarActions = accountMenu,
                )
            }
            entry<SettingsFlagsViewRoute> {
                FlagsViewSettingsScreen(
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    topBarActions = accountMenu,
                )
            }
            entry<SettingsAppIconRoute> {
                SettingsAppIconEntry(
                    onBack = {
                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                    },
                    topBarActions = accountMenu,
                )
            }
            entry<SettingsColorsRoute> {
                SettingsColorsScreen(
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    topBarActions = accountMenu,
                )
            }
            entry<SettingsImagesRoute> {
                SettingsImagesScreen(
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    onOpenMyImages = { backStack.add(MyImagesRoute) },
                    topBarActions = accountMenu,
                )
            }
            entry<ReportContentRoute> {
                ReportContentEntry(
                    backStack = backStack,
                    onCheckMessages = onCheckReportMessages,
                    onConversationSent = privateMessageNavState.onConversationSent,
                )
            }
            entry<SettingsAccountAboutRoute> {
                SettingsAccountAboutScreen(
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    versionName = BuildConfig.VERSION_NAME,
                    versionCode = BuildConfig.VERSION_CODE,
                    onOpenDiagnostics = { backStack.add(DiagnosticsRoute) },
                    onReportContent = { openReportFromSettings(backStack) },
                    onOpenSanctions = { backStack.add(SanctionsRoute) },
                    isAuthenticated = isAuthenticated,
                    topBarActions = accountMenu,
                )
            }
            entry<SanctionsRoute> {
                SanctionsScreen(
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    topBarActions = accountMenu,
                )
            }
            entry<MyImagesRoute> {
                MyImagesScreen(
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    topBarActions = accountMenu,
                )
            }
            entry<MpStorageInspectorRoute> {
                fr.forumhfr.redface2.feature.settings.MpStorageInspectorScreen(
                    onClose = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                )
            }
            entry<CategoryRoute> { route ->
                ForumCategoryScreen(
                    tabArrival = tabArrival,
                    isCurrentRoute = isCurrentRoute,
                    request = CategoryRequest(
                        cat = route.cat,
                        initialSubcat = route.subcat,
                        initialPage = route.page,
                        // #206 workaround — forwards the freshly-created topic title so the
                        // listing highlights its row by exact-title match. Null on every
                        // normal nav path → no highlight.
                        highlightTitle = route.highlightTitle,
                    ),
                    onOpenTopic = { topic ->
                        // #762 — same seeding as onOpenFlag: the listing row already knows the
                        // title, show it in the top bar from the first frame of the load.
                        topicTitleNavState.onTitleLoaded(topic.cat, topic.topicId, topic.title)
                        backStack.add(
                            TopicRoute(
                                cat = topic.cat,
                                post = topic.topicId,
                                page = topic.lastReadPage ?: 1,
                                // Compose Navigation 3 caps `scrollTo` at Int while
                                // `numreponse` is stored Long? to absorb a future
                                // overflow without breaking deserialisation.
                                // Production HFR values fit in Int (~10M); narrow
                                // defensively and drop the anchor when out of range.
                                scrollTo = topic.lastPostReadId
                                    ?.takeIf { it in 1L..Int.MAX_VALUE.toLong() }
                                    ?.toInt(),
                            ),
                        )
                    },
                    onCreateTopic = { cat, subcat ->
                        // Phase 2E (#149) — push the topic form in `New` mode.
                        // `subcat` here is the chip d'arrivée (nullable on the
                        // « Toutes » view) ; the user picks the final
                        // sub-category in the composer's dropdown.
                        backStack.add(
                            TopicFormRoute(
                                mode = TopicFormMode.New,
                                cat = cat,
                                subcat = subcat,
                            ),
                        )
                    },
                )
            }
            entry<ProfileFullRoute> { route ->
                // Phase 2 finish (#208) — full profile page.
                // ProfileViewModel uses @AssistedInject (not SavedStateHandle) to receive
                // userId/pseudo/avatarUrl. With Compose Navigation 3 + Hilt, the ViewModel is
                // created fresh per nav entry (scoped to the entry's ViewModelStore by
                // `rememberViewModelStoreNavEntryDecorator`). Arguments are passed via the
                // assisted-inject factory: `hiltViewModel(creationCallback = { it.create(...) })`.
                // This is a separate ViewModel instance from the one created in ProfilePreviewSheet
                // — see ProfileFullRoute KDoc for the MVP trade-off explanation.
                ProfileRoute(
                    userId = route.userId,
                    pseudoHint = route.pseudo,
                    avatarUrlHint = route.avatarUrl,
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    onShowUserPosts = { pseudo ->
                        backStack.add(SearchUserPostsRoute(pseudo = pseudo))
                    },
                )
            }
            entry<TopicRoute> { route ->
                val topicQuoteScope = QuoteScope.Topic(cat = route.cat, topicId = route.post)
                // #895 étape 4 (PR 2) — the route is FROZEN at entry : every in-topic page change,
                // quote jump, jump return and post-submit landing now lives inside the retained
                // TopicViewModel (single nav entry, single LazyListState — no more per-page entry
                // swap). The route's page/scrollTo describe the ENTRY intention only.
                // #307 — resolve what the initial ENTRY scroll should do. Strict priority (route
                // scrollTo > saved anchor > top) lives in the pure resolver; only a RestoreSaved
                // outcome hands the screen an anchor to apply — FollowScrollTo resolves to null so
                // the ScrollToPost effect keeps sole ownership of its landing.
                val scrollRestoration = resolveTopicScrollRestoration(
                    scrollTo = route.scrollTo,
                    savedAnchor = topicScrollNavState
                        .anchors[TopicScrollKey(route.cat, route.post, route.page)],
                )
                TopicScreen(
                    isCurrentRoute = isCurrentRoute,
                    request = TopicRequest(
                        cat = route.cat,
                        post = route.post,
                        page = route.page,
                        scrollTo = route.scrollTo,
                        forceRefresh = route.forceRefresh,
                        titleHint = topicTitleNavState.titles[TopicTitleKey(route.cat, route.post)],
                        resolveScrollToPage = route.resolveScrollToPage,
                        moderationAlertFor = route.moderationAlertFor,
                        resumeFlagReading = route.resumeFlagReading,
                    ),
                    onTitleLoaded = { title ->
                        topicTitleNavState.onTitleLoaded(route.cat, route.post, title)
                    },
                    restoreScrollAnchor =
                        (scrollRestoration as? TopicScrollRestoration.RestoreSaved)?.anchor,
                    onScrollAnchorSaved = { page, anchor ->
                        topicScrollNavState.onAnchorSaved(route.cat, route.post, page, anchor)
                    },
                    // #895 étape 4 (PR 2) — the pending submit outcome for THIS topic, if any ;
                    // the screen forwards it to the retained ViewModel and acknowledges.
                    pendingSubmitResult = topicSubmitNavState.pending
                        ?.takeIf { isCurrentRoute() && it.matches(route.cat, route.post) }
                        ?.result,
                    onSubmitResultConsumed = topicSubmitNavState.onConsumed,
                    onOpenProfile = { id, pseudo, avatar -> onOpenProfile(tab, id, pseudo, avatar) },
                    onOpenImageViewer = openImageViewer,
                    // #792 — « Envoyer un MP » from a post's menu : the NEW-conversation composer
                    // opens with the post's author prefilled (the route arg was designed for this).
                    onSendPrivateMessage = { author ->
                        backStack.add(PrivateMessageComposeRoute(prefilledRecipient = author))
                    },
                    // #843 — onReply is a COLD full-editor open (FAB under FULL_EDITOR, « Citer »
                    // routed to the editor, #823 long-press): no sheet is in flight, so
                    // resumeSharedDraft = false and an existing #405 draft is SURFACED via the
                    // restore banner (Restaurer / Ignorer) instead of being silently re-applied. The
                    // armed quote cards still travel as FULL previews through the in-memory handoff
                    // (lot 3) — cards are independent of the text draft. The genuine sheet escalation
                    // uses onEscalateToFullEditor below.
                    onReply = { subcat, page, quotes ->
                        // #868-#870 — « Citer » simple / #823 long-press / plain reply : these
                        // quotes never came from the basket, a submit must not empty it.
                        // Inline launches carry no coordinates: TopicViewModel awaited their Room write.
                        multiQuoteNavState.onEditorQuotesHandoff(
                            quotes.takeIf { it.isNotEmpty() }?.let {
                                EditorQuotesHandoff(
                                    scope = topicQuoteScope,
                                    quotes = it,
                                    consumesBasket = false,
                                )
                            },
                        )
                        backStack.add(
                            PostEditorRoute(
                                mode = PostEditorMode.Reply,
                                cat = route.cat,
                                topicId = route.post,
                                page = page,
                                subcat = subcat,
                                resumeSharedDraft = false,
                            ),
                        )
                    },
                    // #843/#790 — the quick-reply sheet's ESCALATION only: the sheet just persisted
                    // the shared #405 row, so the editor auto-applies it (resumeSharedDraft = true,
                    // same composition act). The sheet requires a decision on its restore offer
                    // before escalation, so the shared row contains the decided body.
                    onEscalateToFullEditor = { subcat, page, quotes, consumesBasket, consumesInlineBasket ->
                        // #1553: pending inline coordinates stay in the shared durable row. This
                        // handoff contains cards only, even after a failed quote GET in the sheet.
                        // #868-#870 — the escalated editor inherits the sheet session's basket
                        // consumption : a « Citer N » sheet escalated to full screen still empties
                        // the basket on ITS successful submit, and only then. The handoff is built
                        // UNCONDITIONALLY (gate Sol r1) : a « Citer N » sheet whose cards were all
                        // removed before escalating still consumes the basket — the flag follows
                        // the OPEN PATH, never the quote count.
                        multiQuoteNavState.onEditorQuotesHandoff(
                            EditorQuotesHandoff(
                                scope = topicQuoteScope,
                                quotes = quotes,
                                consumesBasket = consumesBasket,
                                consumesInlineBasket = consumesInlineBasket,
                            ),
                        )
                        backStack.add(
                            PostEditorRoute(
                                mode = PostEditorMode.Reply,
                                cat = route.cat,
                                topicId = route.post,
                                page = page,
                                subcat = subcat,
                                resumeSharedDraft = true,
                            ),
                        )
                    },
                    // #291 / #604 lot 3 — selection of THIS topic's basket as full previews
                    // (another topic's selection must never leak into the menu checkmarks or
                    // the « Citer N » FAB) ; under the full-screen threshold the screen pre-arms
                    // the sheet's cards from them and consumes only that target's current basket.
                    multiQuoteSelections = multiQuoteNavState.basket
                        ?.takeIf { it.matches(topicQuoteScope) }
                        ?.selections
                        .orEmpty(),
                    onToggleMultiQuote = { selection ->
                        multiQuoteNavState.onToggle(topicQuoteScope, selection)
                    },
                    // #436 — « Tout vider » : a long press on the « Citer N » FAB empties the
                    // whole hoisted basket (same reset path as the post-editor launch / logout).
                    onClearMultiQuote = multiQuoteNavState.onClear,
                    onQuickReplyBasketConsumed = { cat, topicId ->
                        multiQuoteNavState.onConsume(QuoteScope.Topic(cat, topicId))
                    },
                    // #465/#1170 — the topic's saved manual poll choice (null = follow the
                    // automatic poll policy), and the callback recording a tap on the card. Hoisted to
                    // :app so it survives leaving and reopening the topic (pre-#895 étape 4:
                    // the per-page TopicRoute swap), keyed by (cat, post).
                    pollManualExpanded = topicPollNavState.expansions[
                        TopicPollKey(route.cat, route.post),
                    ],
                    onPollExpansionChanged = { expanded ->
                        topicPollNavState.onExpansionChanged(route.cat, route.post, expanded)
                    },
                    onMultiQuote = { subcat, page, selection ->
                        // #291 / #604 lot 3 — quote flavour of reply : the basket's previews are
                        // handed to the editor (cards, mockup P3) through the in-memory handoff.
                        // #868/#869 — the basket is NOT cleared on launch : the selection stays
                        // armed until this basket-consuming session (consumesBasket = true below)
                        // proves it took it — the durable delivery of its citations (ED-88, #1616),
                        // its SUBMIT SUCCESS at the latest. « Tout vider » (#436) stays the manual
                        // reset.
                        // #843 — « Citer N » (3+) is a COLD full-editor open, not a sheet escalation:
                        // resumeSharedDraft = false, so an existing text draft is offered via the
                        // restore banner (cards are independent of it), instead of the silent append
                        // the escalation flag used to force here (pre-#843 Codex fork 4).
                        // Inline coordinates are already durable; selection contains only transient cards.
                        multiQuoteNavState.onEditorQuotesHandoff(
                            EditorQuotesHandoff(
                                scope = topicQuoteScope,
                                quotes = selection,
                                consumesBasket = true,
                            ),
                        )
                        backStack.add(
                            PostEditorRoute(
                                mode = PostEditorMode.Reply,
                                cat = route.cat,
                                topicId = route.post,
                                page = page,
                                subcat = subcat,
                                resumeSharedDraft = false,
                            ),
                        )
                    },
                    onEdit = { subcat, page, numreponse ->
                        // Phase 2D (#147) — `PostEditorMode.Edit` triggers the
                        // `bdd.php` flow inside the editor. `numreponse` identifies
                        // the post being rewritten ; HFR's edit form prefills the
                        // existing BBCode in `<textarea name=content_form>`.
                        backStack.add(
                            PostEditorRoute(
                                mode = PostEditorMode.Edit,
                                cat = route.cat,
                                topicId = route.post,
                                numreponse = numreponse,
                                page = page,
                                subcat = subcat,
                            ),
                        )
                    },
                    onEditFirstPost = { subcat, page, numreponse ->
                        // Phase 2D (#148) — topic-level form for first-post
                        // editing. `numreponse` here is the FIRST post of the
                        // topic, not the topic id ; `topicId` (route.post) stays
                        // separate. The `TopicFormScreen` reads the request and
                        // routes through `TopicFormRepository` rather than
                        // `EditPostRepository`.
                        backStack.add(
                            TopicFormRoute(
                                mode = TopicFormMode.EditFirstPost,
                                cat = route.cat,
                                subcat = subcat,
                                topicId = route.post,
                                page = page,
                                numreponse = numreponse,
                            ),
                        )
                    },
                    onBack = {
                        // #285 — explicit back affordance in the topic top bar. Pop to the screen that
                        // opened the topic (list / flags). Guard size > 1 so we never pop a tab root
                        // (mirrors the global back handling used across the other entries). The #782
                        // quote-jump chain lives (and dies) with the ViewModel — nothing to clear here.
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    // #518 follow-up — report scroll facts so RedfaceApp can reveal the hidden system
                    // nav bar per the chosen mode. `active` is false (no-op) unless immersive + a
                    // scroll-driven mode are on; the screen clears stale facts when inactive.
                    immersiveNavBarRevealActive = immersiveNavBarNavState.active,
                    onImmersiveNavBarScroll = immersiveNavBarNavState.onScrollFacts,
                )
            }
            entry<PostEditorRoute> { route ->
                val submitAccount = rememberSubmitAccount(topicSubmitNavState.account)
                // #604/#1074 — consume the quote handoff ONCE: only selections whose typed scope
                // matches this editor reach the ViewModel
                // through the assisted request (used only at first creation — a recomposition or
                // configuration change reuses the existing VM, so the cleared handoff is moot),
                // and the LaunchedEffect clears the slot so a LATER editor can never resurrect a
                // stale citation set. Process death drops the handoff with the process : the
                // restored editor keeps the #405 text, not the cards (transient by decision).
                // #868-#870 — the handoff is CAPTURED here (remember runs before the clearing
                // effect) : `consumesBasket` must still be known at submit time, long after the
                // slot was nulled. Keyed on the route (gate Sol r1) so two editor routes
                // succeeding each other at the same Compose position can never share a capture.
                // An activity recreation loses the capture together with the hoisted basket
                // itself (both plain remember) — consistent, nothing to clear.
                val editorQuoteScope = route.topicId?.let { QuoteScope.Topic(route.cat, it) }
                val editorQuotesHandoff = remember(route) {
                    multiQuoteNavState.pendingEditorQuotes.forScope(editorQuoteScope)
                }
                LaunchedEffect(Unit) { multiQuoteNavState.onEditorQuotesHandoff(null) }
                PostEditorScreen(
                    onOpenEditorSettings = { openEditorSettings(backStack) },
                    request = PostEditorRequest(
                        mode = route.mode,
                        cat = route.cat,
                        topicId = route.topicId,
                        numreponse = route.numreponse,
                        page = route.page,
                        subcat = route.subcat,
                        initialQuotes = editorQuotesHandoff?.quotes.orEmpty(),
                        resumeSharedDraft = route.resumeSharedDraft,
                    ),
                    // #604 lot 4a — the system back reaches here only AFTER the ViewModel
                    // flushed the draft row (CloseCommitted). Same guarded pop as onBack.
                    onClose = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    onSubmitSucceeded = { targetPage, scrollTo, quotedNumreponses, operation ->
                        // #895 étape 4 (PR 2) — publish the outcome BEFORE the pop, so the revealed
                        // topic entry finds it on first recomposition and hands it to its RETAINED
                        // ViewModel (in-place force refresh + landing, #200/#226 — the historical
                        // route-replace + submitSignal rebuild is gone). `targetPage` is parsed
                        // from HFR's success URL; `scrollTo` is the numreponse from the `#t{N}`
                        // fragment (quote / edit), or null when HFR anchored `#bas` (plain reply →
                        // bottom landing) ; `quotedNumreponses` (#974) lets the engine land on the
                        // cited post instead of the fresh one. Guarded on the entry below actually
                        // being THIS topic — an editor opened from the Flags list (onReplyFlag) pops
                        // back to the list, and a pending outcome armed there would fire on a LATER
                        // unrelated open of the topic.
                        // #1301 — that guarded case is no longer silent : the flags list gets its
                        // own bounded acknowledgement instead (cf. [SubmitHandoff]). The two stay
                        // mutually exclusive, so no outcome is ever armed without an owner.
                        val topicId = route.topicId
                        val below = backStack.getOrNull(backStack.lastIndex - 1)
                        when (submitHandoffFor(below, route.cat, topicId)) {
                            // topicId is non-null by construction of a TopicOutcome ; the `let` is
                            // only what lets the compiler smart-cast it.
                            SubmitHandoff.TopicOutcome -> topicId?.let {
                                topicSubmitNavState.onPublish(
                                    route.cat,
                                    it,
                                    targetPage,
                                    scrollTo,
                                    quotedNumreponses,
                                    operation,
                                    submitAccount,
                                )
                            }
                            SubmitHandoff.FlagsAcknowledgement -> flagsSubmitAckNavState.onPublish(
                                operation, submitAccount,
                            )
                            SubmitHandoff.None -> Unit
                        }
                        // #868/#869 — safety net of ED-88 : the SUCCESSFUL submit of a
                        // basket-consuming session (« Citer N » / its escalation) empties whatever
                        // the durable delivery below left armed (cards) ; a failure, a back or a
                        // « Citer » simple never empty the basket.
                        // Guarded on the basket still being THIS topic's (gate Sol r1) : the one
                        // basket is keyed (cat, post), so if it was re-armed on another topic
                        // while this editor lived, the submit must not wipe that newer selection.
                        if (multiQuoteNavState.basket.isConsumedBy(
                                editorQuoteScope, editorQuotesHandoff?.consumesBasket == true,
                            )
                        ) {
                            multiQuoteNavState.onClear()
                        }
                        // Same guarded pop as the global `onBack` lambda: never collapse below the
                        // tab root.
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    onQuotesDelivered = { delivery ->
                        val basket = multiQuoteNavState.basket?.takeIf { it.scope == editorQuoteScope }
                        if (editorQuotesHandoff?.consumesInlineBasket == true && basket != null &&
                            delivery.covers(basket.scope, basket.selections)
                        ) {
                            multiQuoteNavState.onClear()
                        }
                    },
                )
            }
            entry<TopicFormRoute> { route ->
                val submitAccount = rememberSubmitAccount(topicSubmitNavState.account)
                TopicFormScreen(
                    onOpenEditorSettings = { openEditorSettings(backStack) },
                    request = TopicFormRequest(
                        mode = route.mode,
                        cat = route.cat,
                        subcat = route.subcat,
                        topicId = route.topicId,
                        page = route.page,
                        numreponse = route.numreponse,
                    ),
                    // #803 pattern (state-hygiene audit 2026-07-05) — the system back reaches here
                    // only AFTER the ViewModel flushed the draft row (CloseCommitted). Same guarded
                    // pop as PostEditorRoute.onClose.
                    onClose = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    onSubmitSucceeded = { targetPage, scrollTo, operation ->
                        // Phase 2D (#148) / #895 étape 4 (PR 2) — publish the FP-edit outcome
                        // BEFORE the pop (same handoff as `PostEditorRoute.onSubmitSucceeded`) :
                        // the revealed topic entry hands it to its retained ViewModel, which
                        // force-fetches the target page (#200) and lands on the edited first
                        // post. Guarded on the entry below being THIS topic (route.topicId is
                        // null in New mode, whose success path is onNewTopicCreated below).
                        val topicId = route.topicId
                        val cat = route.cat
                        val below = backStack.getOrNull(backStack.lastIndex - 1)
                        if (cat != null && topicId != null && isTopicEntryFor(below, cat, topicId)) {
                            // An FP edit never cites anything : no #974 quote landing to forward.
                            topicSubmitNavState.onPublish(
                                cat, topicId, targetPage, scrollTo, emptyList(), operation, submitAccount,
                            )
                        }
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    },
                    onNewTopicCreated = { cat, subcat, newTopicId, newNumreponse, subject ->
                        // Phase 2E (#149) / #206. Two paths :
                        //  - Fallback (the real one) : `newTopicId` is null — HFR redirects a
                        //    create to the category listing and never returns the new id (#214).
                        //    Pop the composer and replace it with a [CategoryRoute] pointing at
                        //    the d'arrivée sub-category, carrying `highlightTitle = subject` so
                        //    the listing highlights the freshly-created row by exact-title match
                        //    (« Exact post-création »). The screen-side Toast also tells the user
                        //    the POST went through.
                        //  - Nominal (dead for create, kept for safety) : if HFR ever started
                        //    returning a parsable `sujet_` segment, `newTopicId` would be non-null
                        //    and we'd jump straight to the fresh topic. Never exercised today.
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                        if (newTopicId != null) {
                            backStack.add(
                                TopicRoute(
                                    cat = cat,
                                    post = newTopicId,
                                    page = 1,
                                    // A freshly-created topic has no cache row, so the plain
                                    // cache-aside load fetches live and scrolls to the first
                                    // post (#206) — no force-fetch signal needed (#895 PR 2).
                                    scrollTo = newNumreponse,
                                ),
                            )
                        } else {
                            // Replace the current category entry with one keyed
                            // on the targeted subcat (may differ from the entry
                            // chip when the user picked another sub-category
                            // in the dropdown) so the listing refresh lands on
                            // the right rail, and pass the posted title so the row
                            // created by this POST is highlighted on arrival (#206).
                            val categoryBelow = backStack.lastOrNull() as? CategoryRoute
                            if (categoryBelow != null) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                            backStack.add(
                                CategoryRoute(
                                    cat = cat,
                                    subcat = subcat,
                                    page = 1,
                                    highlightTitle = subject,
                                ),
                            )
                        }
                    },
                )
            }
        }
        CompositionLocalProvider(LocalUriHandler provides uriHandler) {
            provider(navKey).Content()
        }
    }
}

/** Apply a single delivery and return the tab whose entries were replaced, if any. */
internal fun applyDeepLinkResolution(
    intent: Intent,
    context: Context,
    switchTab: (TopLevelDestination) -> Unit,
    backStacks: Map<TopLevelDestination, NavBackStack<NavKey>>,
    flagTopicReturn: FlagTopicReturn,
): TopLevelDestination? {
    if (restoreAppIconRoute(intent, switchTab, backStacks)) return TopLevelDestination.Settings
    return when (val resolution = resolveHfrDeepLink(intent)) {
        is HfrDeepLinkResolution.Route -> {
            val parsed = resolution.parsed
            switchTab(parsed.destination)
            resetStack(
                backStack = backStacks.getValue(parsed.destination),
                root = parsed.destination.rootRoute,
                route = parsed.route,
                flagTopicReturn = flagTopicReturn,
            )
            parsed.destination
        }

        is HfrDeepLinkResolution.BrowserFallback -> {
            openUrlInExternalBrowser(context, resolution.uri)
            null
        }

        HfrDeepLinkResolution.Ignore -> null
    }
}

/** A DT thread or an editor can also be stacked outside Messages. Drop its whole child chain. */
internal fun clearSessionRoutes(backStacks: Map<TopLevelDestination, NavBackStack<NavKey>>) {
    resetMessagesPreservingReport(backStacks.getValue(TopLevelDestination.Messages))
    for (stack in backStacks.values) {
        val firstPrivate = stack.indexOfFirst {
            it is PrivateMessageThreadRoute || it.isEditorRoute() || it == LoginRoute ||
                (it is ImageViewerRoute && !it.diskCache)
        }
        if (firstPrivate > 0) {
            while (stack.size > firstPrivate) stack.removeAt(stack.lastIndex)
        }
    }
}

private fun resetStack(
    backStack: NavBackStack<NavKey>,
    root: RedfaceNavKey,
    route: RedfaceNavKey,
    flagTopicReturn: FlagTopicReturn,
) {
    if (root == FlagsListRoute) flagTopicReturn.onStackReplaced()
    backStack.clear()
    backStack.add(root)
    if (route != root) {
        backStack.add(route)
    }
}

// #679 — pop a tab's back stack down to its root, KEEPING the root entry instance (so its state is not
// lost, unlike [resetStack] which clears and re-adds a fresh root). Removes from the top, the same idiom
// the host uses for a single back-pop ([NavBackStack.removeAt] at lastIndex).
internal fun popFlagsToRoot(backStack: MutableList<NavKey>) {
    while (backStack.size > 1) {
        backStack.removeAt(backStack.lastIndex)
    }
}

/** In-app modo.php links open root information; Android VIEW intents keep their topic-entry flow. */
internal class HfrInAppUriHandler(
    private val context: Context,
    private val openRouteInApp: (ParsedDeepLink) -> Unit,
    private val openModerationAlert: (ModerationAlertLinkTarget) -> Unit,
    private val platformUriHandler: UriHandler,
    private val alwaysAskExternalApp: Boolean,
) : UriHandler {
    override fun openUri(uri: String) {
        val parsedUri = uri.toUri()
        when (val resolution = resolveHfrUri(parsedUri)) {
            is HfrDeepLinkResolution.Route -> openResolvedRoute(resolution.parsed)
            // HFR host but no in-app route: the exclude-Redface launcher avoids the self-deep-link loop.
            is HfrDeepLinkResolution.BrowserFallback -> openExternally(resolution.uri, uri)
            // Non-HFR link: plain platform resolution, so App Links still hand off to native apps
            // (YouTube, GitHub, ...) exactly as before this handler existed (Fable review).
            HfrDeepLinkResolution.Ignore -> platformUriHandler.openUri(uri)
        }
    }

    private fun openResolvedRoute(parsed: ParsedDeepLink) {
        val topic = parsed.route as? TopicRoute
        val alertPost = topic?.moderationAlertFor
        if (topic != null && alertPost != null) {
            openModerationAlert(ModerationAlertLinkTarget(topic.cat, topic.post, alertPost, topic.page))
        } else {
            openRouteInApp(parsed)
        }
    }

    private fun openExternally(uri: Uri, original: String) {
        if (!openUrlInExternalBrowser(context, uri, alwaysAskExternalApp)) {
            platformUriHandler.openUri(original)
        }
    }
}

internal fun openRouteInApp(
    currentDestination: TopLevelDestination,
    parsed: ParsedDeepLink,
    backStacks: Map<TopLevelDestination, NavBackStack<NavKey>>,
    switchTab: (TopLevelDestination) -> Unit,
) {
    val result = inAppRouteBackStackAfterOpen(
        currentDestination = currentDestination,
        parsed = parsed,
        backStackFor = { destination -> backStacks.getValue(destination) },
    )
    switchTab(result.destination)
    applyInAppBackStackUpdate(backStacks.getValue(result.destination), result.backStack)
}

private fun applyInAppBackStackUpdate(backStack: NavBackStack<NavKey>, updated: List<NavKey>) {
    if (updated == backStack) return
    while (backStack.size > updated.size) {
        backStack.removeAt(backStack.lastIndex)
    }
    for (index in backStack.size until updated.size) {
        backStack.add(updated[index])
    }
}

/**
 * #286 — walk the Context chain to the host [Activity] (or null), so an Activity lookup never
 * crashes on a non-Activity / ContextWrapper context. Tail-recursive over [ContextWrapper.baseContext].
 */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

// #494 — paramètres de transition (Claude + Codex). L'interface `MotionScheme` EXISTE en material3 1.4.0,
// mais l'accesseur `MaterialTheme.motionScheme` y est `internal` (échec de compilation constaté, #1388) :
// inutilisable, d'où les easings « emphasized » locaux — à reprendre quand il deviendra public.
// Slide LÉGER (1/4 de largeur) pour ne pas singer le swipe topic.
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
private const val DRILL_MS = 320
private const val DRILL_FADE_IN_MS = 150
private const val DRILL_FADE_OUT_MS = 90
private const val TAB_FADE_IN_MS = 140
private const val TAB_FADE_OUT_MS = 80
private const val SLIDE_DIVISOR = 4
internal const val IMAGE_VIEWER_TRANSITION_MS = 200

/** Shared-axis X, sens AVANT : l'entrant glisse depuis la droite, le sortant part vers la gauche. */
private fun navSharedAxisXForward(): ContentTransform =
    (slideInHorizontally(tween(DRILL_MS, easing = EmphasizedDecelerate)) { it / SLIDE_DIVISOR } +
        fadeIn(tween(DRILL_FADE_IN_MS, delayMillis = 30))) togetherWith
        (slideOutHorizontally(tween(DRILL_MS, easing = EmphasizedAccelerate)) { -it / SLIDE_DIVISOR } +
            fadeOut(tween(DRILL_FADE_OUT_MS)))

/** Shared-axis X, sens ARRIÈRE : l'entrant glisse depuis la gauche, le sortant part vers la droite. */
private fun navSharedAxisXBack(): ContentTransform =
    (slideInHorizontally(tween(DRILL_MS, easing = EmphasizedDecelerate)) { -it / SLIDE_DIVISOR } +
        fadeIn(tween(DRILL_FADE_IN_MS, delayMillis = 30))) togetherWith
        (slideOutHorizontally(tween(DRILL_MS, easing = EmphasizedAccelerate)) { it / SLIDE_DIVISOR } +
            fadeOut(tween(DRILL_FADE_OUT_MS)))

/** Fade-through court entre onglets (contenus sans relation spatiale → pas de slide). */
private fun navTabFadeThrough(): ContentTransform =
    fadeIn(tween(TAB_FADE_IN_MS, delayMillis = 30)) togetherWith fadeOut(tween(TAB_FADE_OUT_MS))

/** Short fullscreen reveal/dismiss, deliberately separate from Nav3's historical long fade. */
private fun navImageViewerTransform(): ContentTransform =
    (fadeIn(tween(IMAGE_VIEWER_TRANSITION_MS)) +
        scaleIn(initialScale = 0.96f, animationSpec = tween(IMAGE_VIEWER_TRANSITION_MS))) togetherWith
        (fadeOut(tween(IMAGE_VIEWER_TRANSITION_MS)) +
            scaleOut(targetScale = 1.02f, animationSpec = tween(IMAGE_VIEWER_TRANSITION_MS)))

/** Pure seam pinned by [NavTransitionTest]: entering or leaving the viewer uses its short reveal. */
internal fun isImageViewerTransition(from: Any?, to: Any?): Boolean =
    from is ImageViewerRoute || to is ImageViewerRoute

private fun Scene<NavKey>.isImageViewerTransitionTo(to: Scene<NavKey>): Boolean =
    isImageViewerTransition(
        entries.lastOrNull()?.metadata?.get(ROUTE_METADATA),
        to.entries.lastOrNull()?.metadata?.get(ROUTE_METADATA),
    )

private fun navBackTransform(from: Scene<NavKey>, to: Scene<NavKey>): ContentTransform =
    if (from.isImageViewerTransitionTo(to)) navImageViewerTransform() else navSharedAxisXBack()

/**
 * Pure : une navigation AVANT est un drill-down (push) — par opposition à un changement d'onglet ou un
 * remplacement de pile — ssi la pile cible est exactement la pile source AVEC une entrée empilée au
 * sommet. On compare les piles ENTIÈRES (par `contentKey`), pas seulement le sommet : deux onglets
 * peuvent partager une même valeur de route (ex. `CategoryRoute(cat=23)` présent dans Drapeaux ET dans
 * Forums), et ne comparer que le dernier `contentKey` ferait passer un changement d'onglet pour un push
 * (slide au lieu de fade-through). On ne peut PAS s'appuyer sur une « racine » via `entries.first` : dans
 * le `SinglePaneScene` de nav3 `entries` ne contient que l'entrée visible (le sommet) ; la pile complète
 * se reconstruit par `previousEntries + entries`. [sourceStack] = pile source complète (bas→haut),
 * [targetParentStack] = pile cible privée de son sommet (ce vers quoi elle se dépilerait). Drill-down
 * ssi les deux coïncident et sont non vides — exact à toute profondeur.
 */
internal fun isForwardDrillDown(sourceStack: List<Any?>, targetParentStack: List<Any?>): Boolean =
    targetParentStack.isNotEmpty() && targetParentStack == sourceStack

/** True quand passer de [this] à [to] est un drill-down (cf. [isForwardDrillDown]). */
private fun Scene<NavKey>.isForwardDrillDownTo(to: Scene<NavKey>): Boolean =
    isForwardDrillDown(
        sourceStack = (previousEntries + entries).map { it.contentKey },
        targetParentStack = to.previousEntries.map { it.contentKey },
    )

/**
 * Transition AVANT (push/replace non-pop) : shared-axis X avant pour un drill-down (push
 * intra-onglet, toute profondeur), fade-through sinon (changement d'onglet ou remplacement de
 * pile — contenus sans relation spatiale parent/enfant). #895 étape 5 : le cas spécial
 * « instantané topic→topic » (swipe de page #282) est mort avec la route figée — un changement
 * de page ne traverse plus la navigation, et un vrai topic→topic (deep link pendant la lecture)
 * mérite la même transition que tout autre remplacement.
 */
private fun navForwardTransform(from: Scene<NavKey>, to: Scene<NavKey>): ContentTransform = when {
    from.isImageViewerTransitionTo(to) -> navImageViewerTransform()
    from.isForwardDrillDownTo(to) -> navSharedAxisXForward()
    else -> navTabFadeThrough()
}
