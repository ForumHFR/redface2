package fr.forumhfr.redface2.core.parser.topic

import fr.forumhfr.redface2.core.parser.topic.ViewBbcodeParser.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewBbcodeParserTest {
    private val parser = ViewBbcodeParser()

    @Test
    fun `extracts the exact source of the rich post`() {
        assertEquals(Result.Found(RICH_SOURCE), parser.parse(fixture("rich")))
    }

    @Test
    fun `ignores the Cloudflare script and preserves the same rich source`() {
        assertEquals(Result.Found(RICH_SOURCE), parser.parse(fixture("rich_cloudflare")))
    }

    @Test
    fun `preserves trailing spaces and line breaks in the source`() {
        val expected = "Test \n[b]Test[/b] \n[i]Test[/i]\n" +
            "Img [url=https://rehost.diberie.com/Picture/Get/f/591697]" +
            "[img]https://rehost.diberie.com/Picture/Get/r/591697[/img][/url]"

        assertEquals(Result.Found(expected), parser.parse(fixture("trailing_spaces")))
    }

    @Test
    fun `normalizes CRLF and decodes entities in the legacy source`() {
        val html = fixture("legacy_crlf")
        val source = (parser.parse(html) as Result.Found).bbcode

        assertTrue(html.contains("\r\n"))
        assertFalse(source.contains('\r'))
        assertEquals(126, source.count { it == '\n' })
        assertTrue(source.startsWith("Bonjour à tous  :hello: \n\n"))
        assertTrue(source.contains("[g]PDA & organiseurs[/g]"))
        assertTrue(source.contains("topic \"blabla\""))
        assertTrue(source.contains("French vA00 => English A03"))
    }

    @Test
    fun `decodes entities once and preserves a leading newline`() {
        val rich = fixture("rich")
        val html = rich.substringBefore(RICH_INTRO) + "\n  &amp;lt; &lt; &amp;amp;  </textarea>" +
            rich.substringAfter("</textarea>")

        assertEquals(Result.Found("\n  &lt; < &amp;  "), parser.parse(html))
    }

    @Test
    fun `preserves leading blank lines while normalizing CRLF and decoding entities`() {
        val rich = fixture("rich")
        for ((prefix, expected) in listOf("\r\n" to "\n", "\r\n\r\n" to "\n\n", "&#10;" to "\n")) {
            val html = rich.replaceFirst(RICH_INTRO, prefix + RICH_INTRO)

            assertEquals(Result.Found(expected + RICH_SOURCE), parser.parse(html))
        }
    }

    @Test
    fun `recognizes the empty HFR source page as missing`() {
        assertEquals(Result.NotFound, parser.parse(fixture("not_found")))
    }

    @Test
    fun `recognizes the HFR access denied message`() {
        assertEquals(Result.AccessDenied, parser.parse(fixture("access_denied")))
    }

    @Test
    fun `rejects the invalid category body when parsed without the HTTP status`() {
        assertEquals(Result.UnexpectedPage, parser.parse(fixture("invalid_category")))
    }

    @Test
    fun `rejects duplicate or unclosed source fields`() {
        val html = fixture("rich")
        val duplicate = html.replace("</textarea>", "</textarea><textarea>Other text</textarea>")
        assertEquals(Result.UnexpectedPage, parser.parse(duplicate))
        assertEquals(Result.UnexpectedPage, parser.parse(html.substringBefore("</textarea>")))
    }

    @Test
    fun `rejects a textarea outside the source page and an unrelated empty body`() {
        val unrelatedForm = fixture("rich").replace("BBCode du message", "Éditer le message")
        assertEquals(Result.UnexpectedPage, parser.parse(unrelatedForm))
        assertEquals(Result.UnexpectedPage, parser.parse("<html><body></body></html>"))
    }

    @Test
    fun `rejects a textarea in the wrong cell even with the source header`() {
        val html = fixture("rich").replaceFirst("<textarea", "</td><td><textarea")

        assertEquals(Result.UnexpectedPage, parser.parse(html))
    }

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResourceAsStream("/fixtures/viewbbcode_$name.html"))
            .bufferedReader().use { it.readText() }

    private companion object {
        const val RICH_INTRO =
            "Message de test pour #1751 (citer une sélection en gardant la mise en forme), à ignorer."

        val RICH_SOURCE = """
            $RICH_INTRO

            [b]Gras[/b], [i]italique[/i], [u]souligné[/u], [strike]barré[/strike], [#ff0000]rouge[/#ff0000].
            [b]Gras avec [i]italique imbriqué[/i] et [u]souligné[/u][/b], puis [b]gras répété[/b] et [b]gras répété[/b].
            [#0000ff]Bleu avec [b]gras[/b] dedans[/#0000ff] et texte normal.

            Lien nu : https://github.com/ForumHFR/redface2
            Lien long : ${"https://github.com/ForumHFR/redface2/blob/main/docs/specs/" +
                "protocol-hfr.md#regle-critique-prefetch-non-authentifie"}
            Lien titré : [url=https://forumhfr.github.io/redface2/]la doc de Redface 2[/url]

            Image seule : [img]https://rehost.diberie.com/Picture/Get/r/591697[/img] puis du texte après.
            Image liée : ${"[url=https://rehost.diberie.com/Picture/Get/f/591697]" +
                "[img]https://rehost.diberie.com/Picture/Get/r/591697[/img][/url] entre deux textes."}

            Smileys : :D :o :jap: [:pierre_tramo] au milieu d'une phrase.

            [quotemsg=2808591,4735,1214571]Message C de test : posté après la suppression du dernier message lu.

            [:pierre_tramo][/quotemsg]
            [quote]Une citation simple avec [b]du gras[/b].[/quote]

            [spoiler]Un spoiler avec [i]de l'italique[/i].[/spoiler]

            [fixed]Texte   à chasse    fixe
              indenté[/fixed]

            [code]val x = 1 < 2 && 3 > 2[/code]

            Caractères : é à ç ù œ « guillemets » & < > " ' et    espaces    multiples.

            [:bidoo-one kenobi:2]
        """.trimIndent()
    }
}
