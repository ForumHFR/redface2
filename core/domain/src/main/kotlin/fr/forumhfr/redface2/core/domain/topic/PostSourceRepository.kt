package fr.forumhfr.redface2.core.domain.topic

interface PostSourceRepository {

    /**
     * Reads public post source anonymously. [numreponse] is unique within [cat].
     * A 404 maps to [PostSourceResult.NotFound]. Other HTTP errors and transport failures are
     * returned as failures, and coroutine cancellation propagates.
     */
    suspend fun getPostSource(cat: Int, numreponse: Int): Result<PostSourceResult>
}

sealed interface PostSourceResult {
    data class Found(val bbcode: String) : PostSourceResult
    data object NotFound : PostSourceResult
    data object AccessDenied : PostSourceResult
    data object UnexpectedPage : PostSourceResult
}
