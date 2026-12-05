package fr.forumhfr.redface2.core.domain.flags

import fr.forumhfr.redface2.core.model.FlagType
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlagRefreshCadenceTest {
    @Test
    fun `manual floor expires after five seconds while automatic landings remain throttled`() {
        var now = 0L
        val cadence = FlagRefreshCadence(FlagRefreshClock { now })
        val types = listOf(FlagType.CYAN)
        cadence.recordAutomaticAttempt("Alice", FlagType.CYAN)
        cadence.recordCompletion("Alice", FlagType.CYAN, successful = true)

        now = Duration.ofSeconds(3).toNanos()
        assertEquals(Duration.ofSeconds(3), cadence.manualFloor("Alice", types)?.age)

        now = Duration.ofSeconds(6).toNanos()
        assertNull(cadence.manualFloor("Alice", types))
        assertTrue(cadence.isAutomaticThrottled("Alice", FlagType.CYAN, now))
    }

    @Test
    fun `clearing an account drops its topic signal and rejects late responses`() {
        val cadence = FlagRefreshCadence(FlagRefreshClock { 0L })
        val lateRead = cadence.beginTopicRead()
        cadence.recordTopicRead("Alice", cadence.beginTopicRead())
        cadence.recordTopicRead("Bob", cadence.beginTopicRead())

        cadence.clearAccount("alice")
        cadence.recordTopicRead("Alice", lateRead)

        assertNull(cadence.pendingTopicRead("Alice"))
        assertNotNull(cadence.pendingTopicRead("Bob"))

        cadence.recordTopicRead("Alice", cadence.beginTopicRead())
        assertNotNull(cadence.pendingTopicRead("alice"))
    }

    @Test
    fun `a refresh only consumes the topic read it covers`() {
        val cadence = FlagRefreshCadence(FlagRefreshClock { 0L })
        val firstRead = cadence.beginTopicRead()
        val secondRead = cadence.beginTopicRead()
        cadence.recordTopicRead("Alice", firstRead)
        cadence.recordTopicRead("Alice", secondRead)

        cadence.consumeTopicRead("Alice", firstRead)
        assertEquals(secondRead, cadence.pendingTopicRead("alice"))

        cadence.consumeTopicRead("Alice", secondRead)
        assertNull(cadence.pendingTopicRead("alice"))
    }
}
