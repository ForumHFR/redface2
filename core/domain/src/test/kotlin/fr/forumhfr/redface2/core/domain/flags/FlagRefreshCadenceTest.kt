package fr.forumhfr.redface2.core.domain.flags

import fr.forumhfr.redface2.core.model.FlagType
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlagRefreshCadenceTest {
    @Test
    fun `completions leave the two minute automatic window anchored to its attempt`() {
        var now = 0L
        val cadence = FlagRefreshCadence(FlagRefreshClock { now })
        cadence.recordAutomaticAttempt("Alice", FlagType.CYAN)

        now = Duration.ofSeconds(30).toNanos()
        cadence.recordCompletion("Alice", FlagType.CYAN, successful = true)
        now = Duration.ofSeconds(119).toNanos()
        cadence.recordCompletion("Alice", FlagType.CYAN, successful = false)

        assertTrue(cadence.isAutomaticThrottled("Alice", FlagType.CYAN, now))
        now = Duration.ofMinutes(2).toNanos()
        assertFalse(cadence.isAutomaticThrottled("Alice", FlagType.CYAN, now))
    }

    @Test
    fun `clearing an account drops its topic signal and rejects late responses`() {
        val cadence = FlagRefreshCadence(FlagRefreshClock { 0L })
        val lateRead = cadence.beginTopicRead()
        cadence.recordTopicRead("Alice", cadence.beginTopicRead())
        cadence.recordTopicRead("Bob", cadence.beginTopicRead())

        cadence.clearAccount("alice")
        cadence.recordTopicRead("Alice", lateRead)

        FlagType.entries.forEach { type ->
            assertNull(cadence.pendingTopicRead("Alice", type))
            assertNotNull(cadence.pendingTopicRead("Bob", type))
        }

        cadence.recordTopicRead("Alice", cadence.beginTopicRead())
        assertNotNull(cadence.pendingTopicRead("alice", FlagType.CYAN))
    }

    @Test
    fun `a refresh only consumes the covered read for its own type`() {
        val cadence = FlagRefreshCadence(FlagRefreshClock { 0L })
        val firstRead = cadence.beginTopicRead()
        val secondRead = cadence.beginTopicRead()
        cadence.recordTopicRead("Alice", firstRead)
        cadence.recordTopicRead("Alice", secondRead)

        cadence.consumeTopicRead("Alice", FlagType.CYAN, firstRead)
        assertEquals(secondRead, cadence.pendingTopicRead("alice", FlagType.CYAN))

        cadence.consumeTopicRead("Alice", FlagType.CYAN, secondRead)
        assertNull(cadence.pendingTopicRead("alice", FlagType.CYAN))
        assertEquals(secondRead, cadence.pendingTopicRead("alice", FlagType.RED))
        assertEquals(secondRead, cadence.pendingTopicRead("alice", FlagType.FAVORITE))
    }
}
