package fr.forumhfr.redface2.core.database.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import fr.forumhfr.redface2.core.database.RedfaceDatabase
import fr.forumhfr.redface2.core.database.entities.FetchMode
import fr.forumhfr.redface2.core.database.entities.PostEntity
import fr.forumhfr.redface2.core.database.entities.TopicEntity
import fr.forumhfr.redface2.core.model.PostContent
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A page owns all its post rows, including any recap. The anonymous write guard must
 * run before replacing those rows and in the same transaction so a concurrent
 * authenticated fetch cannot be overwritten between the check and the write (PR #115).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class TopicDaoTest {

    private lateinit var database: RedfaceDatabase
    private lateinit var dao: TopicDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<android.content.Context>(),
            RedfaceDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
        dao = database.topicDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a recap coexists with the original and replacing page 1 removes only its own copy`() = runTest {
        val first = topicEntity(13, 84_540, 1, FetchMode.AUTHENTICATED)
            .copy(totalPages = 2, numreponses = listOf(100, 101))
        val second = first.copy(page = 2, numreponses = listOf(101))
        val kept = postEntity(first, numreponse = 100, quoteRef = 1)
        val original = postEntity(first, numreponse = 101, quoteRef = 2)
        val recap = postEntity(second, numreponse = 101, quoteRef = 0)

        dao.upsertTopicPageWithPosts(first, listOf(kept, original))
        dao.upsertTopicPageWithPosts(second, listOf(recap))
        assertEquals(setOf(kept, original), dao.getPostsForPage(13, 84_540, 1).toSet())
        assertEquals(listOf(recap), dao.getPostsForPage(13, 84_540, 2))

        dao.upsertTopicPageWithPosts(first.copy(numreponses = listOf(100)), listOf(kept))
        assertEquals(listOf(kept), dao.getPostsForPage(13, 84_540, 1))
        assertEquals(listOf(recap), dao.getPostsForPage(13, 84_540, 2))
    }

    @Test
    fun `anonymous replacement removes posts missing from the new page`() = runTest {
        val topic = topicEntity(13, 84_540, 1, FetchMode.ANONYMOUS).copy(numreponses = listOf(101))
        val original = postEntity(topic, numreponse = 101, quoteRef = 1)
        assertTrue(dao.upsertTopicPageWithPostsUnlessAuthenticated(topic, listOf(original)))
        assertEquals(listOf(original), dao.getPostsForPage(13, 84_540, 1))

        val empty = topic.copy(numreponses = emptyList())
        assertTrue(dao.upsertTopicPageWithPostsUnlessAuthenticated(empty, emptyList()))
        assertTrue(dao.getPostsForPage(13, 84_540, 1).isEmpty())
    }

    @Test
    fun `upsertUnlessAuthenticated writes when no row exists`() = runTest {
        val topic = topicEntity(cat = 1, post = 100, page = 1, authMode = FetchMode.ANONYMOUS)

        val written = dao.upsertTopicPageWithPostsUnlessAuthenticated(topic, posts = emptyList())

        assertTrue("expected the write to land on a cold cache", written)
        val row = dao.getTopicPage(1, 100, 1)
        assertNotNull(row)
        assertEquals(FetchMode.ANONYMOUS, row!!.authMode)
    }

    @Test
    fun `upsertUnlessAuthenticated overwrites an existing ANONYMOUS row`() = runTest {
        val initial = topicEntity(cat = 1, post = 100, page = 1, authMode = FetchMode.ANONYMOUS, title = "first")
        dao.upsertTopicPage(initial)

        val replacement = topicEntity(cat = 1, post = 100, page = 1, authMode = FetchMode.ANONYMOUS, title = "second")
        val written = dao.upsertTopicPageWithPostsUnlessAuthenticated(replacement, posts = emptyList())

        assertTrue("anon→anon must succeed", written)
        assertEquals("second", dao.getTopicPage(1, 100, 1)?.title)
    }

    @Test
    fun `upsertUnlessAuthenticated refuses to overwrite an existing AUTHENTICATED row`() = runTest {
        val authed = topicEntity(cat = 1, post = 100, page = 1, authMode = FetchMode.AUTHENTICATED, title = "auth")
        val post = postEntity(authed, numreponse = 101, quoteRef = 1)
        dao.upsertTopicPageWithPosts(authed.copy(numreponses = listOf(101)), listOf(post))

        val anon = topicEntity(cat = 1, post = 100, page = 1, authMode = FetchMode.ANONYMOUS, title = "anon")
        val written = dao.upsertTopicPageWithPostsUnlessAuthenticated(anon, posts = emptyList())

        assertFalse("anonymous fetch must NOT downgrade an authenticated row", written)
        assertEquals(listOf(post), dao.getPostsForPage(1, 100, 1))
        val preserved = dao.getTopicPage(1, 100, 1)
        assertEquals(FetchMode.AUTHENTICATED, preserved?.authMode)
        assertEquals(
            "AUTHENTICATED row must keep its original payload",
            "auth",
            preserved?.title,
        )
    }

    private fun postEntity(topic: TopicEntity, numreponse: Int, quoteRef: Int): PostEntity = PostEntity(
        cat = topic.cat,
        post = topic.post,
        page = topic.page,
        numreponse = numreponse,
        author = "alice",
        date = topic.fetchedAt,
        content = PostContent(blocks = emptyList()),
        avatarUrl = null,
        isEditable = false,
        isOwnPost = false,
        quotedAuthors = emptyList(),
        postIndex = null,
        fetchedAt = topic.fetchedAt,
        authMode = topic.authMode,
        quoteRef = quoteRef,
    )

    private fun topicEntity(
        cat: Int,
        post: Int,
        page: Int,
        authMode: FetchMode,
        title: String = "topic $post page $page",
    ): TopicEntity = TopicEntity(
        cat = cat,
        post = post,
        page = page,
        title = title,
        totalPages = 1,
        isFirstPostOwner = false,
        pollJson = null,
        numreponses = emptyList(),
        fetchedAt = Instant.parse("2026-04-26T18:00:00Z"),
        authMode = authMode,
    )
}
