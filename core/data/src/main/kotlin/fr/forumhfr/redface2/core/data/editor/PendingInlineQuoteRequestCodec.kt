package fr.forumhfr.redface2.core.data.editor

import fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest
import fr.forumhfr.redface2.core.domain.editor.UnreadableInlineQuoteRequestException
import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.model.write.QuoteScope
import java.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** #1553: persistence format owned by data; invalid/unknown documents fail without changing the row. */
internal object PendingInlineQuoteRequestCodec {
    private const val VERSION = 2
    private const val MAX_REQUEST_BYTES = 131_072
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(request: PendingInlineQuoteRequest, key: String): String {
        if (request.key != key) throw IOException("Inline quote scope does not match draft")
        val raw = json.encodeToString(Document(
            version = VERSION,
            scope = when (val target = request.scope) {
                is QuoteScope.Topic -> Scope(type = "topic", cat = target.cat, post = target.topicId)
                is QuoteScope.PrivateMessage -> Scope(type = "private_message", post = target.threadId)
            },
            quotes = request.quotes.map { Quote(it.numreponse, it.page, it.ref, encodeBody(it.body)) },
        ))
        if (raw.encodeToByteArray().size > MAX_REQUEST_BYTES) throw IOException("Inline quote request is too large")
        return raw
    }

    @Suppress("SwallowedException") // Parser exceptions can embed the payload; only a content-free error may escape.
    fun decode(raw: String, key: String): PendingInlineQuoteRequest = try {
        val element = json.parseToJsonElement(raw)
        val version = requireNotNull(element.jsonObject["version"]).jsonPrimitive
        require(!version.isString)
        when (version.int) {
            1 -> {
                val document = json.decodeFromJsonElement<Document<LegacyQuote>>(element)
                val scope = document.scope.toQuoteScope()
                PendingInlineQuoteRequest(scope, document.quotes.map {
                    val body = if (it.truncate && scope is QuoteScope.Topic) QuoteBody.Beginning else QuoteBody.Full
                    PendingInlineQuoteRequest.Quote(it.numreponse, it.page, it.ref, body)
                }.distinctBy { it.numreponse })
            }
            VERSION -> {
                require(raw.encodeToByteArray().size <= MAX_REQUEST_BYTES)
                requireNotNull(element.jsonObject["quotes"]).jsonArray.forEach { quote ->
                    val body = requireNotNull(quote.jsonObject["body"]).jsonObject
                    require(requireNotNull(body["type"]).jsonPrimitive.isString)
                    val bbcode = body["bbcode"]
                    require(bbcode == null || bbcode == JsonNull || bbcode.jsonPrimitive.isString)
                }
                val document = json.decodeFromJsonElement<Document<Quote>>(element)
                PendingInlineQuoteRequest(document.scope.toQuoteScope(), document.quotes.map {
                    PendingInlineQuoteRequest.Quote(it.numreponse, it.page, it.ref, decodeBody(it.body))
                })
            }
            else -> throw IllegalArgumentException("Unknown inline quote version")
        }.also { require(it.key == key) }
    } catch (_: IllegalArgumentException) {
        // Never include the serialized payload in an error or diagnostic.
        throw UnreadableInlineQuoteRequestException()
    }

    private fun Scope.toQuoteScope(): QuoteScope = when (type) {
        "topic" -> QuoteScope.Topic(requireNotNull(cat), post)
        "private_message" -> {
            require(cat == null)
            QuoteScope.PrivateMessage(post)
        }
        else -> throw IllegalArgumentException("Unknown inline quote scope")
    }

    private fun encodeBody(body: QuoteBody): Body = when (body) {
        QuoteBody.Full -> Body(BodyType.Full)
        QuoteBody.Beginning -> Body(BodyType.Beginning)
        is QuoteBody.Excerpt -> {
            if (body.bbcode.encodeToByteArray().size > QuoteBody.MAX_EXCERPT_BYTES) {
                throw IOException("Inline quote excerpt is too large")
            }
            Body(BodyType.Excerpt, body.bbcode)
        }
    }

    private fun decodeBody(body: Body): QuoteBody = when (body.type) {
        BodyType.Full, BodyType.Beginning -> {
            require(body.bbcode == null)
            if (body.type == BodyType.Full) QuoteBody.Full else QuoteBody.Beginning
        }
        BodyType.Excerpt -> {
            val bbcode = requireNotNull(body.bbcode)
            require(bbcode.encodeToByteArray().size <= QuoteBody.MAX_EXCERPT_BYTES)
            QuoteBody.Excerpt(bbcode)
        }
    }

    @Serializable
    private data class Document<T>(val version: Int, val scope: Scope, val quotes: List<T>)

    @Serializable
    private data class Scope(val type: String, val cat: Int? = null, val post: Int)

    @Serializable
    private data class LegacyQuote(val numreponse: Int, val page: Int, val ref: Int?, val truncate: Boolean)

    @Serializable
    private data class Quote(val numreponse: Int, val page: Int, val ref: Int?, val body: Body)

    @Serializable
    private data class Body(val type: BodyType, val bbcode: String? = null)

    @Serializable
    private enum class BodyType {
        @SerialName("full") Full,
        @SerialName("beginning") Beginning,
        @SerialName("excerpt") Excerpt,
    }
}
