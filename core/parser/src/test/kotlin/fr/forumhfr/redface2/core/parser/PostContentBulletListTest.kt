package fr.forumhfr.redface2.core.parser

import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.postContentPlainText
import org.jsoup.Jsoup
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PostContentBulletListTest {
    private val parser = PostContentParser()
    private val dev by lazy { fixture("topic_dev_129_bullets") }
    private val intro by lazy { checkNotNull(dev.selectFirst("#para2809533 p")) }
    private val list by lazy { checkNotNull(dev.selectFirst("#para2809533 ul")) }
    private val orphan by lazy { dev.select("#para2809533 p")[1].nextSibling() as TextNode }

    @Test
    fun `DEV 129 preserves the empty line before Dites and the smiley paragraph in both posts`() {
        val first = parser.parse(dev.selectFirst("#para2809533")).ast
        val second = parser.parse(dev.selectFirst("#para2809522")).ast
        for (post in listOf(first, second)) {
            assertEquals(3, post.blocks.size)
            val paragraphs = post.blocks.map { it as PostBlock.Paragraph }
            assertEquals(listOf(false, true, false), paragraphs.map { it.isBulletList })
            assertEquals(0, paragraphs.first().blanks())
            assertTrue(paragraphs.last().inlines.last() is PostInline.Smiley)
        }
        assertEquals(1, (first.blocks[1] as PostBlock.Paragraph).blanks())
        assertEquals(0, (second.blocks[1] as PostBlock.Paragraph).blanks())
        val firstText = postContentPlainText(first)
        assertTrue(firstText.contains("Forum.\n• Messages"))
        assertTrue(firstText.contains("rien ne change.\n\nDites si"))
        assertTrue(firstText.endsWith("du message.\n\n[:scorpio-:3]"))
        val secondText = postContentPlainText(second)
        assertTrue(secondText.contains("aperçu.\n• Style"))
        assertTrue(secondText.contains("« Gras ».\nC'est dans"))
        assertTrue(secondText.contains("rien ne change.\n\nDites quel"))
        assertTrue(secondText.endsWith("à lire.\n\n[:moonblood7:2]"))
    }

    @Test
    fun `orphan spaces and leading breaks add independently at list boundaries`() {
        val direct = dev.select("#para2809522 p")[1]
        val leading = dev.select("#para2809533 p")[1]
        fun gap(vararg nodes: Node): Int {
            val blocks = parsed(*nodes)
            assertEquals(2, blocks.size)
            return (blocks.first() as PostBlock.Paragraph).blanks()
        }
        assertEquals(0, gap(intro, list))
        assertEquals(1, gap(intro, orphan, list))
        assertEquals(0, gap(list, direct))
        assertEquals(1, gap(list, leading))
        assertEquals(1, gap(list, orphan, direct))
        assertEquals(2, gap(list, orphan, leading))
        assertEquals(1, gap(list, orphan, list))
        val history = checkNotNull(fixture("topic_page_multipage").selectFirst("ul")?.previousElementSibling())
        // The last br closes the paragraph. The preceding br opens the line occupied by NBSP.
        assertEquals(1, gap(history, list))
    }

    @Test
    fun `an empty list leaves the surrounding paragraphs on the legacy inline path`() {
        val leading = dev.select("#para2809533 p")[1]
        val empty = list.clone().empty()
        val expected = parsed(intro) + parsed(leading)
        assertEquals(expected, parsed(intro, orphan, empty, leading))
    }

    @Test
    fun `top level breaks and blank paragraphs count as blank lines beside lists`() {
        val br = checkNotNull(intro.selectFirst("br"))
        val text = intro.childNodes().filterIsInstance<TextNode>().last()
        val blocks = parsed(text, br, br, list, br, text)
        assertEquals(3, blocks.size)
        assertEquals(1, (blocks[0] as PostBlock.Paragraph).blanks())
        assertEquals(1, (blocks[1] as PostBlock.Paragraph).blanks())
        assertEquals(blocks.drop(1), parsed(list, list.clone().empty(), br, text))

        val empty = intro.clone().empty()
        val direct = dev.select("#para2809522 p")[1]
        assertEquals(0, (parsed(intro, empty, list).first() as PostBlock.Paragraph).blanks())
        assertEquals(0, (parsed(list, empty, direct).first() as PostBlock.Paragraph).blanks())
        val blanks = listOf(empty.clone().appendChild(orphan.clone()), empty.clone().appendChild(br.clone()))
        for (blank in blanks) {
            assertEquals(1, (parsed(intro, blank, list).first() as PostBlock.Paragraph).blanks())
            assertEquals(1, (parsed(list, blank, direct).first() as PostBlock.Paragraph).blanks())
            assertEquals(1, (parsed(list, blank, list).first() as PostBlock.Paragraph).blanks())
        }
    }

    @Test
    fun `copy consumes gallery edge breaks after a list but keeps the linked image target`() {
        val page = fixture("topic_page_multipage")
        val post = parser.parse(checkNotNull(page.selectFirst("#para520052"))).ast
        val copy = postContentPlainText(post)
        assertTrue(copy.contains("• puces\nhttp://www.google.fr\n\n"))
    }

    @Test
    fun `post and quote edges and non paragraph neighbours never add blank lines`() {
        val page = fixture("topic_page_multipage")
        val image = checkNotNull(page.selectFirst("#para520052 ul + p img"))
        val imageParagraph = intro.clone().empty().appendChild(image.clone())
        val code = checkNotNull(page.selectFirst("table.code"))
        val quote = checkNotNull(page.selectFirst("table.citation")).clone()
        checkNotNull(quote.selectFirst("td")).empty().appendChild(list.clone()).appendChild(orphan.clone())
        val nested = (parsed(quote).single() as PostBlock.Quote).content.blocks.single()
        val standalone = parsed(orphan, list, orphan).single() as PostBlock.Paragraph
        assertTrue(standalone.isBulletList)
        assertEquals(0, standalone.blanks())
        assertEquals(standalone, nested)
        for (neighbour in listOf(quote, imageParagraph, code)) {
            val blocks = parsed(list, orphan, neighbour, orphan, list)
            assertEquals(3, blocks.size)
            assertEquals(standalone, blocks.first())
            assertEquals(standalone, blocks.last())
        }
    }

    @Test
    fun `all captured list bodies retain the legacy block count text and formatting`() {
        val fixtures = mapOf(
            "topic_page_multipage" to 6, "topic_poll_form_multi_bourse" to 42,
            "topic_redface2_p16" to 3, "topic_viewbbcode_dev" to 2,
            "transsearch_response_nonfilter_anon" to 2, "transsearch_response_nonfilter_auth" to 2,
            "write_locked_topic_page" to 4, "write_reply_locked_topic_forced_form" to 8,
        )
        for ((name, count) in fixtures) {
            val parents = fixture(name).select("ul").map { checkNotNull(it.parent()) }.distinct()
            val marked = parents.sumOf { parent ->
                // A transparent wrapper routes the captured list through the original inline parser.
                val legacy = parent.clone()
                legacy.children().filter { it.tagName() == "ul" }.forEach { it.wrap("<span></span>") }
                val blocks = parser.parse(parent).ast.blocks
                val unmarked = blocks.map { block ->
                    if (block !is PostBlock.Paragraph) block else block.copy(
                        inlines = block.inlines.dropLastWhile { it == PostInline.LineBreak },
                        isBulletList = false,
                    )
                }
                assertEquals(name, parser.parse(legacy).ast.blocks, unmarked)
                blocks.count { it is PostBlock.Paragraph && it.isBulletList }
            }
            assertEquals(name, count, marked)
        }
    }

    private fun PostBlock.Paragraph.blanks() = inlines.takeLastWhile { it == PostInline.LineBreak }.size

    private fun parsed(vararg nodes: Node): List<PostBlock> {
        val container = checkNotNull(dev.selectFirst("#para2809533")).clone().empty()
        nodes.forEach { container.appendChild(it.clone()) }
        return parser.parse(container).ast.blocks
    }

    private fun fixture(name: String) =
        Jsoup.parse(checkNotNull(javaClass.getResource("/fixtures/$name.html")).readText())
}
