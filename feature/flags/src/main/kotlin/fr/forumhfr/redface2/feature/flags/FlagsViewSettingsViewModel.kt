package fr.forumhfr.redface2.feature.flags

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.forumhfr.redface2.core.domain.coroutines.ApplicationScope
import fr.forumhfr.redface2.core.domain.preferences.UserPreferencesRepository
import fr.forumhfr.redface2.core.model.FlagType
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** [values] stays `null` until the stored preferences are read. */
data class FlagsViewSettingsUiState internal constructor(
    internal val values: FlagsViewSettingsValues? = null,
    internal val saveFailed: Boolean = false,
)

/**
 * State of Réglages › Affichage des drapeaux. Deliberately apart from [FlagsViewModel], which starts
 * observing and refreshing the lists as soon as it exists.
 */
@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class FlagsViewSettingsViewModel @Inject constructor(
    private val preferences: UserPreferencesRepository,
    @param:ApplicationScope private val externalScope: CoroutineScope,
) : ViewModel() {

    private val tab = MutableStateFlow<FlagTab>(FlagTab.Cyan)
    private val saveFailed = MutableStateFlow(false)

    /** Writes run in the order of the taps, so each one reads the scope left by the previous one. */
    private val writes = Mutex()
    private val failures = AtomicInteger()

    val state: StateFlow<FlagsViewSettingsUiState> = combine(
        tab.flatMapLatest { tab ->
            preferences.observeFlagsViewSettings(tab.flagType ?: FlagType.CYAN).map { tab to it }
        },
        preferences.observeFlagsPerTabOverride(),
        preferences.observeAvatarAppearance(),
        saveFailed,
    ) { (tab, settings), perTabOverride, avatarAppearance, saveFailed ->
        FlagsViewSettingsUiState(
            values = FlagsViewSettingsValues(tab, settings, perTabOverride, avatarAppearance),
            saveFailed = saveFailed,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), FlagsViewSettingsUiState())

    /**
     * Writes for the tab [shown] by the controls. The caller passes it: the picked tab is only shown
     * once its values are read, and another one may be picked before the write runs.
     */
    internal fun actionsFor(shown: FlagTab) = FlagsViewSettingsActions(
        onPerTabOverrideChange = { write { setFlagsPerTabOverride(it) } },
        onGroupByCategoryChange = { enabled ->
            write { setGroupByCategory(shown, observeFlagsPerTabOverride().first(), enabled) }
        },
        onHideReadCategoriesChange = { enabled ->
            write { setHideReadCategories(shown, observeFlagsPerTabOverride().first(), enabled) }
        },
        onUnreadOnlyChange = { enabled ->
            shown.flagType?.let { type -> write { setFlagsUnreadOnlyForType(type, enabled) } }
        },
        onMarkerStyleChange = { write { setFlagsMarkerStyle(it) } },
        onMarkerBorderChange = { write { setFlagsMarkerBorder(it) } },
        onSingleLineTitleChange = { write { setFlagsSingleLineTitle(it) } },
        onTextStyleChange = { write { setFlagsTextStyle(it) } },
        onUnreadTitlesChange = { write { setFlagsUnreadTitles(it) } },
        onCategoryBandStyleChange = { write { setFlagsCategoryBandStyle(it) } },
        onPlusLusIndicatorStyleChange = { write { setFlagsPlusLusIndicatorStyle(it) } },
        onGlyphStyleChange = { write { setFlagsGlyphStyle(it) } },
        onShowLoadingBarChange = { write { setFlagsShowLoadingBar(it) } },
        onAvatarBorderChange = { write { setAvatarBorder(it) } },
    )

    fun selectTab(selected: FlagTab) {
        tab.value = selected
    }

    /**
     * Outlives the screen: leaving right after a tap must not lose it. Undispatched, so that the taps
     * queue on the mutex in their own order whatever the threads of [externalScope].
     *
     * A write still queued when an earlier one fails is dropped: it was chosen for a state that never
     * came to be, such as a grouping meant for one tab when the per-tab switch could not be saved.
     */
    private fun write(block: suspend UserPreferencesRepository.() -> Unit) {
        val failuresAtTap = failures.get()
        externalScope.launch(start = CoroutineStart.UNDISPATCHED) {
            writes.withLock {
                if (failures.get() != failuresAtTap) return@withLock
                try {
                    preferences.block()
                    saveFailed.value = false
                } catch (_: IOException) {
                    failures.incrementAndGet()
                    saveFailed.value = true
                }
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

/**
 * Where a grouping choice is stored: the tab's own value when the tabs differ, the common one
 * otherwise. Super has no value of its own and always writes the common one.
 */
internal suspend fun UserPreferencesRepository.setGroupByCategory(
    tab: FlagTab,
    perTabOverride: Boolean,
    enabled: Boolean,
) {
    val type = tab.flagType.takeIf { perTabOverride }
    if (type != null) setFlagsGroupByCategoryForType(type, enabled) else setFlagsGroupByCategory(enabled)
}

/** Same rule as [setGroupByCategory]. */
internal suspend fun UserPreferencesRepository.setHideReadCategories(
    tab: FlagTab,
    perTabOverride: Boolean,
    enabled: Boolean,
) {
    val type = tab.flagType.takeIf { perTabOverride }
    if (type != null) setFlagsHideReadCategoriesForType(type, enabled) else setFlagsHideReadCategories(enabled)
}
