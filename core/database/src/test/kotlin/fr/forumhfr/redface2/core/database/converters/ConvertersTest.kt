package fr.forumhfr.redface2.core.database.converters

import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ConvertersTest {
    @Test
    fun `frozen page order and quoted authors re-encode byte-identical`() {
        val numbers = "[902,101]"
        val authors = """["Test User","Fictif"]"""
        val restoredNumbers = Converters.intListFromJson(numbers)
        val restoredAuthors = Converters.stringListFromJson(authors)

        assertEquals(listOf(902, 101), restoredNumbers)
        assertEquals(listOf("Test User", "Fictif"), restoredAuthors)
        assertEquals(numbers, Converters.intListToJson(restoredNumbers))
        assertEquals(authors, Converters.stringListToJson(restoredAuthors))
    }

    @Test
    fun `post and signature share the frozen content format while absent signatures stay SQL null`() {
        val frozen = """{"blocks":[{"type":"fr.forumhfr.redface2.core.model.PostBlock.Fixed","text":"été\nfin"}]}"""
        val content = Converters.postContentFromJson(frozen)
        val signature = Converters.nullablePostContentFromJson(frozen)

        assertEquals(PostContent(listOf(PostBlock.Fixed("été\nfin"))), content)
        assertEquals(content, signature)
        assertEquals(frozen, Converters.postContentToJson(content))
        assertEquals(frozen, Converters.nullablePostContentToJson(signature))
        assertNull(Converters.nullablePostContentFromJson(null))
        assertNull(Converters.nullablePostContentToJson(null))
    }

    @Test
    fun `unreadable cache columns fail the Room read even for an optional signature`() {
        val unknownBlock = """{"blocks":[{"type":"unknown"}]}"""
        assertThrows(SerializationException::class.java) { Converters.postContentFromJson(unknownBlock) }
        assertThrows(SerializationException::class.java) { Converters.nullablePostContentFromJson(unknownBlock) }
        assertThrows(SerializationException::class.java) { Converters.intListFromJson("[101,") }
        assertThrows(SerializationException::class.java) { Converters.stringListFromJson("[null]") }
    }
}
