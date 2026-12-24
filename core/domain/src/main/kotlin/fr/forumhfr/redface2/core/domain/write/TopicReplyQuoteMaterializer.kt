package fr.forumhfr.redface2.core.domain.write

import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.model.write.QuoteSelection
import fr.forumhfr.redface2.core.model.write.ReplyContext
import fr.forumhfr.redface2.core.model.write.ReplyForm
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Topic-only multi-quote materialiser (#291), promoted to a shared collaborator for the Postage
 * wave (#604 lot 2, cadrage Codex : ONE implementation of « fetch N quote forms + concat + ride
 * the first form's hash », consumed by both the full-screen editor and the quick-reply sheet).
 *
 * The quote form fetch (#146) returns ONE `[quotemsg]` prefill per `numrep`, so additional quoted
 * posts are fetched by replaying the same contract with `quotedNumreponse` swapped, then
 * concatenated into the first form's [ReplyForm.initialContent] in selection order. Client-side
 * only: HFR never sees a multi-numrep request, and the submit still rides the FIRST form's
 * `hash_check`/hidden fields (per-session, not per-post).
 *
 * Sequential on purpose: N is tiny (a handful of posts), order must be deterministic, and a failed
 * extra fails the whole fetch — silently dropping a quote the user explicitly selected would be
 * worse than the retryable form-fetch error.
 *
 * This collaborator is deliberately topic-specific. Its extra-quote fetches omit `ref` because the
 * topic contract was proven live with `numrep` alone. Private-message quote URLs have only been
 * observed with their page-local `ref`; they require a separate materialiser that consumes each
 * selection's full `QuoteLocator` instead of copying this fallback.
 */
@Singleton
class TopicReplyQuoteMaterializer @Inject constructor(
    private val replyRepository: ReplyRepository,
) {

    /** Fetch the first submission form, materializing each requested body in selection order. */
    suspend fun fetchFormWithQuotes(context: ReplyContext, selections: List<QuoteSelection>): ReplyForm {
        val form = replyRepository.fetchReplyForm(context)
        val numreponse = context.quotedNumreponse ?: return form
        val first = selections.firstOrNull()
        require(first == null || first.numreponse == numreponse) { "Quote context and selection differ" }
        val prefill = materializeQuoteBody(form.initialContent, numreponse, first?.body ?: QuoteBody.Full)
        val content = if (selections.size <= 1) prefill else batchContent(context, selections, prefill)
        return form.copy(initialContent = content)
    }

    private suspend fun batchContent(
        context: ReplyContext,
        selections: List<QuoteSelection>,
        prefill: String,
    ): String = buildList {
        add(if (selections.first().body is QuoteBody.Excerpt) prefill else prefill.trimEnd())
        selections.drop(1).forEach { selection ->
            // Topic quotes resolve by numrep alone. Private messages keep their page and ref.
            val extra = replyRepository.fetchReplyForm(
                context.copy(quotedNumreponse = selection.numreponse, quoteRef = null),
            )
            val body = materializeQuoteBody(extra.initialContent, selection.numreponse, selection.body)
            add(if (selection.body is QuoteBody.Excerpt) body else body.trimEnd())
        }
    }.joinToString("\n\n", postfix = "\n\n")
}
