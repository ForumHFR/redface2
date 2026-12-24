package fr.forumhfr.redface2.core.data.flags

import fr.forumhfr.redface2.core.domain.coroutines.IoDispatcher
import fr.forumhfr.redface2.core.domain.flags.FavoritePositionResolver
import fr.forumhfr.redface2.core.model.Topic
import fr.forumhfr.redface2.core.model.TopicSummary
import fr.forumhfr.redface2.core.model.write.FlagAddContext
import fr.forumhfr.redface2.core.network.AnonymousTopicPageReader
import fr.forumhfr.redface2.core.parser.HfrParser
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

internal class AnonymousFavoritePositionResolver @Inject constructor(
    private val reader: AnonymousTopicPageReader,
    private val parser: HfrParser,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : FavoritePositionResolver {

    override suspend fun resolveLastPost(topic: TopicSummary): Result<FlagAddContext> = withContext(ioDispatcher) {
        runCatching {
            // replyCount excludes the opening post. The REST page count uses its own page size.
            val estimatedPage = topic.replyCount / ANONYMOUS_POSTS_PER_PAGE + 1
            val first = readPage(topic, estimatedPage)
            val last = if (first.totalPages > first.page) {
                readPage(topic, first.totalPages)
            } else {
                first
            }
            check(last.page == last.totalPages) { "Topic still has another page after the anonymous retry" }

            val latest = last.posts.lastOrNull()
            // A recap has ref 0 or no quote ref. If the last row has no valid page rank, fail
            // instead of moving the favourite to an earlier row that happens to have one.
            val rank = latest?.quoteRef?.takeIf { it in 1..ANONYMOUS_POSTS_PER_PAGE }
            check(latest != null && rank != null) { "Latest post has no valid page rank" }
            check(last.posts.none { (it.quoteRef ?: 0) > rank }) { "Last post has an inconsistent rank" }
            val globalRank = (last.page - 1L) * ANONYMOUS_POSTS_PER_PAGE + rank
            val listedPostCount = topic.replyCount + 1L
            check(globalRank >= listedPostCount) { "Latest post is older than the topic listing" }
            FlagAddContext(
                cat = topic.cat,
                subcat = topic.subcat,
                topicId = topic.topicId,
                page = last.page,
                numreponse = latest.numreponse,
                ref = rank,
                postIndex = globalRank.takeIf { it <= Int.MAX_VALUE }?.toInt(),
            )
        }.onFailure { if (it is CancellationException) throw it }
    }

    private suspend fun readPage(topic: TopicSummary, page: Int): Topic =
        parser.parseTopicPage(reader.readPage(topic.cat, topic.topicId, page)).also { parsed ->
            check(parsed.cat == topic.cat && parsed.post == topic.topicId) { "Unexpected anonymous topic" }
            check(parsed.page == page) { "Unexpected anonymous topic page" }
        }

    private companion object {
        const val ANONYMOUS_POSTS_PER_PAGE = 40
    }
}
