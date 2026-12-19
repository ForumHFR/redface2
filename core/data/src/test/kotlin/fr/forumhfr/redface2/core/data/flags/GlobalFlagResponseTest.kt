package fr.forumhfr.redface2.core.data.flags

import fr.forumhfr.redface2.core.database.dao.FlagCacheSnapshot
import fr.forumhfr.redface2.core.database.entities.FlagCategoryCoverageEntity
import fr.forumhfr.redface2.core.database.entities.FlagTopicEntity
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshStatus
import fr.forumhfr.redface2.core.domain.flags.FlagsRefreshStrategy
import fr.forumhfr.redface2.core.model.FlagSource
import fr.forumhfr.redface2.core.model.FlagType
import java.time.Instant
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalFlagResponseTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val now = Instant.parse("2026-11-15T12:00:00Z")
    private val receivedAt = now.plusSeconds(10)

    @Test
    fun `three captured bucket shapes map group categories without trusting results count`() {
        listOf("participated", "read", "favorites").zip(FlagType.entries).forEach { (bucket, type) ->
            val flags = decodeGlobalFlags(json, fixture(bucket), type).observations
            assertTrue(flags.isNotEmpty())
            assertTrue(flags.all { it.type == type && it.cat > 0 && it.title.startsWith("Sujet ") })
            assertTrue(flags.all { it.firstPostAuthor == "auteur1" && it.lastReplyAuthor == "auteur1" })
            assertEquals(flags.size, flags.distinctBy { it.cat to it.topicId }.size)
        }
    }

    @Test
    fun `duplicates are observations of one logical row`() {
        val duplicate = decodeGlobalFlags(json, fixture("duplicate"), FlagType.CYAN)
        assertEquals(decodeGlobalFlags(json, fixture("participated"), FlagType.CYAN).observations,
            duplicate.observations)
        assertFalse(duplicate.covers(1))
        val conflicting = fixture("duplicate").replaceFirst("Sujet 1", "Conflicting observation")
        assertTrue(runCatching { decodeGlobalFlags(json, conflicting, FlagType.CYAN) }.exceptionOrNull()
            is SerializationException)
    }

    @Test
    fun `a duplicate category with a mismatched count stays uncovered in either order`() {
        val body = fixture("read").replaceFirst("\"results_count\": 6", "\"results_count\": 4")
        val root = json.parseToJsonElement(body).jsonObject
        val list = root.getValue("resource").jsonObject
        val reversed = JsonObject(list + ("resources" to JsonArray(list.getValue("resources").jsonArray.reversed())))
        for (payload in listOf(body, JsonObject(root + ("resource" to reversed)).toString())) {
            val response = decodeGlobalFlags(json, payload, FlagType.RED)
            assertTrue(response.covers(23))
            assertFalse(response.covers(1))
        }
    }

    @Test
    fun `wrong category and truncated group reject the response`() {
        listOf("wrong_category", "truncated").forEach { variant ->
            val failure = runCatching { decodeGlobalFlags(json, fixture(variant), FlagType.CYAN) }.exceptionOrNull()
            assertTrue("$variant must fail schema validation", failure is SerializationException)
        }
    }

    @Test
    fun `missing post identity cannot fabricate a read position`() {
        val body = fixture("participated").replace("\"posts\":", "\"missing_posts\":")
        assertTrue(runCatching { decodeGlobalFlags(json, body, FlagType.CYAN) }.exceptionOrNull()
            is SerializationException)
    }

    @Test
    fun `empty global preserves every old row position unread state and source date after Room mapping`() {
        val flag = decodeGlobalFlags(json, fixture("participated"), FlagType.CYAN).observations.first()
        val oldTime = now.minusSeconds(300)
        val rows = listOf(flag.toEntity("agent", oldTime, FlagSource.STICKY),
            flag.copy(topicId = 999, hasUnread = false, lastReadPage = 7, lastPosition = 240)
                .toEntity("agent", oldTime, FlagSource.BUCKET))
        val old = FlagCacheSnapshot(rows, listOf(FlagCategoryCoverageEntity("agent", FlagType.CYAN,
            flag.cat, FlagSource.STICKY, oldTime, oldTime, null)))
        val merged = mergeFlagSnapshot(old, "agent", FlagType.CYAN,
            FlagRefreshBatch(null, emptyList(), now, globalOnly = true, strategy = FlagsRefreshStrategy.GLOBAL_FIRST))
        assertEquals(rows, merged.rows)
        assertEquals(old, merged)
        assertFalse(merged.toResult().coverage.isComplete)
        assertFalse(merged.toResult().coverage.isGlobalObservation)
        assertEquals(FlagRefreshStatus.FAILED, merged.toResult().refreshStatus)
    }

    @Test
    fun `contradictory subcategory category or posts subcategory rejects the whole global batch`() {
        val original = "categories/1/subcategories/109/"
        for (replacement in listOf("categories/23/subcategories/484/", "categories/1/subcategories/484/")) {
            val body = fixture("participated").replaceFirst(original, replacement)
            assertTrue(runCatching { decodeGlobalFlags(json, body, FlagType.CYAN) }.exceptionOrNull()
                is SerializationException)
        }
    }

    @Test
    fun `global read page seven cannot overwrite an unread favorite at page two`() {
        val observed = decodeGlobalFlags(json, fixture("favorites"), FlagType.FAVORITE).observations.first()
            .copy(hasUnread = false, isFavorite = false, lastReadPage = 7, lastPosition = 280,
                lastPostReadId = 700L, totalPages = 7, replyCount = 280)
        val previous = observed.copy(hasUnread = true, isFavorite = true, lastReadPage = 2,
            lastPosition = 60, lastPostReadId = 200L, totalPages = 9, replyCount = 350)
            .toEntity("agent", now.minusSeconds(60), FlagSource.BUCKET)
        val merged = mergeFlagSnapshot(FlagCacheSnapshot(listOf(previous), emptyList()), "agent", FlagType.FAVORITE,
            FlagRefreshBatch(null, emptyList(), now, globalOnly = true,
                globalResponse = GlobalFlagResponse(listOf(observed)), strategy = FlagsRefreshStrategy.GLOBAL_FIRST))
        assertEquals(previous, merged.rows.single())
    }

    @Test
    fun `global may signal unread favorite and growth but never move a reading anchor backwards`() {
        val observed = decodeGlobalFlags(json, fixture("participated"), FlagType.CYAN).observations.first()
            .copy(hasUnread = true, isFavorite = true, lastReadPage = 1, lastPosition = null,
                lastPostReadId = null, totalPages = 12, replyCount = 450, lastReplyAt = "2026-11-16 12:00",
                lastReplyAuthor = "new author")
        val previous = observed.copy(hasUnread = false, isFavorite = false, lastReadPage = 8,
            lastPosition = 310, lastPostReadId = 800L, totalPages = 10, replyCount = 380,
            lastReplyAt = "2026-11-15 12:00", lastReplyAuthor = "old author")
            .toEntity("agent", now.minusSeconds(60), FlagSource.BUCKET)
        val merged = mergeFlagSnapshot(FlagCacheSnapshot(listOf(previous), emptyList()), "agent", FlagType.CYAN,
            FlagRefreshBatch(null, emptyList(), now, globalOnly = true,
                globalResponse = GlobalFlagResponse(listOf(observed)), strategy = FlagsRefreshStrategy.GLOBAL_FIRST))
        assertEquals(previous.copy(hasUnread = true, isFavorite = true, totalPages = 12, replyCount = 450,
            lastReplyAt = observed.lastReplyAt, lastReplyAuthor = observed.lastReplyAuthor), merged.rows.single())
    }

    @Test
    fun `baseline catalogue failure removes live and persisted global markers and reports failure`() {
        val response = decodeGlobalFlags(json, fixture("participated"), FlagType.CYAN)
        val global = mergeFlagSnapshot(FlagCacheSnapshot(emptyList(), emptyList()), "agent", FlagType.CYAN,
            FlagRefreshBatch(null, emptyList(), now, globalOnly = true, globalResponse = response,
                strategy = FlagsRefreshStrategy.GLOBAL_FIRST))
        for (source in listOf(FlagSource.GLOBAL, FlagSource.LEGACY_UNKNOWN)) {
            val old = global.copy(coverage = global.coverage.map { it.copy(source = source) })
            val failed = mergeFlagSnapshot(old, "agent", FlagType.CYAN,
                FlagRefreshBatch(null, emptyList(), now.plusSeconds(1), cause = java.io.IOException("offline")))
            assertFalse(failed.toResult().coverage.isGlobalObservation)
            assertEquals(FlagRefreshStatus.FAILED, failed.toResult().refreshStatus)
            assertTrue(failed.coverage.all { it.cat > 0 && it.failure != null })
        }
    }

    @Test
    fun `global only marks absent cyan and red rows read in complete groups by category and topic`() {
        val groups = listOf(Triple("participated", FlagType.CYAN, 16), Triple("read", FlagType.RED, 30))
        for ((bucket, type, cat) in groups) {
            val response = decodeAuthenticated(fixture(bucket), type)
            val row = unreadRow(type, cat).copy(topicId = response.observations.first().topicId)
            val merged = mergeGlobal(response, listOf(row))
            val retained = merged.rows.single { it.cat == cat && it.topicId == row.topicId }
            assertEquals(row.copy(hasUnread = false, lastReadPage = 7, lastPosition = 241,
                lastPostReadId = null, fetchedAt = receivedAt), retained)
        }
    }

    @Test
    fun `global only requires root completeness for categories without a group`() {
        val body = fixture("participated")
        val row = unreadRow(FlagType.CYAN, cat = 23)
        val incomplete = decodeAuthenticated(body, row.type)
        val completeBody = body.replaceFirst("\"results_count\": 20", "\"results_count\": 4")
        val complete = decodeAuthenticated(completeBody, row.type)
        assertEquals(row, mergeGlobal(incomplete, listOf(row)).rows.first())
        assertFalse(mergeGlobal(complete, listOf(row)).rows.first().hasUnread)
    }

    @Test
    fun `global only retains rows absent from an incomplete group even when the root is complete`() {
        val body = fixture("read").replaceFirst("\"results_count\": 6", "\"results_count\": 4")
        val response = decodeAuthenticated(body, FlagType.RED)
        val row = unreadRow(FlagType.RED, cat = 1)
        assertTrue(response.covers(23))
        assertEquals(row, mergeGlobal(response, listOf(row)).rows.first())
    }

    @Test
    fun `global only takes smaller server totals and reading anchors while global first keeps cache maxima`() {
        val response = decodeAuthenticated(fixture("favorites"), FlagType.FAVORITE)
        val observed = response.observations.first().copy(
            hasUnread = false, isFavorite = false, lastReadPage = 5, lastPosition = 161, lastPostReadId = 700L,
            postsPerPage = 40, totalPages = 5, replyCount = 160, lastReplyAt = "2026-11-14 12:00",
            lastReplyAuthor = "server author",
        )
        val previous = unreadRow(observed.type, observed.cat).copy(
            topicId = observed.topicId, postsPerPage = 20, totalPages = 9, replyCount = 170,
            lastReplyAt = "2026-11-15 12:00", lastReplyAuthor = "cached author",
        )
        val onlyObserved = response.copy(observations = listOf(observed))
        val merged = mergeGlobal(onlyObserved, listOf(previous)).rows.single()
        assertEquals(previous.copy(
            hasUnread = false, isFavorite = false, lastReadPage = 5, lastPosition = 161, lastPostReadId = 700L,
            postsPerPage = 40, totalPages = 5, replyCount = 160, lastReplyAt = observed.lastReplyAt,
            lastReplyAuthor = observed.lastReplyAuthor, fetchedAt = receivedAt,
        ), merged)
        val preview = mergeGlobal(onlyObserved, listOf(previous), FlagsRefreshStrategy.GLOBAL_FIRST)
        assertEquals(previous, preview.rows.single())
    }

    @Test
    fun `global only without a proven owner merges present rows monotonically and keeps covered absences`() {
        val response = decodeGlobalFlags(json, fixture("participated"), FlagType.CYAN)
        val observed = response.observations.first { it.cat == 16 }.copy(
            hasUnread = false, isFavorite = false, lastReadPage = 7, totalPages = 9, replyCount = 320,
        )
        val absent = unreadRow(observed.type, observed.cat)
        val previous = absent.copy(topicId = observed.topicId, lastReplyAt = observed.lastReplyAt)
        val onlyObserved = response.copy(observations = listOf(observed))
        assertTrue(onlyObserved.covers(absent.cat))
        val merged = mergeGlobal(onlyObserved, listOf(previous, absent))
        assertEquals(listOf(previous.copy(totalPages = 9, replyCount = 320), absent), merged.rows)
    }

    @Test
    fun `global only leaves newer cached rows and present stickies untouched`() {
        val response = decodeAuthenticated(fixture("participated"), FlagType.CYAN)
        val observed = response.observations.first().copy(hasUnread = false, lastReadPage = 7)
        val row = unreadRow(observed.type, observed.cat).copy(topicId = observed.topicId)
        val newer = row.copy(fetchedAt = now.plusSeconds(1))
        val newerAbsent = newer.copy(topicId = 999)
        val sticky = row.copy(source = FlagSource.STICKY)
        val onlyObserved = response.copy(observations = listOf(observed))
        assertEquals(listOf(newer, newerAbsent), mergeGlobal(onlyObserved, listOf(newer, newerAbsent)).rows)
        assertEquals(listOf(sticky), mergeGlobal(onlyObserved, listOf(sticky)).rows)
    }

    @Test
    fun `global only reconciles rows received exactly when the request starts`() {
        val response = decodeAuthenticated(fixture("participated"), FlagType.CYAN)
        val observed = response.observations.first { it.cat == 16 }.copy(hasUnread = false)
        val absent = unreadRow(FlagType.CYAN, observed.cat).copy(fetchedAt = now)
        val present = absent.copy(topicId = observed.topicId)
        val rows = mergeGlobal(response.copy(observations = listOf(observed)), listOf(present, absent)).rows
        assertTrue(rows.none { it.hasUnread })
        assertEquals(listOf(receivedAt, receivedAt), rows.map { it.fetchedAt })
    }

    @Test
    fun `empty global only preserves absent stickies favorites and stale positions`() {
        val body = """{"resource":{"resources":[],"results_count":0}}"""
        val cyan = decodeAuthenticated(body, FlagType.CYAN)
        val unread = unreadRow(FlagType.CYAN, cat = 23)
        val other = unread.copy(cat = 13)
        val sticky = unread.copy(topicId = 1000, source = FlagSource.STICKY)
        val alreadyRead = unread.copy(topicId = 1001, hasUnread = false)
        val stale = unread.copy(topicId = 1002, lastPostReadId = -42L, fetchedAt = STALE_FLAG_POSITION)
        val merged = mergeGlobal(cyan, listOf(unread, other, sticky, alreadyRead, stale))
        assertEquals(listOf(23, 13), merged.rows.take(2).map { it.cat })
        assertTrue(merged.rows.take(2).none { it.hasUnread })
        assertEquals(listOf(sticky, alreadyRead, stale), merged.rows.drop(2))

        val favorite = unreadRow(FlagType.FAVORITE, cat = 23)
        assertEquals(listOf(favorite), mergeGlobal(decodeAuthenticated(body, favorite.type), listOf(favorite)).rows)
    }

    @Test
    fun `failed global only preserves rows and their dates`() {
        val row = unreadRow(FlagType.CYAN, cat = 16)
        val response = decodeAuthenticated(fixture("participated"), row.type)
        val merged = mergeGlobal(response, listOf(row), cause = SerializationException("Invalid response"))
        assertEquals(listOf(row), merged.rows)
        assertEquals(FlagRefreshStatus.FAILED, merged.toResult().refreshStatus)
    }

    private fun decodeAuthenticated(body: String, type: FlagType): GlobalFlagResponse =
        decodeGlobalFlags(json, body, type).copy(sessionOwner = "agent")

    private fun mergeGlobal(
        response: GlobalFlagResponse,
        rows: List<FlagTopicEntity>,
        strategy: FlagsRefreshStrategy = FlagsRefreshStrategy.GLOBAL_ONLY,
        cause: Throwable? = null,
    ): FlagCacheSnapshot = mergeFlagSnapshot(
        FlagCacheSnapshot(rows, emptyList()), "agent", rows.first().type,
        FlagRefreshBatch(null, emptyList(), now, cause = cause, globalOnly = true, globalResponse = response,
            strategy = strategy, receivedAt = receivedAt),
    )

    private fun unreadRow(type: FlagType, cat: Int): FlagTopicEntity =
        decodeGlobalFlags(json, fixture("participated"), type).observations.first().copy(
            cat = cat, topicId = 999, hasUnread = true, isFavorite = true, totalPages = 7, replyCount = 240,
            lastReadPage = 2, lastPosition = 60, lastPostReadId = 200L,
        ).toEntity("agent", now.minusSeconds(60), FlagSource.BUCKET)

    private fun fixture(name: String): String = checkNotNull(javaClass.classLoader)
        .getResource("fixtures/rest_global_$name.json")!!.readText()
}
