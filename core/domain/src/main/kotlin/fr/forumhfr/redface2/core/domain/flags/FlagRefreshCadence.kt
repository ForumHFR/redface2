package fr.forumhfr.redface2.core.domain.flags

import fr.forumhfr.redface2.core.model.FlagType
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/** Process-wide admission history shared by all Flags ViewModels. */
@Singleton
class FlagRefreshCadence @Inject constructor(private val clock: FlagRefreshClock) {
    private val attempts = mutableMapOf<Pair<String, FlagType>, Attempt>()

    fun nowNanos(): Long = clock.nowNanos()

    @Synchronized
    fun isAutomaticThrottled(pseudo: String, type: FlagType, landedAt: Long): Boolean {
        val attemptedAt = attempts[pseudo.lowercase() to type]?.automaticAt ?: return false
        // An attempt admitted while this landing was suspended also covers it.
        return (landedAt - attemptedAt).coerceAtLeast(0) < AUTOMATIC_WINDOW.toNanos()
    }

    @Synchronized
    fun recordAutomaticAttempt(pseudo: String, type: FlagType) {
        attempts.getOrPut(pseudo.lowercase() to type) { Attempt() }.automaticAt = clock.nowNanos()
    }

    @Synchronized
    fun recordCompletion(pseudo: String, type: FlagType, successful: Boolean) {
        val attempt = attempts.getOrPut(pseudo.lowercase() to type) { Attempt() }
        attempt.completion = Completion(clock.nowNanos(), successful)
    }

    @Synchronized
    fun manualFloor(pseudo: String, types: List<FlagType>): ManualFloor? {
        val now = clock.nowNanos()
        val completions = types.mapNotNull { attempts[pseudo.lowercase() to it]?.completion }
        val youngest = completions.map { now - it.at }.filter { it in 0 until MANUAL_FLOOR.toNanos() }.minOrNull()
            ?: return null
        return ManualFloor(Duration.ofNanos(youngest), completions.any { !it.successful })
    }

    @Synchronized
    fun clearAccount(pseudo: String) {
        attempts.keys.removeAll { it.first == pseudo.lowercase() }
    }

    data class ManualFloor(val age: Duration, val hasFailure: Boolean) {
        val remaining: Duration get() = MANUAL_FLOOR.minus(age)
    }

    private class Attempt(var automaticAt: Long? = null, var completion: Completion? = null)
    private data class Completion(val at: Long, val successful: Boolean)

    private companion object {
        val AUTOMATIC_WINDOW: Duration = Duration.ofMinutes(2)
        val MANUAL_FLOOR: Duration = Duration.ofSeconds(30)
    }
}
