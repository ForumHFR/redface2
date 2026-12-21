package fr.forumhfr.redface2.core.model.write

import org.junit.Assert.assertEquals
import org.junit.Test

class PrivateMessageQuoteTest {

    @Test
    fun `positive message id and ref are accepted`() {
        val quote = PrivateMessageQuote(numreponse = 1_980_000_004, ref = 4)

        assertEquals(1_980_000_004, quote.numreponse)
        assertEquals(4, quote.ref)
    }

    @Test
    fun `server-provided zero ref is accepted for a recap`() {
        val quote = PrivateMessageQuote(numreponse = 1_980_000_004, ref = 0)

        assertEquals(0, quote.ref)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `negative ref is rejected`() {
        PrivateMessageQuote(numreponse = 1_980_000_004, ref = -1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `non-positive message id is rejected`() {
        PrivateMessageQuote(numreponse = 0, ref = 1)
    }
}
