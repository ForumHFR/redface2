package fr.forumhfr.redface2.core.domain.author

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class Rf2RegularsTest {

    @Test
    fun `regulars match whatever the case and the invisible characters`() {
        val nbsp = Char(0x00A0)
        val zeroWidthSpace = Char(0x200B)

        assertTrue(isRf2Regular("THOM@S"))
        assertTrue(isRf2Regular("$nbsp${zeroWidthSpace}lt ripley$zeroWidthSpace"))
    }

    @Test
    fun `creators and strangers are not regulars`() {
        assertFalse(isRf2Regular("XaTriX"))
        assertFalse(isRf2Regular("nicko2"))
    }

    @Test
    fun `silver stops after December 27th 2026 and does not come back`() {
        assertTrue(areSilverPseudosOn(LocalDate.of(2026, 12, 24)))
        assertTrue(areSilverPseudosOn(LocalDate.of(2026, 12, 27)))
        assertFalse(areSilverPseudosOn(LocalDate.of(2026, 12, 28)))
        assertFalse(areSilverPseudosOn(LocalDate.of(2027, 12, 25)))
    }
}
