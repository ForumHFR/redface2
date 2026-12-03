package fr.forumhfr.redface2.core.network

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal data class RestErrorEnvelope(val code: Int, val description: String)

internal fun String.restJsonObject(): JsonObject? {
    if (firstOrNull { !it.isWhitespace() } != '{') return null
    return try {
        Json.parseToJsonElement(this) as? JsonObject
    } catch (_: SerializationException) {
        null // Leave malformed payloads to the resource decoder.
    }
}

internal fun JsonObject?.restErrorEnvelope(): RestErrorEnvelope? {
    if (this == null || this["error"] != JsonPrimitive(true) || this["resource"] is JsonObject) return null
    val code = (this["error_code"] as? JsonPrimitive)?.takeUnless { it.isString }
        ?.content?.toIntOrNull()?.takeIf { it in 100..599 } ?: 500
    val description = (this["error_description"] as? JsonPrimitive)?.takeIf { it.isString }
        ?.content?.takeIf { it in knownErrorDescriptions } ?: "other"
    return RestErrorEnvelope(code, description)
}

/** Recovery needs a per-user field from HFR in addition to the session cookie on the wire. */
internal fun JsonObject?.confirmsRestAuthentication(operation: FlagReadOperation?): Boolean {
    val resource = this?.get("resource") as? JsonObject
    val rows = resource?.get("resources") as? JsonArray ?: return false
    return when (operation) {
        FlagReadOperation.CATALOGUE -> rows.any { row ->
            val links = (row as? JsonObject)?.get("links") as? JsonObject
            links != null && authenticatedCategoryLinks.all { links[it] is JsonObject }
        }
        FlagReadOperation.CATEGORY_BUCKET, FlagReadOperation.STICKY_LAST -> rows.hasReadState()
        FlagReadOperation.GLOBAL_BUCKET -> rows.confirmGroupedAuthentication()
        else -> false
    }
}

private fun JsonArray.confirmGroupedAuthentication(): Boolean {
    val groups = map { group -> (group as? JsonObject)?.get("resources") as? JsonArray ?: return false }
    val nonEmpty = groups.filter { it.isNotEmpty() }
    return nonEmpty.isNotEmpty() && nonEmpty.all { it.hasReadState() }
}

private fun JsonArray.hasReadState(): Boolean = any { topic ->
    val read = (topic as? JsonObject)?.get("is_read")
    read == JsonPrimitive(true) || read == JsonPrimitive(false)
}

private val knownErrorDescriptions = setOf("Forbidden", "Bad Request", "Internal error", "Not found")
private val authenticatedCategoryLinks = listOf("read_topics", "participated_topics", "favorite_topics")
