package fr.forumhfr.redface2.core.domain.preferences

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class ForumDaysTest {

    @Test
    fun `the day changes at midnight in Paris without leaving the app`() = runTest {
        val start = Instant.parse("2027-01-06T22:59:00Z")
        val clock = object : Clock() {
            override fun getZone(): ZoneId = ZoneId.of("Europe/Paris")
            override fun withZone(zone: ZoneId): Clock = this
            override fun instant(): Instant = start.plusMillis(currentTime)
        }
        val seen = mutableListOf<LocalDate>()
        forumDays(clock).onEach { seen += it }.launchIn(backgroundScope)

        runCurrent()
        assertEquals(listOf(LocalDate.of(2027, 1, 6)), seen)

        advanceTimeBy(ONE_MINUTE_MS)
        runCurrent()
        assertEquals(listOf(LocalDate.of(2027, 1, 6), LocalDate.of(2027, 1, 7)), seen)
    }

    private companion object {
        const val ONE_MINUTE_MS = 60_000L
    }
}
