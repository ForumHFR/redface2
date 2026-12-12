package fr.forumhfr.redface2.feature.messages

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal data class ThreadPlacement(val page: Int, val generation: Int)

internal fun PrivateMessageThreadUiState.placement() = ThreadPlacement(page, pageGeneration)

/**
 * #1040 lot 6 — page whose CONTENT and scroll POSITION are both represented by the shared MP
 * `LazyListState`.
 *
 * An in-place page switch publishes the new content before Compose can execute its landing scroll.
 * During that window the canonical page already names B while the list still carries A's offset. A
 * late fling settle, a second page tap, or another position read must therefore not store those
 * coordinates under B. [onLandingApplied] closes the window only after the unique landing effect
 * completed; [shouldPersist] gates every anchor capture until then.
 *
 * Placement and alignment are observable so the cover can leave after the first real layout.
 * The screen replaces this object on every display session change, even for the same pseudo.
 */
internal class PrivateMessageListAlignment {

    val geometry = mutableMapOf<Int, ThreadGeometry>()
    var placed by mutableStateOf<ThreadPlacement?>(null)
    var alignedPage by mutableStateOf<Int?>(null)
        private set

    fun onLandingApplied(page: Int) {
        alignedPage = page
    }

    fun shouldPersist(canonicalPage: Int, isLoaded: Boolean): Boolean =
        isLoaded && alignedPage == canonicalPage
}

/** Single gate shared by tap-time departure and scroll-settle anchor captures. */
internal fun shouldPersistPrivateMessageAnchor(
    alignment: PrivateMessageListAlignment,
    canonicalPage: Int,
    isLoaded: Boolean,
    isScrollbarDragging: Boolean,
    isZoomPositionMutationInProgress: Boolean,
): Boolean = alignment.shouldPersist(canonicalPage, isLoaded) &&
    !isScrollbarDragging &&
    !isZoomPositionMutationInProgress
