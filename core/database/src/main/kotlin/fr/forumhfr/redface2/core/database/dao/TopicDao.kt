package fr.forumhfr.redface2.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import fr.forumhfr.redface2.core.database.entities.FetchMode
import fr.forumhfr.redface2.core.database.entities.PostEntity
import fr.forumhfr.redface2.core.database.entities.TopicEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TopicDao {
    @Query("SELECT * FROM topic_pages WHERE cat = :cat AND post = :post AND page = :page LIMIT 1")
    fun observeTopicPage(cat: Int, post: Int, page: Int): Flow<TopicEntity?>

    @Query("SELECT * FROM topic_pages WHERE cat = :cat AND post = :post AND page = :page LIMIT 1")
    suspend fun getTopicPage(cat: Int, post: Int, page: Int): TopicEntity?

    @Query("SELECT * FROM posts WHERE cat = :cat AND post = :post AND page = :page")
    suspend fun getPostsForPage(cat: Int, post: Int, page: Int): List<PostEntity>

    @Query("DELETE FROM posts WHERE cat = :cat AND post = :post AND page = :page")
    suspend fun deletePostsForPage(cat: Int, post: Int, page: Int)

    @Upsert
    suspend fun upsertTopicPage(topic: TopicEntity)

    @Upsert
    suspend fun upsertPosts(posts: List<PostEntity>)

    /** Replace the whole page so deleted posts and posts shifted to another page leave no stale rows. */
    @Transaction
    suspend fun upsertTopicPageWithPosts(topic: TopicEntity, posts: List<PostEntity>) {
        deletePostsForPage(topic.cat, topic.post, topic.page)
        upsertTopicPage(topic)
        upsertPosts(posts)
    }

    /**
     * Atomically writes a topic page + posts unless an [FetchMode.AUTHENTICATED] row
     * already lives at the same `(cat, post, page)` triple. Used by the anonymous
     * prefetch path to avoid downgrading per-user signals (`isOwnPost`, `isEditable`)
     * carried by an existing auth row.
     *
     * Returns `true` when the write actually happened, `false` when an authenticated
     * row was preserved. The whole read-check-write runs inside a single Room
     * transaction so a concurrent authenticated fetch cannot slip between the read
     * and the write.
     */
    @Transaction
    suspend fun upsertTopicPageWithPostsUnlessAuthenticated(
        topic: TopicEntity,
        posts: List<PostEntity>,
    ): Boolean {
        val existing = getTopicPage(topic.cat, topic.post, topic.page)
        if (existing != null && existing.authMode == FetchMode.AUTHENTICATED) {
            return false
        }
        upsertTopicPageWithPosts(topic, posts)
        return true
    }

    // Topic cache maintenance — wipes only the topic page + post tables so the next read
    // through `observeTopicPage` goes through `fetchAndPersist` and re-parses HFR's HTML
    // with the latest parser code. Used by the alpha "Vider le cache des topics" action
    // when a parser/AST evolution makes existing cached `PostBlock`s look stale.
    //
    // Deliberately narrow: does NOT touch flag tables (handled by `FlagRepository`), auth
    // cookies (DataStore + cookie jar), or user preferences (proxy / DataStore). The
    // ordering posts → topic_pages deletes child-like rows before their page metadata,
    // keeping the operation safe if a future schema adds foreign keys.
    @Query("DELETE FROM posts")
    suspend fun deleteAllPosts()

    @Query("DELETE FROM topic_pages")
    suspend fun deleteAllTopicPages()

    @Transaction
    suspend fun clearTopicCache() {
        deleteAllPosts()
        deleteAllTopicPages()
    }
}
