package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The bar is on every screen: a light that jumps from one frame to the next would catch the eye. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CityLightsTest {

    private val cities = listOf(360, 840).map { width ->
        MidnightCity(width, height = 117, Density(1f), SeasonalDye.MIDNIGHT_LIGHT)
    }

    @Test
    fun `no light jumps while the city lives`() = cities.forEach { city ->
        var last = city.lightsAt(CityScene.LIVING, 0f, Awake)!!
        for (step in 1..LIVING_STEPS) {
            val next = city.lightsAt(CityScene.LIVING, step * STEP_SECONDS, Awake)!!
            assertClose(city, last, next, "after ${step * STEP_SECONDS} s")
            last = next
        }
    }

    @Test
    fun `midnight and the lighting take the living city as it is`() = cities.forEach { city ->
        for (step in 0..LIVING_STEPS step 7) {
            val from = step * STEP_SECONDS
            val living = city.lightsAt(CityScene.LIVING, from, Awake)!!
            val life = CityLife(from, awake = true)
            assertClose(city, living, city.lightsAt(CityScene.MIDNIGHT, 0f, life)!!, "midnight after $from s")
            assertClose(city, living, city.lightsAt(CityScene.LIGHTING, 0f, life)!!, "lighting after $from s")
        }
    }

    @Test
    fun `midnight takes a city that is still waking up as it is`() = cities.forEach { city ->
        for (from in listOf(0f, 0.1f, 0.3f, 0.5f)) {
            val waking = city.lightsAt(CityScene.LIVING, from)!!
            val midnight = city.lightsAt(CityScene.MIDNIGHT, 0f, CityLife(from, awake = false))!!
            assertClose(city, waking, midnight, "midnight after $from s")
        }
    }

    /** On a tablet the outer firework is cut by the edge already: it must not leave for good. */
    @Test
    fun `no firework opens out of the picture`() = cities.forEach { city ->
        for (turn in 0..200) {
            val opened = city.lightsAt(CityScene.LIVING, turn * LIVING_TURN_SECONDS, Awake)!!.bursts
            opened.zip(city.bursts).forEach { (now, home) ->
                assertTrue("turn $turn", now.first.x <= maxOf(home.x, city.half - home.radius))
            }
        }
    }

    @Test
    fun `the lighting and the twelve strokes end on the city that starts living`() = cities.forEach { city ->
        val living = city.lightsAt(CityScene.LIVING, 0f, Awake)!!
        assertClose(city, city.lightsAt(CityScene.LIGHTING, LIGHTING_SECONDS)!!, living, "lighting")
        assertClose(city, city.lightsAt(CityScene.MIDNIGHT, MIDNIGHT_SECONDS)!!, living, "midnight")
    }

    /** Far away, the still picture has lit façades where the living city has windows. */
    @Test
    fun `the still picture wakes up without a jump`() = cities.forEach { city ->
        val waking = city.lightsAt(CityScene.LIVING, 0f)!!
        assertEquals(1f, waking.walls)
        assertTrue(city.farWindows.all { waking.window(it) == 0f })
        assertTrue(city.frontWindows.all { waking.window(it) == if (it.lit) 1f else 0f })
        assertEquals(city.bursts.map { it to OPEN_BURST }, waking.bursts.map { (_, age) -> age }.let(city.bursts::zip))
    }

    /** At a glance, a few seconds are enough to see that the city is alive. */
    @Test
    fun `every turn changes some windows, and every other one opens a firework`() = cities.forEach { city ->
        for (turn in 1..TURNS) {
            val before = city.lightsAt(CityScene.LIVING, turn * LIVING_TURN_SECONDS, Awake)!!
            val end = turn * LIVING_TURN_SECONDS + livingMove(turn)
            val after = city.lightsAt(CityScene.LIVING, end, Awake)!!

            val changed = city.frontWindows.count { before.window(it) != after.window(it) }
            assertTrue("$changed windows in turn $turn", changed >= 3)
            val moved = before.bursts.zip(after.bursts).count { (a, b) -> a.first.x != b.first.x }
            assertEquals("turn $turn", if (skyMoves(turn)) 1 else 0, moved)
        }
    }

    private fun assertClose(city: MidnightCity, a: CityLights, b: CityLights, message: String) {
        // The lit half width, whether the gold is coming or going.
        val (goldBefore, goldAfter) = listOf(a, b).map { maxOf(it.gold, it.oldGold).coerceAtMost(1f) }
        assertEquals("$message: gold", goldBefore, goldAfter, TOLERANCE)
        assertEquals("$message: rays", a.rays, b.rays, TOLERANCE)
        assertEquals("$message: walls", a.walls, b.walls, TOLERANCE)
        for (window in city.frontWindows + city.farWindows) {
            val change = abs(a.window(window) - b.window(window))
            assertTrue("$message: window ${window.index} changes by $change", change <= TOLERANCE)
        }
        val visible = listOf(a, b).map { lights -> lights.bursts.filter { (_, age) -> age > 0 && age < 1 } }
        for ((burst, age) in visible[0]) {
            val same = visible[1].firstOrNull { (other, _) -> other.x == burst.x }
            // Only a firework that has fallen may leave its place.
            if (same == null) {
                assertTrue("$message: a firework vanishes at $age", age > 1 - TOLERANCE)
            } else {
                assertEquals("$message: firework", age, same.second, TOLERANCE)
            }
        }
        val appeared = visible[1].filter { (burst, _) -> visible[0].none { (other, _) -> other.x == burst.x } }
        assertTrue("$message: a firework appears at $appeared", appeared.all { (_, age) -> age < TOLERANCE })
    }

    private companion object {
        val Awake = CityLife(0f, awake = true)
        const val STEP_SECONDS = 0.05f
        const val LIVING_STEPS = 800
        const val TURNS = 9

        /** What a fade of one second may change in one step, with some margin. */
        const val TOLERANCE = 0.1f
    }
}
