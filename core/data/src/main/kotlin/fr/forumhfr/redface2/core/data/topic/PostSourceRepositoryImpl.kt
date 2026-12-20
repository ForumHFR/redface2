package fr.forumhfr.redface2.core.data.topic

import fr.forumhfr.redface2.core.domain.coroutines.IoDispatcher
import fr.forumhfr.redface2.core.domain.error.HfrServerException
import fr.forumhfr.redface2.core.domain.topic.PostSourceRepository
import fr.forumhfr.redface2.core.domain.topic.PostSourceResult
import fr.forumhfr.redface2.core.network.HfrClient
import fr.forumhfr.redface2.core.parser.topic.ViewBbcodeParser
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class PostSourceRepositoryImpl @Inject constructor(
    private val client: HfrClient,
    private val parser: ViewBbcodeParser,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : PostSourceRepository {

    override suspend fun getPostSource(cat: Int, numreponse: Int): Result<PostSourceResult> =
        withContext(ioDispatcher) {
            try {
                val html = client.getPostSource(cat, numreponse)
                Result.success(parser.parse(html).toDomain())
            } catch (error: HfrServerException) {
                if (error.code == HTTP_NOT_FOUND) Result.success(PostSourceResult.NotFound)
                else Result.failure(error)
            } catch (error: IOException) {
                Result.failure(error)
            }
        }

    private fun ViewBbcodeParser.Result.toDomain(): PostSourceResult = when (this) {
        is ViewBbcodeParser.Result.Found -> PostSourceResult.Found(bbcode)
        ViewBbcodeParser.Result.NotFound -> PostSourceResult.NotFound
        ViewBbcodeParser.Result.AccessDenied -> PostSourceResult.AccessDenied
        ViewBbcodeParser.Result.UnexpectedPage -> PostSourceResult.UnexpectedPage
    }

    private companion object {
        const val HTTP_NOT_FOUND = 404
    }
}
