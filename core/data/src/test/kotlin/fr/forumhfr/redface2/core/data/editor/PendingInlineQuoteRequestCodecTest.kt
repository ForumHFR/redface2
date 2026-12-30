package fr.forumhfr.redface2.core.data.editor

import fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest
import fr.forumhfr.redface2.core.domain.editor.UnreadableInlineQuoteRequestException
import fr.forumhfr.redface2.core.model.write.QuoteBody
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

/** #1553: strict versioned coordinates, with no transient card data in the persistence format. */
class PendingInlineQuoteRequestCodecTest {
    private val key = "reply:23:35421"
    private val document = """{"version":1,"scope":{"type":"topic","cat":23,"post":35421},""" +
        """"quotes":[{"numreponse":101,"page":2,"ref":null,"truncate":false}]}"""

    @Test
    fun `v1 full and beginning decode and frozen v2 preserves mixed bodies for the same post`() {
        val full = PendingInlineQuoteRequest.Quote(101, 2)
        val beginning = full.copy(body = QuoteBody.Beginning)
        val excerpt = full.copy(body = QuoteBody.Excerpt("[spoiler]é 🐈[/spoiler]"))
        assertEquals(listOf(full), PendingInlineQuoteRequestCodec.decode(document, key).quotes)
        assertEquals(
            listOf(beginning),
            PendingInlineQuoteRequestCodec.decode(document.replace("false", "true"), key).quotes,
        )
        val mixed = PendingInlineQuoteRequest(23, 35421, listOf(full, beginning, excerpt))
        val frozen = """{"version":2,"scope":{"type":"topic","cat":23,"post":35421},"quotes":[""" +
            """{"numreponse":101,"page":2,"ref":null,"body":{"type":"full","bbcode":null}},""" +
            """{"numreponse":101,"page":2,"ref":null,"body":{"type":"beginning","bbcode":null}},""" +
            """{"numreponse":101,"page":2,"ref":null,"body":{"type":"excerpt","bbcode":"[spoiler]é 🐈[/spoiler]"}}]}"""
        val restored = PendingInlineQuoteRequestCodec.decode(frozen, key)
        assertEquals(mixed, restored)
        val encoded = PendingInlineQuoteRequestCodec.encode(restored, key)
        assertEquals(frozen, encoded)
        assertFalse(encoded.contains("truncate"))
        for (forbidden in listOf("author", "hash_check")) assertFalse(encoded.contains(forbidden))
    }

    @Test
    fun `v2 rejects unknown mismatched or empty body discriminants without reflecting the content`() {
        val sample = """{"type":"excerpt","bbcode":"selected text"}"""
        val valid = document.replace(""""version":1""", """"version":2""")
            .replace(""""truncate":false""", """"body":$sample""")
        assertEquals(
            QuoteBody.Excerpt("selected text"), PendingInlineQuoteRequestCodec.decode(valid, key).quotes.single().body,
        )
        for (bad in listOf(
            """{}""", """{"type":"other","bbcode":"selected text"}""", """{"type":"excerpt"}""",
            """{"type":"excerpt","bbcode":" "}""", """{"type":"excerpt","bbcode":123}""",
            """{"type":excerpt,"bbcode":"selected text"}""", """{"type":"full","bbcode":"selected text"}""",
        )) {
            val error = assertThrows(UnreadableInlineQuoteRequestException::class.java) {
                PendingInlineQuoteRequestCodec.decode(valid.replace(sample, bad), key)
            }
            assertEquals("Invalid pending inline quote request", error.message)
        }
    }

    @Test
    fun `UTF-8 excerpt and serialized request have independent write budgets`() {
        val atLimit = "é".repeat(QuoteBody.MAX_EXCERPT_BYTES / 2)
        val quote = PendingInlineQuoteRequest.Quote(101, 2, body = QuoteBody.Excerpt(atLimit))
        val valid = PendingInlineQuoteRequest(23, 35421, listOf(quote))
        val encoded = PendingInlineQuoteRequestCodec.encode(valid, key)
        assertEquals(valid, PendingInlineQuoteRequestCodec.decode(encoded, key))
        val oversized = PendingInlineQuoteRequest(
            23, 35421, listOf(quote.copy(body = QuoteBody.Excerpt(atLimit + "é"))),
        )
        val batch = PendingInlineQuoteRequest(23, 35421, (101..109).map { quote.copy(numreponse = it) })
        assertThrows(IOException::class.java) { PendingInlineQuoteRequestCodec.encode(oversized, key) }
        assertThrows(IOException::class.java) { PendingInlineQuoteRequestCodec.encode(batch, key) }
        assertThrows(UnreadableInlineQuoteRequestException::class.java) {
            PendingInlineQuoteRequestCodec.decode(encoded.replace(atLimit, atLimit + "é"), key)
        }
    }

    @Test
    fun `MP scope round trips with required page and reference and rejects public keys`() {
        val request = PendingInlineQuoteRequest.privateMessage(42, listOf(
            PendingInlineQuoteRequest.Quote(101, 2, 0),
            PendingInlineQuoteRequest.Quote(202, 4, 7, QuoteBody.Excerpt("MP")),
        ))
        val raw = """{"version":2,"scope":{"type":"private_message","cat":null,"post":42},"quotes":[""" +
            """{"numreponse":101,"page":2,"ref":0,"body":{"type":"full","bbcode":null}},""" +
            """{"numreponse":202,"page":4,"ref":7,"body":{"type":"excerpt","bbcode":"MP"}}]}"""
        val restored = PendingInlineQuoteRequestCodec.decode(raw, request.key)
        assertEquals(request, restored)
        assertEquals(raw, PendingInlineQuoteRequestCodec.encode(restored, request.key))
        assertEquals("mpreply:42", request.key)
        val legacyMp = document.replace("topic","private_message").replace(""""cat":23,""", "")
            .replace("35421", "42").replace(""""ref":null""", """"ref":7""").replace("false", "true")
        assertEquals(QuoteBody.Full, PendingInlineQuoteRequestCodec.decode(legacyMp, request.key).quotes.single().body)
        for (bad in listOf(raw.replace("\"page\":2", "\"page\":0"),
            raw.replace("\"ref\":0", "\"ref\":null"), raw.replace("\"page\":2,", ""))) {
            assertThrows(UnreadableInlineQuoteRequestException::class.java) {
                PendingInlineQuoteRequestCodec.decode(bad, request.key)
            }
        }
        assertThrows(UnreadableInlineQuoteRequestException::class.java) {
            PendingInlineQuoteRequestCodec.decode(raw, key)
        }
        assertThrows(UnreadableInlineQuoteRequestException::class.java) {
            PendingInlineQuoteRequestCodec.decode(document, request.key)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PendingInlineQuoteRequest.privateMessage(42, listOf(PendingInlineQuoteRequest.Quote(101, 1)))
        }
    }

    @Test
    fun `decoder keeps first occurrence and selection order`() {
        val raw = document.replace(
            "\"quotes\":[", "\"quotes\":[{\"numreponse\":101,\"page\":3,\"ref\":4,\"truncate\":true},",
        )
        val request = PendingInlineQuoteRequestCodec.decode(raw, key)
        assertEquals(listOf(PendingInlineQuoteRequest.Quote(101, 3, 4, QuoteBody.Beginning)), request.quotes)
    }

    @Test
    fun `M7 additive unknown fields are ignored at every depth while version remains strict`() {
        val extended = document.replace("\"version\":1", "\"extra\":true,\"version\":1")
            .replace("\"cat\":23", "\"futureScope\":{},\"cat\":23")
            .replace("\"page\":2", "\"futureQuote\":[1],\"page\":2")
        assertEquals(PendingInlineQuoteRequestCodec.decode(document, key),
            PendingInlineQuoteRequestCodec.decode(extended, key))
        assertThrows(UnreadableInlineQuoteRequestException::class.java) {
            PendingInlineQuoteRequestCodec.decode(extended.replace("\"version\":1", "\"version\":2"), key)
        }
    }

    @Test
    fun `malformed unknown or mismatched documents fail with a content free error`() {
        val invalid = listOf(
            "not json", "null", "{}", document.replace("\"version\":1", "\"version\":2"),
            document.replace("\"version\":1,", ""), document.replace("topic", "private"),
            document.replace("\"cat\":23", "\"cat\":0"), document.replace("\"post\":35421", "\"post\":0"),
            document.replace("\"numreponse\":101", "\"numreponse\":0"),
            document.replace("\"page\":2", "\"page\":0"), document.replace("\"ref\":null", "\"ref\":-1"),
            document.replace("{\"numreponse\":101,\"page\":2,\"ref\":null,\"truncate\":false}", ""),
        )
        for (raw in invalid) {
            val error = assertThrows(UnreadableInlineQuoteRequestException::class.java) {
                PendingInlineQuoteRequestCodec.decode(raw, key)
            }
            assertEquals("Invalid pending inline quote request", error.message)
        }
        for (otherKey in listOf("reply:13:35421", "reply:23:35395", "mpnew")) {
            assertThrows(UnreadableInlineQuoteRequestException::class.java) {
                PendingInlineQuoteRequestCodec.decode(document, otherKey)
            }
            val request = PendingInlineQuoteRequestCodec.decode(document, key)
            assertThrows(IOException::class.java) { PendingInlineQuoteRequestCodec.encode(request, otherKey) }
        }
    }
}
