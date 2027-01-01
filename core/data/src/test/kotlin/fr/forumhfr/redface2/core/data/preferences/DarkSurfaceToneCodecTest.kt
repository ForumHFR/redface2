package fr.forumhfr.redface2.core.data.preferences

import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone.Adjustable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DarkSurfaceToneCodecTest {
    @Test
    fun `reading a tone before the historical aliases preserves both singletons`() {
        assertEquals(DarkSurfaceTone.MaterialTinted, DarkSurfaceTone.MATERIAL_TINTED)
        assertEquals(DarkSurfaceTone.Amoled, DarkSurfaceTone.AMOLED)
    }

    @Test
    fun `all 72 tones round trip with and without the downgrade flag`() {
        assertRoundTrip(DarkSurfaceTone.MaterialTinted, "MATERIAL_TINTED", false)
        assertRoundTrip(DarkSurfaceTone.Amoled, "AMOLED", true)
        for (level in 0..34) {
            assertRoundTrip(Adjustable(level, false), "ADJUSTABLE:$level:0", level == 0)
            assertRoundTrip(Adjustable(level, true), "ADJUSTABLE:$level:1", level == 0)
        }
    }

    private fun assertRoundTrip(tone: DarkSurfaceTone, encoded: String, amoled: Boolean) {
        assertEquals(encoded, DarkSurfaceToneCodec.encode(tone))
        assertEquals(amoled, tone.amoledEnabled)
        assertEquals(tone, DarkSurfaceToneCodec.resolve(encoded, null))
        assertEquals(tone, DarkSurfaceToneCodec.resolve(encoded, amoled))
        val changed = if (amoled) DarkSurfaceTone.MaterialTinted else DarkSurfaceTone.Amoled
        assertEquals(changed, DarkSurfaceToneCodec.resolve(encoded, !amoled))
    }

    @Test
    fun `invalid tones are ignored without clamping the level or guessing the tint`() {
        val invalid = listOf(
            null, "", "UNKNOWN", "amoled", " AMOLED", "MATERIAL_TINTED:0", "ADJUSTABLE", "ADJUSTABLE:1",
            "ADJUSTABLE::0", "ADJUSTABLE:1:", "ADJUSTABLE:-1:0", "ADJUSTABLE:35:1", "ADJUSTABLE:2147483648:1",
            "ADJUSTABLE:+1:1", "ADJUSTABLE:01:0", "ADJUSTABLE: 2:1", "ADJUSTABLE:1.0:0", "ADJUSTABLE:x:0",
            "ADJUSTABLE:0:2", "ADJUSTABLE:0:true", "ADJUSTABLE:1:0:1", "ADJUSTABLE:34:1\n",
        )
        for (value in invalid) {
            assertNull(value, DarkSurfaceToneCodec.decode(value))
            assertEquals(value, DarkSurfaceTone.MaterialTinted, DarkSurfaceToneCodec.resolve(value, null))
            assertEquals(value, DarkSurfaceTone.MaterialTinted, DarkSurfaceToneCodec.resolve(value, false))
            assertEquals(value, DarkSurfaceTone.Amoled, DarkSurfaceToneCodec.resolve(value, true))
        }
    }
}
