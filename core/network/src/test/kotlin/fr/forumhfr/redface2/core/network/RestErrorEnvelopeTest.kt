package fr.forumhfr.redface2.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RestErrorEnvelopeTest {

    @Test
    fun `an escaped quote in the first key does not open a resource`() {
        val body = """{"res\"ource":{},"error":true,"error_code":403,"error_description":"Forbidden"}"""

        assertEquals(RestErrorEnvelope(403, "Forbidden"), body.restErrorEnvelope())
        assertEquals(RestErrorEnvelope(403, "Forbidden"), body.reader().readRestErrorEnvelope())
    }

    @Test
    fun `a list can start with metadata`() {
        val body = """{"type":"list","resource":{"resources":[{"title":"Quoted \"error\":true"}]}}"""

        assertNull(body.restErrorEnvelope())
    }

    @Test
    fun `an error envelope can start with the error flag`() {
        val body = """{"error":true,"resource":null,"error_code":403,"error_description":"Bad Request"}"""

        assertEquals(RestErrorEnvelope(403, "Bad Request"), body.restErrorEnvelope())
    }

    @Test
    fun `non-object bodies are not envelopes`() {
        for (body in listOf("""[{"error":true}]""", "null", "true", "", "<html>")) {
            assertNull(body, body.restErrorEnvelope())
        }
    }
}
