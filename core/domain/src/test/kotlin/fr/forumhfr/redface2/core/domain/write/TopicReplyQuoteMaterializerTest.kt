package fr.forumhfr.redface2.core.domain.write

import fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest
import fr.forumhfr.redface2.core.domain.editor.isDeliveredIn
import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.model.write.QuoteLocator
import fr.forumhfr.redface2.core.model.write.QuoteSelection
import fr.forumhfr.redface2.core.model.write.ReplyContext
import fr.forumhfr.redface2.core.model.write.ReplyForm
import fr.forumhfr.redface2.core.model.write.ReplyFormOptions
import fr.forumhfr.redface2.core.model.write.ReplySubmitResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * #604 lot 2 / #1074 — the topic multi-quote materialisation (promoted verbatim from
 * PostEditorViewModel's #291 private path). Pinned contracts: selection order preserved, extras
 * fetched with quoteRef nulled, submit rides the FIRST form (hash/hidden fields), a blank prefill
 * fails the whole fetch, and a no-extra / non-quote context is a plain single fetch.
 */
class TopicReplyQuoteMaterializerTest {

    @Test
    fun `no extras - the first form is returned untouched`() = runBlocking {
        val repository = RecordingReplyRepository()
        val materializer = TopicReplyQuoteMaterializer(repository)

        val form = materializer.fetchFormWithQuotes(quoteContext(quotedNumreponse = 101), emptyList())

        assertEquals("[quotemsg=101]un[/quotemsg]", form.initialContent)
        assertEquals(1, repository.fetchedNumreponses.size)
    }

    @Test
    fun `extras are appended in selection order with quoteRef nulled`() = runBlocking {
        val repository = RecordingReplyRepository()
        val materializer = TopicReplyQuoteMaterializer(repository)

        val form = materializer.fetchFormWithQuotes(
            quoteContext(quotedNumreponse = 101, quoteRef = 7),
            selections = listOf(selection(101), selection(303), selection(202)),
        )

        assertEquals(
            "[quotemsg=101]un[/quotemsg]\n\n[quotemsg=303]un[/quotemsg]\n\n[quotemsg=202]un[/quotemsg]\n\n",
            form.initialContent,
        )
        // Topic-only rule: first fetch keeps quoteRef; every extra resolves by numrep alone.
        assertEquals(listOf(101 to 7, 303 to null, 202 to null), repository.fetchedNumreponses)
        // The merged form still rides the FIRST form's hash.
        assertEquals("hash-101", form.hashCheck)
    }

    @Test
    fun `a malformed full quote in the middle stays separate from its neighbors`() = runBlocking {
        val malformed = "[quotemsg=202,1,5]abc [quotemsg=7,1,2] def[/quotemsg]"
        val repository = RecordingReplyRepository(prefills = mapOf(202 to malformed))
        val materializer = TopicReplyQuoteMaterializer(repository)
        val selections = listOf(selection(101), selection(202), selection(303))
        val request = PendingInlineQuoteRequest(23, 35421, selections.map {
            PendingInlineQuoteRequest.Quote(it.numreponse, it.locator.page)
        })

        val form = materializer.fetchFormWithQuotes(quoteContext(quotedNumreponse = 101), selections)

        val expected = "[quotemsg=101]un[/quotemsg]\n\n$malformed[/quotemsg]\n\n[quotemsg=303]un[/quotemsg]\n\n"
        assertEquals(expected, form.initialContent)
        assertTrue(request.isDeliveredIn(form.initialContent, form.initialContent))
    }

    @Test
    fun `a blank extra prefill fails the whole fetch`() {
        val repository = RecordingReplyRepository(blankFor = setOf(202))
        val materializer = TopicReplyQuoteMaterializer(repository)

        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                materializer.fetchFormWithQuotes(
                    quoteContext(quotedNumreponse = 101),
                    selections = listOf(selection(101), selection(202)),
                )
            }
        }
    }

    @Test
    fun `a blank SINGLE-quote prefill fails the fetch instead of posting without the quote - 583`() {
        // #583 — the single-quote path used to return the form untouched : a 200-OK response with
        // a BLANK prefill silently posted the reply WITHOUT its quote block (HFR resolves the
        // prefill by numrep alone — page/p ignored, contract proven live 2026-07-12). It must fail
        // like the multi-quote path does, keeping the caller's retryable error.
        val repository = RecordingReplyRepository(blankFor = setOf(101))
        val materializer = TopicReplyQuoteMaterializer(repository)

        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                materializer.fetchFormWithQuotes(quoteContext(quotedNumreponse = 101), emptyList())
            }
        }
    }

    @Test
    fun `a non-quote context ignores extras`() = runBlocking {
        val repository = RecordingReplyRepository()
        val materializer = TopicReplyQuoteMaterializer(repository)

        val form = materializer.fetchFormWithQuotes(
            ReplyContext(cat = 23, subcat = 401, topicId = 35421, page = 3),
            selections = listOf(selection(202)),
        )

        assertEquals("", form.initialContent)
        assertEquals(1, repository.fetchedNumreponses.size)
    }

    @Test
    fun `mixed batch materializes each requested body and keeps the first form`() = runBlocking {
        val serverBody = "long body ".repeat(40)
        val repository = RecordingReplyRepository(serverBody = serverBody)
        val materializer = TopicReplyQuoteMaterializer(repository)

        val form = materializer.fetchFormWithQuotes(
            quoteContext(quotedNumreponse = 101, quoteRef = 7),
            listOf(selection(101), selection(202, QuoteBody.Beginning), selection(101, QuoteBody.Excerpt("part"))),
        )

        val full = "[quotemsg=101]$serverBody[/quotemsg]"
        val beginning = truncateQuote("[quotemsg=202]$serverBody[/quotemsg]")
        assertEquals("$full\n\n$beginning\n\n[quotemsg=101]part[/quotemsg]\n\n", form.initialContent)
        assertEquals("hash-101", form.hashCheck)
        assertEquals(listOf(101 to 7, 202 to null, 101 to null), repository.fetchedNumreponses)
    }

    private fun selection(numreponse: Int, body: QuoteBody = QuoteBody.Full) =
        QuoteSelection(QuoteLocator(3, numreponse, null), "Alice", "", body)

    private fun quoteContext(quotedNumreponse: Int, quoteRef: Int? = null): ReplyContext = ReplyContext(
        cat = 23,
        subcat = 401,
        topicId = 35421,
        page = 3,
        quotedNumreponse = quotedNumreponse,
        quoteRef = quoteRef,
    )
}

private class RecordingReplyRepository(
    private val blankFor: Set<Int> = emptySet(),
    private val serverBody: String = "un",
    private val prefills: Map<Int, String> = emptyMap(),
) : ReplyRepository {
    val fetchedNumreponses = mutableListOf<Pair<Int?, Int?>>()

    override suspend fun fetchReplyForm(context: ReplyContext): ReplyForm {
        fetchedNumreponses += context.quotedNumreponse to context.quoteRef
        val numreponse = context.quotedNumreponse
        val prefill = when {
            numreponse == null -> ""
            numreponse in blankFor -> "   "
            else -> prefills[numreponse] ?: "[quotemsg=$numreponse]$serverBody[/quotemsg]"
        }
        return ReplyForm(
            hashCheck = "hash-${numreponse ?: 0}",
            sujet = "sujet",
            hiddenFields = emptyMap(),
            isAnonymous = false,
            initialContent = prefill,
        )
    }

    override suspend fun submitReply(
        context: ReplyContext,
        form: ReplyForm,
        bbcodeContent: String,
        options: ReplyFormOptions,
    ): ReplySubmitResult = ReplySubmitResult.Success(refreshUrl = null, targetPage = null)
}
