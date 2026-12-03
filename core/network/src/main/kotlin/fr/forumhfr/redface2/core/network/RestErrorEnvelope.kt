package fr.forumhfr.redface2.core.network

import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.IOException
import java.io.Reader

internal data class RestErrorEnvelope(val code: Int, val description: String)

internal fun String.restErrorEnvelope(): RestErrorEnvelope? =
    if (firstOrNull { !it.isWhitespace() } == '{') reader().readRestErrorEnvelope() else null

/** Inspect top-level fields only. Valid resources are decoded by the caller in :core:data. */
internal fun Reader.readRestErrorEnvelope(): RestErrorEnvelope? = try {
    JsonReader(this).use { json ->
        json.strictness = Strictness.STRICT
        if (json.peek() == JsonToken.BEGIN_OBJECT) json.readRestErrorEnvelope() else null
    }
} catch (_: IOException) {
    null // Leave malformed payloads to the resource decoder.
}

private fun JsonReader.readRestErrorEnvelope(): RestErrorEnvelope? {
    beginObject()
    var error = false
    var code: Int? = null
    var description: String? = null
    while (hasNext()) {
        val name = nextName()
        val token = peek()
        when {
            name == "resource" && token == JsonToken.BEGIN_OBJECT -> return null
            name == "error" && token == JsonToken.BOOLEAN -> error = nextBoolean()
            name == "error_code" && token == JsonToken.NUMBER -> code = nextString().toIntOrNull()
            name == "error_description" && token == JsonToken.STRING -> description = nextString().takeIf { it in knownErrorDescriptions }
            else -> skipValue()
        }
    }
    endObject()
    return if (error && peek() == JsonToken.END_DOCUMENT) {
        RestErrorEnvelope(code?.takeIf { it in 100..599 } ?: 500, description ?: "other")
    } else {
        null
    }
}

private val knownErrorDescriptions = setOf("Forbidden", "Bad Request", "Internal error", "Not found")
