package fr.forumhfr.redface2.core.data.flags

import fr.forumhfr.redface2.core.data.forum.RestList
import fr.forumhfr.redface2.core.data.forum.RestListEnvelope
import fr.forumhfr.redface2.core.data.forum.RestTopic
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** The captured global response contains category lists, not topics at its first level. */
@Serializable
internal data class RestGlobalFlagGroup(
    @SerialName("resources") val resources: List<RestTopic>,
    @SerialName("results_count") val resultsCount: Int,
    @SerialName("links") val links: RestGlobalFlagLinks,
)

@Serializable
internal data class RestGlobalFlagLinks(val category: RestGlobalFlagCategory)

@Serializable
internal data class RestGlobalFlagCategory(val href: String)

internal data class GlobalFlagResponse(
    val observations: List<Flag>,
    private val categoryCompleteness: Map<Int, Boolean> = emptyMap(),
    private val rootComplete: Boolean = false,
    val sessionOwner: String? = null,
) {
    fun covers(cat: Int): Boolean = categoryCompleteness[cat] ?: rootComplete
}

/**
 * Identical duplicates collapse into one observation; conflicting duplicates reject the batch.
 * Group counts certify their own categories. The root count only covers categories without a group.
 */
internal fun decodeGlobalFlags(json: Json, body: String, type: FlagType): GlobalFlagResponse {
    val root = json.parseToJsonElement(body) as? JsonObject
    val resource = root?.get("resource") as? JsonObject
    if (resource == null || "resources" !in resource || "results_count" !in resource) {
        throw SerializationException("Missing global flags list schema")
    }
    val list = json.decodeFromString<RestListEnvelope<RestGlobalFlagGroup>>(body).resource
    val categoryCompleteness = mutableMapOf<Int, Boolean>()
    val flags = list.resources.flatMap { group ->
        val cat = flagCategoryId(group.links.category.href)
            ?: throw SerializationException("Invalid global flags category")
        validateGlobalGroup(group, cat)
        categoryCompleteness[cat] = categoryCompleteness[cat] != false && group.resultsCount == group.resources.size
        RestFlagMappers.toFlags(RestListEnvelope(RestList(resources = group.resources)), type, cat)
    }
    return GlobalFlagResponse(
        distinctGlobalFlags(flags), categoryCompleteness, rootComplete = list.resultsCount == list.resources.size,
    )
}

private fun validateGlobalGroup(group: RestGlobalFlagGroup, cat: Int) {
    if (group.resultsCount < 0) throw SerializationException("Invalid global flags count")
    group.resources.forEach { topic ->
        if (topic.isRead == null || !topic.hasFlagTopicIdentity(cat)) {
            throw SerializationException("Invalid global flags topic identity")
        }
    }
}

private fun distinctGlobalFlags(flags: List<Flag>): List<Flag> {
    val groups = flags.groupBy { it.cat to it.topicId }
    if (groups.values.any { duplicates -> duplicates.any { it != duplicates.first() } }) {
        throw SerializationException("Conflicting global flags identities")
    }
    return groups.values.map { it.first() }
}
