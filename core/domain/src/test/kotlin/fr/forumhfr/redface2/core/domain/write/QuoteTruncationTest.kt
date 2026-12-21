package fr.forumhfr.redface2.core.domain.write

import fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest
import fr.forumhfr.redface2.core.domain.editor.editorQuoteBlocks
import fr.forumhfr.redface2.core.domain.editor.isDeliveredIn
import fr.forumhfr.redface2.core.model.write.QuoteBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class QuoteTruncationTest {
    @Test
    fun `full materialization preserves balanced quotes and exterior whitespace`() {
        val prefill = " \n[QuoteMsg=10,1,5]abc [quotemsg=7]def[/quotemsg][/QuoteMsg]\r\n "

        assertEquals(prefill, materializeQuoteBody(prefill, 10, QuoteBody.Full))
    }

    @Test
    fun `full materialization closes an orphaned outer quote without changing its number`() {
        val prefill = "[quotemsg=10,1,5]abc [quotemsg=7,1,2] def[/QuoteMsg]\n "
        val wrongPost = PendingInlineQuoteRequest(23, 42, listOf(PendingInlineQuoteRequest.Quote(7, 1)))

        val materialized = materializeQuoteBody(prefill, 7, QuoteBody.Full)

        assertEquals("$prefill[/quotemsg]", materialized)
        assertEquals(10, editorQuoteBlocks(materialized, outerOnly = true).single().identity.first)
        assertFalse(wrongPost.isDeliveredIn(materialized, materialized))
    }

    @Test
    fun `full materialization closes two orphaned quote openings`() {
        val prefill = "[QuoteMsg=10,1,5]abc [quotemsg=7]def"

        assertEquals("$prefill[/quotemsg][/quotemsg]", materializeQuoteBody(prefill, 10, QuoteBody.Full))
    }

    @Test
    fun `full materialization preserves an extra closing tag`() {
        val prefill = "[quotemsg=10]abc[/quotemsg][/QuoteMsg] "

        assertEquals(prefill, materializeQuoteBody(prefill, 10, QuoteBody.Full))
    }

    @Test
    fun `beginning materialization closes an orphaned outer quote before truncating`() {
        val prefill = "[quotemsg=10]abc [quotemsg=7]def[/quotemsg]"
        val long = "[quotemsg=10]${"mot ".repeat(200)}[quotemsg=7]def[/quotemsg]"

        assertEquals("$prefill\n [/quotemsg]", materializeQuoteBody("$prefill\n ", 10, QuoteBody.Beginning))
        val beginning = materializeQuoteBody(long, 10, QuoteBody.Beginning)
        val truncated = editorQuoteBlocks(beginning, outerOnly = true).single()
        assertEquals(10, truncated.identity.first)
        assertTrue(truncated.identity.second.endsWith(" [...]"))
    }

    @Test
    fun `excerpt materialization keeps the outer quote of a malformed prefill`() {
        val prefill = "[quotemsg=10]abc [quotemsg=7]def[/quotemsg]"

        assertEquals("[quotemsg=10]part[/quotemsg]", materializeQuoteBody(prefill, 10, QuoteBody.Excerpt("part")))
        assertThrows(IllegalStateException::class.java) {
            materializeQuoteBody(prefill, 7, QuoteBody.Excerpt("part"))
        }
    }

    @Test
    fun `replacement preserves the exact outer shell and exterior whitespace`() {
        val shell = " \n[QuoteMsg=101,opaque,7]full [quotemsg=202]nested[/quotemsg][/QuoteMsg]\r\n "
        assertEquals(
            " \n[QuoteMsg=101,opaque,7][spoiler]part[/spoiler][/QuoteMsg]\r\n ",
            replaceQuoteBody(shell, 101, "[spoiler]part[/spoiler]"),
        )
    }

    @Test
    fun `replacement folds split server quotes into one quote for the selection`() {
        val opening = "[quotemsg=2808603,4744,1214571]"
        val shell = " \n${opening}Message de test avant la citation.[/quotemsg]\n\n" +
            "$opening\n[quote]Une citation simple avec [b]du gras[/b].[/quote] suite[/quotemsg]\n "

        assertEquals(
            " \n[quotemsg=2808603,4744,1214571][b]du gras[/b][/quotemsg]\n ",
            replaceQuoteBody(shell, 2808603, "[b]du gras[/b]"),
        )
    }

    @Test
    fun `replacement accepts an empty first quote followed by a nonempty quote`() {
        val shell = "[quotemsg=101][/quotemsg][quotemsg=101]un deux trois quatre[/quotemsg]"

        assertEquals("[quotemsg=101]deux[/quotemsg]", replaceQuoteBody(shell, 101, "deux"))
        assertEquals("[quotemsg=101]un deux [...][/quotemsg]", truncateQuote(shell, limit = 8))
    }

    @Test
    fun `different quote openings are rejected even for the same post`() {
        val first = "[quotemsg=101,4,9]un deux trois[/quotemsg]"
        for (opening in listOf("[quotemsg=202,4,9]", "[quotemsg=101,5,9]", "[QuoteMsg=101,4,9]")) {
            val shell = "$first\n${opening}quatre cinq[/quotemsg]"

            assertThrows(IllegalStateException::class.java) { replaceQuoteBody(shell, 101, "part") }
            assertEquals(shell, truncateQuote(shell, limit = 8))
        }
    }

    @Test
    fun `text between quote blocks is rejected`() {
        val shell = "[quotemsg=101]un deux trois[/quotemsg]\ntext\n[quotemsg=101]quatre cinq[/quotemsg]"

        assertThrows(IllegalStateException::class.java) { replaceQuoteBody(shell, 101, "part") }
        assertEquals(shell, truncateQuote(shell, limit = 8))
    }

    @Test
    fun `split quote with an ambiguous closing tag is rejected`() {
        for (tag in listOf("[/ quotemsg]", "[/\tQUOTEMSG ]", "[/\u00A0quotemsg]", "[/quotemsg ]")) {
            val shell = "[quotemsg=101]A$tag[/quotemsg][quotemsg=101]B suite[/quotemsg]"

            assertEquals(tag, shell, truncateQuote(shell, limit = 17))
            assertThrows(tag, IllegalStateException::class.java) { replaceQuoteBody(shell, 101, "part") }
        }
    }

    @Test
    fun `split quote with an ambiguous opening tag is rejected`() {
        val tags = listOf(
            "[ quotemsg=202]", "[\tQUOTEMSG =202]", "[ quotemsg]", "[quotemsg =202]",
            "[\nQUOTEMSG =202]", "[ QUOTEMSG=202,\n1]", "[ quotemsg=202,\r1]", "[ quotemsg=202,[b]",
        )
        for (tag in tags) {
            val shell = "[quotemsg=101]A$tag[/quotemsg][quotemsg=101]B suite[/quotemsg]"

            assertEquals(tag, shell, truncateQuote(shell, limit = 8))
            assertThrows(tag, IllegalStateException::class.java) { replaceQuoteBody(shell, 101, "part") }
        }
    }

    @Test
    fun `single quote with an ambiguous tag is rejected`() {
        for (tag in listOf("[/ quotemsg]", "[ QUOTEMSG=202]")) {
            val shell = "[quotemsg=101]A$tag B suite[/quotemsg]"

            assertEquals(tag, shell, truncateQuote(shell, limit = 8))
            assertThrows(tag, IllegalStateException::class.java) { replaceQuoteBody(shell, 101, "part") }
        }
    }

    @Test
    fun `spaced quotemsg variants are rejected in single and split quotes`() {
        for (tag in listOf("[ /quotemsg]", "[ / quotemsg]", "[/ quotemsg=101]", "[ quotemsg=101]")) {
            val single = "[quotemsg=101]A$tag B suite[/quotemsg]"
            val split = "[quotemsg=101]A$tag[/quotemsg][quotemsg=101]B suite[/quotemsg]"

            for (shell in listOf(single, split)) {
                assertEquals(tag, shell, truncateQuote(shell, limit = 8))
                assertThrows(tag, IllegalStateException::class.java) { replaceQuoteBody(shell, 101, "part") }
            }
        }
    }

    @Test
    fun `replacement rejects unusable server shells`() {
        val valid = "[quotemsg=101]body[/quotemsg]"
        val invalid = listOf(
            "", "[quotemsg=101] [/quotemsg]", "prefix $valid", "$valid suffix",
            "[quotemsg=101]body", "[quotemsg=101]body[quotemsg=bad][/quotemsg]",
            "$valid\n[quotemsg=101]without a closing tag",
            valid.replace("101", "202"),
        )
        invalid.forEach { shell ->
            assertThrows(IllegalStateException::class.java) {
                replaceQuoteBody(shell, 101, "part")
            }
        }
    }

    @Test
    fun `line breaks inside the server quote opening are rejected`() {
        for (lineBreak in listOf("\n", "\r", "\r\n")) {
            val shell = "[quotemsg=101,1,${lineBreak}7]body[/quotemsg]"

            assertThrows(IllegalStateException::class.java) {
                replaceQuoteBody(shell, 101, "part")
            }
            assertEquals(shell, truncateQuote(shell, limit = 2))
        }
    }

    @Test
    fun `an unterminated opening cannot absorb another opening tag`() {
        val malformed = "[quotemsg=101,1,7[quotemsg=202,2,8]texte[/quotemsg]"

        assertThrows(IllegalStateException::class.java) {
            replaceQuoteBody(malformed, 101, "part")
        }
        assertEquals(malformed, truncateQuote(malformed, limit = 2))
    }

    @Test
    fun `long quote truncates with the default limit and keeps the quote shell`() {
        val content = (1..120).joinToString(separator = " ") { "mot" }
        val bbcode = "[quotemsg=101,4,9]$content[/quotemsg]"

        val truncated = truncateQuote(bbcode)

        assertTrue(truncated.startsWith("[quotemsg=101,4,9]"))
        assertTrue(truncated.endsWith(" [...][/quotemsg]"))
        assertTrue(truncated.length < bbcode.length)
        assertEquals(listOf(101), QuotedNumreponses.fromBbcode(truncated))
    }

    @Test
    fun `short quote is returned unchanged`() {
        val bbcode = "[quotemsg=101]texte court[/quotemsg]"

        assertEquals(bbcode, truncateQuote(bbcode, limit = 300))
    }

    @Test
    fun `truncation counts both quote bodies and keeps a paragraph break between them`() {
        val bbcode = "[quotemsg=101]un deux[/quotemsg]\n\n[quotemsg=101]trois quatre cinq[/quotemsg]"

        assertEquals(
            "[quotemsg=101]un deux\n\ntrois [...][/quotemsg]",
            truncateQuote(bbcode, limit = 15),
        )
        assertEquals(bbcode, truncateQuote(bbcode))
    }

    @Test(timeout = 1_000)
    fun `truncation bounds the scan of two long plain text quote blocks`() {
        val firstBlock = "a".repeat(200_000)
        val secondBlock = "b".repeat(200_000)
        val bbcode = "[quotemsg=101]$firstBlock[/quotemsg]\n[quotemsg=101]$secondBlock[/quotemsg]"

        assertEquals(
            "[quotemsg=101]${firstBlock.take(DEFAULT_TRUNCATED_QUOTE_LIMIT)} [...][/quotemsg]",
            truncateQuote(bbcode),
        )
    }

    @Test
    fun `truncation cuts on a word boundary`() {
        val bbcode = "[quotemsg=101]un deux trois quatre[/quotemsg]"

        assertEquals(
            "[quotemsg=101]un deux trois [...][/quotemsg]",
            truncateQuote(bbcode, limit = 14),
        )
    }

    @Test
    fun `truncation closes a formatting tag opened at the cut`() {
        val bbcode = "[quotemsg=101][b]un deux trois quatre[/b] fin[/quotemsg]"

        assertEquals(
            "[quotemsg=101][b]un deux[/b] [...][/quotemsg]",
            truncateQuote(bbcode, limit = 8),
        )
    }

    @Test
    fun `truncation excludes a nested quotemsg fragment opened at the cut`() {
        val bbcode = "[quotemsg=101]avant [quotemsg=202]un deux trois quatre[/quotemsg] après[/quotemsg]"

        assertEquals(
            "[quotemsg=101]avant [...][/quotemsg]",
            truncateQuote(bbcode, limit = 12),
        )
    }

    @Test
    fun `malformed quote is returned unchanged`() {
        val bbcode = "[quotemsg=101]sans fermeture"

        assertEquals(bbcode, truncateQuote(bbcode, limit = 5))
        val split = "[quotemsg=101]premier bloc[/quotemsg]\n$bbcode"
        assertEquals(split, truncateQuote(split, limit = 5))
    }

    @Test(timeout = 1_000)
    fun `many unterminated spaced quote openings are rejected promptly`() {
        val bbcode = "[quotemsg=101]" + "[ quotemsg=\n".repeat(20_000)

        assertEquals(bbcode, truncateQuote(bbcode))
    }

    @Test
    fun `truncation is idempotent`() {
        val bbcode = "[quotemsg=101]un deux trois quatre[/quotemsg]"
        val once = truncateQuote(bbcode, limit = 14)

        assertEquals(once, truncateQuote(once, limit = 14))
    }

    @Test
    fun `truncation never splits a URL`() {
        val bbcode = "[quotemsg=1]voir https://example.com/page ensuite[/quotemsg]"

        assertEquals(
            "[quotemsg=1]voir [...][/quotemsg]",
            truncateQuote(bbcode, limit = 12),
        )
    }

    @Test
    fun `keeps a perso smiley atomic`() {
        val bbcode = "[quotemsg=1]bravo [:lol] la suite[/quotemsg]"

        assertEquals(
            "[quotemsg=1]bravo [...][/quotemsg]",
            truncateQuote(bbcode, limit = 8),
        )
    }

    @Test
    fun `keeps a builtin smiley atomic`() {
        val bbcode = "[quotemsg=1]bravo :bounce: la suite[/quotemsg]"

        assertEquals(
            "[quotemsg=1]bravo [...][/quotemsg]",
            truncateQuote(bbcode, limit = 8),
        )
    }

    @Test
    fun `does not treat a clock-format colon pair as a smiley`() {
        // `:30:` inside `12:30:00` must not be swallowed as a builtin smiley atom, which would
        // push the cut back before the digits.
        val bbcode = "[quotemsg=1]12:30:00 ce soir[/quotemsg]"

        assertEquals(
            "[quotemsg=1]12:30 [...][/quotemsg]",
            truncateQuote(bbcode, limit = 5),
        )
    }

    @Test
    fun `drops a url tag opened at the cut`() {
        val bbcode = "[quotemsg=1]avant [url]https://x.org/a/b[/url] après[/quotemsg]"

        assertEquals(
            "[quotemsg=1]avant [...][/quotemsg]",
            truncateQuote(bbcode, limit = 12),
        )
    }

    @Test
    fun `never splits a surrogate pair`() {
        val bbcode = "[quotemsg=1]abc😀def[/quotemsg]"

        assertEquals(
            "[quotemsg=1]abc😀 [...][/quotemsg]",
            truncateQuote(bbcode, limit = 4),
        )
    }

    @Test
    fun `a long quote ending with the marker is still truncated`() {
        val bbcode = "[quotemsg=1]un deux trois quatre [...][/quotemsg]"

        assertEquals(
            "[quotemsg=1]un deux [...][/quotemsg]",
            truncateQuote(bbcode, limit = 8),
        )
    }
}
