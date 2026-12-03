package fr.forumhfr.redface2.core.network

import java.io.IOException
import java.io.Reader
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal data class RestErrorEnvelope(val code: Int, val description: String)

internal fun String.restErrorEnvelope(): RestErrorEnvelope? {
    var offset = 0
    return detectRestErrorEnvelope(read = { getOrNull(offset++) }, body = { this })
}

internal fun Reader.readRestErrorEnvelope(): RestErrorEnvelope? = try {
    use { source ->
        val prefix = StringBuilder()
        detectRestErrorEnvelope(
            read = { source.read().takeIf { it != -1 }?.toChar()?.also { prefix.append(it) } },
            body = { "$prefix${source.readText()}" },
        )
    }
} catch (_: IOException) {
    null
}

/** Skip decoding when the first member opens a structured resource. */
private fun detectRestErrorEnvelope(read: () -> Char?, body: () -> String): RestErrorEnvelope? =
    if (read.nextNonWhitespace() == '{' && !read.startsWithResource()) body().decodeRestErrorEnvelope() else null

private fun (() -> Char?).startsWithResource(): Boolean {
    if (nextNonWhitespace() != '"') return false
    val matchesResource = "resource".all { expected ->
        val decoded = when (val char = invoke()) {
            // Only Unicode escapes can encode a letter in "resource".
            '\\' -> if (invoke() == 'u') readUnicodeEscape() else null
            else -> char
        }
        decoded == expected
    }
    return matchesResource && invoke() == '"' && nextNonWhitespace() == ':' &&
        when (nextNonWhitespace()) {
            '{', '[' -> true
            else -> false
        }
}

private fun (() -> Char?).nextNonWhitespace(): Char? {
    var char = invoke()
    while (char != null && char in " \t\r\n") char = invoke()
    return char
}

private fun (() -> Char?).readUnicodeEscape(): Char? {
    var value = 0
    repeat(4) {
        val digit = invoke()?.takeIf { it <= '\u007f' }?.digitToIntOrNull(16) ?: return null
        value = value * 16 + digit
    }
    return value.toChar()
}

private fun String.decodeRestErrorEnvelope(): RestErrorEnvelope? {
    val root = try {
        Json.parseToJsonElement(this) as? JsonObject
    } catch (_: SerializationException) {
        null // Leave malformed payloads to the resource decoder.
    }
    val resource = root?.get("resource")
    if (root?.get("error") != JsonPrimitive(true) || resource is JsonObject || resource is JsonArray) return null

    val code = (root["error_code"] as? JsonPrimitive)?.takeUnless { it.isString }
        ?.content?.toIntOrNull()?.takeIf { it in 100..599 } ?: 500
    val description = (root["error_description"] as? JsonPrimitive)?.takeIf { it.isString }
        ?.content?.takeIf { it in knownErrorDescriptions } ?: "other"
    return RestErrorEnvelope(code, description)
}

private val knownErrorDescriptions = setOf("Forbidden", "Bad Request", "Internal error", "Not found")
