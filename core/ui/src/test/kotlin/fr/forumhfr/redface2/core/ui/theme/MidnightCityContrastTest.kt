package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import fr.forumhfr.redface2.core.domain.preferences.SeasonalLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.max
import kotlin.math.min

/** Titles, icons and the system clock are written straight on the picture: every pixel must let them be read. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MidnightCityContrastTest {

    @Test
    fun `every pixel behind the title and the status bar keeps text readable at rest`() =
        assertReadable(CityScene.STILL, listOf(0f), statusBars = listOf(24, 31, 50))

    @Test
    fun `it stays readable while the city lights up`() =
        assertReadable(CityScene.LIGHTING, instants(LIGHTING_SECONDS, step = 0.7f))

    @Test
    fun `it stays readable while the city lives`() =
        assertReadable(CityScene.LIVING, instants(28f, step = 0.7f), statusBars = listOf(24, 31, 50))

    @Test
    fun `it stays readable through the twelve strokes`() =
        assertReadable(CityScene.MIDNIGHT, instants(MIDNIGHT_SECONDS, step = 0.53f))

    /** The layers are painted ahead of the show, long after the drawing that asked for the city. */
    @Test
    fun `layers painted once the drawing is over keep its density`() {
        lateinit var city: MidnightCity
        val drawing = CanvasDrawScope()
        drawing.draw(Density(SCALE.toFloat()), LayoutDirection.Ltr, Canvas(ImageBitmap(1, 1)), Size(1f, 1f)) {
            city = MidnightStage().city(360 * SCALE, 24 * SCALE, this, SeasonalDye.MIDNIGHT_LIGHT)
        }

        city.paintLayers()

        // The golden ground runs from one end of the lower edge to the other.
        val front = city.goldFront.asAndroidBitmap()
        val ends = listOf(0, front.width - 1).map { front.getPixel(it, front.height - 1) }
        assertEquals(List(2) { Champagne.toArgb() }, ends)
    }

    private fun instants(duration: Float, step: Float) =
        generateSequence(0f) { it + step }.takeWhile { it <= duration }.toList()

    private fun assertReadable(scene: CityScene, instants: List<Float>, statusBars: List<Int> = listOf(31)) {
        val failures = buildList {
            for (dye in SeasonalDye.entries.filter { it.look == SeasonalLook.NEW_YEAR }) {
                for (width in listOf(320, 360, 412, 840)) for (statusBar in statusBars) {
                    val city = MidnightCity(width * SCALE, (statusBar + REST) * SCALE, Density(SCALE.toFloat()), dye)
                    for (seconds in instants) {
                        val worst = worstContrast(city, city.lightsAt(scene, seconds))
                        if (worst < MIN_TEXT_CONTRAST) add("$worst $dye $width dp $statusBar dp $seconds s")
                    }
                }
            }
        }
        assertTrue("$failures", failures.isEmpty())
    }

    /** The bar as it is drawn, down to the part of the front row that no text ever covers. */
    private fun worstContrast(city: MidnightCity, lights: CityLights?): Float {
        val bar = ImageBitmap(city.width, city.height)
        val size = Size(city.width.toFloat(), city.height.toFloat())
        CanvasDrawScope().draw(Density(SCALE.toFloat()), LayoutDirection.Ltr, Canvas(bar), size) {
            drawHung(city, left = 0f, lights)
            drawStanding(city, left = 0f, lights)
        }
        val pixels = IntArray(city.width * (city.height - FRONT_ROW * SCALE))
        bar.asAndroidBitmap().getPixels(pixels, 0, city.width, 0, 0, city.width, pixels.size / city.width)
        val colors = HashSet<Int>()
        var last = pixels[0].inv()
        for (pixel in pixels) if (pixel != last) {
            colors += pixel
            last = pixel
        }
        val texts = listOf(city.dye.onBar, city.dye.onBarSoft)
        return colors.minOf { color -> texts.minOf { contrast(it, Color(color)) } }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (first, second) = a.luminance() to b.luminance()
        return (max(first, second) + 0.05f) / (min(first, second) + 0.05f)
    }

    private companion object {
        const val SCALE = 2

        /** Top app bar and band. */
        const val REST = 86
        const val FRONT_ROW = 27
        const val MIN_TEXT_CONTRAST = 4.5f
    }
}
