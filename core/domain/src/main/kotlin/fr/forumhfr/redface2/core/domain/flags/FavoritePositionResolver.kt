package fr.forumhfr.redface2.core.domain.flags

import fr.forumhfr.redface2.core.model.TopicSummary
import fr.forumhfr.redface2.core.model.write.FlagAddContext

interface FavoritePositionResolver {
    /** Resolves the latest post from fresh anonymous HTML. Fails if the position cannot be verified. */
    suspend fun resolveLastPost(topic: TopicSummary): Result<FlagAddContext>
}
