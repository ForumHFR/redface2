package fr.forumhfr.redface2.core.domain.preferences

import fr.forumhfr.redface2.core.model.Flag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Local « super favori » store (#603, ADR-017 decision 5). A super favorite is a purely CLIENT-SIDE
 * mark on a topic — a personal pin, distinct from the server `isFavorite`/`flag_owntopic`
 * decoration (there is no server equivalent).
 *
 * Deliberately a SEPARATE repository (not a method on [UserPreferencesRepository]) so it carries its
 * own responsibility and does not force every existing preferences test-double to grow a method.
 */
interface SuperFavoriteRepository {

    /**
     * Emits the current set of super-favorited topics; starts with the persisted value.
     *
     * New entries are keyed by `(cat, topicId)` and carry a title/subcategory snapshot so the Super
     * tab can still render a topic after the HFR flag disappeared. Legacy entries migrated from the
     * former topic-id-only store keep `cat == null`; they are displayed as orphans unless a warm flag
     * cache can resolve their missing category/title.
     */
    fun observeSuperFavoriteTopics(): Flow<Set<SuperFavoriteTopic>> =
        observeSuperFavorites().map { it.topics }.distinctUntilChanged()

    /** The owner is captured by the same read as the topics. Null denotes the anonymous store. */
    fun observeSuperFavorites(): Flow<SuperFavoriteSnapshot>

    /** Adds ([enabled] = true) or removes [flag] from the super-favorite set. Idempotent. */
    suspend fun setSuperFavorite(flag: Flag, enabled: Boolean, expectedAccount: String? = null)

    /** Atomically flips [flag]'s local super-favorite mark against the persisted current value. */
    suspend fun toggleSuperFavorite(flag: Flag, expectedAccount: String? = null)
}

data class SuperFavoriteSnapshot(val account: String?, val topics: Set<SuperFavoriteTopic>)

data class SuperFavoriteTopic(
    val cat: Int?,
    val topicId: Int,
    val title: String?,
    val subcat: Int?,
)

fun SuperFavoriteTopic.matches(flag: Flag): Boolean =
    topicId == flag.topicId && (cat == null || cat == flag.cat)
