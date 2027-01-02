package fr.forumhfr.redface2.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsColorHexTest {
    @Test
    fun `each neutral grey returns its own step without a warning`() {
        for (level in 0..34) {
            val rgb = level * 0x010101
            assertEquals(DarkSurfaceInput(level, clipped = false, colored = false), rgb.toDarkSurfaceInput())
        }
    }

    @Test
    fun `luminance is encoded back into sRGB before rounding and clipping`() {
        assertEquals(DarkSurfaceInput(19, false, true), 0x1A1111.toDarkSurfaceInput())
        assertEquals(DarkSurfaceInput(4, false, true), 0x120000.toDarkSurfaceInput())
        assertEquals(DarkSurfaceInput(14, false, true), 0x001200.toDarkSurfaceInput())
        assertEquals(DarkSurfaceInput(21, false, true), 0x001040.toDarkSurfaceInput())
        assertEquals(DarkSurfaceInput(34, true, true), 0xFF0000.toDarkSurfaceInput())
        assertEquals(DarkSurfaceInput(34, true, false), 0x232323.toDarkSurfaceInput())
    }
}
