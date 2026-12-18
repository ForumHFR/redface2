package fr.forumhfr.redface2.core.network

import androidx.tracing.trace
import fr.forumhfr.redface2.core.domain.auth.SessionExpiredException
import fr.forumhfr.redface2.core.domain.coroutines.IoDispatcher
import fr.forumhfr.redface2.core.domain.editor.EditorWriteOwner
import fr.forumhfr.redface2.core.domain.error.HfrServerException
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.model.search.SearchDateFilter
import fr.forumhfr.redface2.core.model.search.SearchTextScope
import fr.forumhfr.redface2.core.model.write.FlagAddContext
import fr.forumhfr.redface2.core.network.diagnostics.HfrCallTag
import fr.forumhfr.redface2.core.network.diagnostics.withHfrDiagnostics
import fr.forumhfr.redface2.core.network.qualifiers.AnonymousClient
import fr.forumhfr.redface2.core.network.qualifiers.AuthenticatedClient
import fr.forumhfr.redface2.core.network.qualifiers.HfrBaseUrl
import fr.forumhfr.redface2.core.network.qualifiers.MutationClient
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

@Singleton
class HfrClient @Inject constructor(
    @param:AuthenticatedClient private val authenticated: OkHttpClient,
    @param:AnonymousClient private val anonymous: OkHttpClient,
    @param:MutationClient private val mutation: OkHttpClient,
    @param:HfrBaseUrl private val baseUrl: HttpUrl,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    // ED-168: editor writes share cookies/diagnostics, but never follow or replay a POST.
    private val editorWrite = mutation.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    private val authenticatedNoRedirect: OkHttpClient by lazy {
        authenticated.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    /** Reports the cookie owner to [onSessionRead] after a successful network read. */
    suspend fun getTopicPage(
        cat: Int,
        post: Int,
        page: Int,
        useAuth: Boolean = true,
        onSessionRead: ((String) -> Unit)? = null,
    ): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("forum2.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", cat.toString())
            .addQueryParameter("post", post.toString())
            .addQueryParameter("page", page.toString())
            .build()

        val request = Request.Builder().url(url).get().build()
        return if (useAuth) {
            // Authenticated read: an expired session would otherwise be parsed silently as an
            // empty topic. executeAuthenticatedHtml() raises SessionExpiredException so the
            // caller can surface a reconnect CTA instead of a misleading empty screen. The
            // `rf2.topic` prefix scopes the trace sections to the topic feature only — other
            // callers (MP list, …) opt out of tracing by omitting the prefix.
            authenticated.newDiagnosticCall(request).executeAuthenticatedHtml(tracePrefix = TOPIC_TRACE_PREFIX) {
                // The wire request includes the cookies selected by OkHttp for this response.
                it.networkResponse?.request?.hfrCookieOwner()?.let { owner -> onSessionRead?.invoke(owner) }
            }
        } else {
            // `rf2.topic.network` covers DNS + connect + TLS + headers (the part OkHttp returns
            // before we touch the body). `rf2.topic.body_read` covers the bytes-on-the-wire
            // pull from the response body. Splitting them lets a profiler tell a slow handshake
            // apart from a slow body download. The auth branch above wires the same prefix into
            // `executeAuthenticatedHtml`.
            // `executeCancellable` owns both the IO hop and the coroutine -> Call.cancel bridge,
            // regardless of the caller's context (cf. PR #162 v43 — repository layer forgot the
            // hop and triggered `NetworkOnMainThreadException`).
            anonymous.newDiagnosticCall(request).executeCancellable(tracePrefix = TOPIC_TRACE_PREFIX) { response ->
                if (!response.isSuccessful) {
                    // #324 — typed so the read screens can tell a 5xx outage from a
                    // local network cut (cf. core.domain.error.classifyHfrError).
                    throw HfrServerException(response.code, url.toString())
                }
                trace("$TOPIC_TRACE_PREFIX.body_read") { response.body.string() }
            }
        }
    }

    /**
     * #783 — fetches HFR's native reverse citation index for [numreponse].
     *
     * The request deliberately carries the full `(cat, post, numreponse)` tuple because a
     * `numreponse` is unique only inside its category. Unlike [resolveTopicPageUrl], this read uses
     * the ordinary redirect-following [anonymous] client: HFR first resolves the target then serves
     * a filtered topic page whose standard `messagetable` rows are the posts citing the target.
     * Anonymous access avoids marking any drapeau as read.
     */
    suspend fun getCitingPosts(cat: Int, post: Int, numreponse: Int): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("forum2.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", cat.toString())
            .addQueryParameter("post", post.toString())
            .addQueryParameter("page", "1")
            .addQueryParameter("numreponse", numreponse.toString())
            .addQueryParameter("quote_only", "1")
            .build()
        val request = Request.Builder().url(url).get().build()
        return anonymous.newDiagnosticCall(request).executeCancellable { response ->
            if (!response.isSuccessful) {
                throw HfrServerException(response.code, response.request.url.toString())
            }
            response.body.string()
        }
    }

    /**
     * Fetches the authenticated MP list page. The endpoint is the legacy v1 URL
     * (`forum1.php?config=hfr.inc&cat=prive&...`), which is structurally a topic listing
     * scoped to the user's private inbox. Always uses the authenticated client — there is
     * no anonymous variant of this page (HFR redirects to login).
     */
    suspend fun getPrivateMessageListPage(page: Int = 1): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("forum1.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", "prive")
            .addQueryParameter("page", page.toString())
            .addQueryParameter("subcat", "")
            .addQueryParameter("sondage", "0")
            .addQueryParameter("owntopic", "0")
            .addQueryParameter("trash", "0")
            .addQueryParameter("trash_post", "0")
            .addQueryParameter("moderation", "0")
            .addQueryParameter("new", "0")
            .addQueryParameter("nojs", "0")
            .addQueryParameter("subcatgroup", "0")
            .build()

        val request = Request.Builder().url(url).get().build()
        return authenticated.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * Fetches one authenticated page of a private-message conversation. The endpoint is the
     * topic page (`forum2.php?config=hfr.inc&cat=prive&post={threadId}&page={page}`) scoped to
     * the private category — structurally identical to a topic, which is why the response is
     * parsed by the shared post extractor. Always authenticated: HFR has no anonymous variant
     * of a private conversation (it redirects to login).
     */
    suspend fun getPrivateMessageThreadPage(threadId: Int, page: Int = 1): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("forum2.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", "prive")
            .addQueryParameter("post", threadId.toString())
            .addQueryParameter("page", page.toString())
            .build()

        val request = Request.Builder().url(url).get().build()
        return authenticated.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * #612 — GET the dedicated `message.php` reply form a conversation page links to. The
     * conversation page (`forum2.php?cat=prive`) embeds a *quick-reply* `bddpost.php` form that
     * carries **no** `newdest` ; the owner-only member list lives only on this standalone
     * `message.php` form, reachable through the page's « Ajouter une réponse » link. The repository
     * extracts that link (server-filled `numrep` / `ref` / `page` — never invented) and hands its
     * relative path here.
     *
     * [replyPath] is the href EXACTLY as HFR rendered it (a relative `/message.php?…` path). We
     * resolve it against [baseUrl] and GUARD it before following : it must target this host's
     * `message.php` under `cat=prive`. Anything else (a foreign host slipped into the attribute, a
     * non-`message.php` path) raises [IllegalArgumentException] rather than issuing the request —
     * the repository treats that as « no dedicated form » and falls back to the embedded quick-reply.
     *
     * Always authenticated : `newdest` is session-bound and a session-expired GET must surface
     * [SessionExpiredException] via [executeAuthenticatedHtml], never the anonymous composer.
     */
    suspend fun getPrivateMessageReplyPage(replyPath: String): String {
        val resolved = requireNotNull(baseUrl.resolve(replyPath)) {
            "Unresolvable MP reply link"
        }
        // Anti-SSRF: pin the FULL origin (scheme + host + port), not just the host, and require the
        // EXACT `/message.php` path — a last-segment check would let `/evil/message.php` through.
        require(
            resolved.scheme == baseUrl.scheme &&
                resolved.host == baseUrl.host &&
                resolved.port == baseUrl.port,
        ) { "MP reply link points at a foreign origin" }
        require(resolved.encodedPath == "/message.php") {
            "MP reply link is not the message.php form"
        }
        require(resolved.queryParameter("cat") == "prive") {
            "MP reply link is not a cat=prive form"
        }
        val request = Request.Builder().url(resolved).get().build()
        return authenticated.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * #301 follow-up — GET the « new private message » composer. The URL is the one HFR's own
     * « Créer un nouveau message » buttons carry on the MP list (captured live 2026-06-11,
     * fixture `mp_compose_form.html`) : `message.php?config=hfr.inc&cat=prive&sond=0&p=1
     * &subcat=0&dest=&subcatgroup=0` — `message.php` **without** `post=` opens the standalone
     * MP composer. [prefilledDest] pre-fills the recipient field server-side (verified live :
     * `dest=foo` renders `<input name="dest" value="foo">`), handy for a future « send a MP to
     * this user » entry point ; the empty default mirrors HFR's own buttons.
     *
     * Always authenticated : composing toward the anonymous form would only produce a
     * [ReplyForm.isAnonymous] refusal downstream — surface [SessionExpiredException] instead.
     */
    suspend fun getPrivateMessageComposePage(prefilledDest: String? = null): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("message.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", "prive")
            .addQueryParameter("sond", "0")
            .addQueryParameter("p", "1")
            .addQueryParameter("subcat", "0")
            .addQueryParameter("dest", prefilledDest.orEmpty())
            .addQueryParameter("subcatgroup", "0")
            .build()

        val request = Request.Builder().url(url).get().build()
        return authenticated.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * GET the edit form of an owned private message (#1625), on its actual [page].
     * MPStorage (#6, ADR-014) keeps the default page 1 to read its first post's raw document.
     * Same `message.php` family as [getEditPostForm], with `cat=prive` rather than a numeric category.
     */
    suspend fun getPrivateMessageEditForm(threadId: Int, numreponse: Int, page: Int = 1): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("message.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", "prive")
            .addQueryParameter("post", threadId.toString())
            .addQueryParameter("numreponse", numreponse.toString())
            .addQueryParameter("page", page.toString())
            .addQueryParameter("p", "1")
            .addQueryParameter("subcat", "0")
            .addQueryParameter("sondage", "0")
            .addQueryParameter("owntopic", "0")
            .addQueryParameter("new", "0")
            .build()
        val request = Request.Builder().url(url).get().build()
        return authenticated.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * #1074 — GET one private-message citation form from the measured HFR URL. Unlike a simple MP
     * reply this path never follows a page-provided href: [numreponse] is the cited message and [ref]
     * is its 1-based rank inside [page], forwarded unchanged. Both are mandatory for MP; callers
     * hide the affordance when `ref` was not parsed rather than using the topic-only omission fallback.
     */
    suspend fun getPrivateMessageQuoteForm(
        threadId: Int,
        page: Int,
        numreponse: Int,
        ref: Int,
    ): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("message.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", "prive")
            .addQueryParameter("post", threadId.toString())
            .addQueryParameter("numrep", numreponse.toString())
            .addQueryParameter("ref", ref.toString())
            .addQueryParameter("page", page.toString())
            .addQueryParameter("p", "1")
            .addQueryParameter("subcat", "0")
            .addQueryParameter("sondage", "0")
            .addQueryParameter("owntopic", "0")
            .addQueryParameter("new", "0")
            .build()
        val request = Request.Builder().url(url).get().build()
        return authenticated.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * Phase 2C — GET the HFR reply or quote form. The shape is the same in both
     * cases (`/message.php?cat=…&post=…&page=…&p=1&subcat=…&sondage=0&owntopic=0
     * &new=0`); a quote carries `numrep={quotedNumreponse}` and may additionally
     * carry `ref={quoteRef}` when HFR exposed it in a clear toolbar link. HFR still
     * prefills `<textarea name="content_form">` from `numrep` alone when `ref` is
     * absent (cf. `docs/specs/protocol-hfr.md` § Quote / md_*cryptlink).
     *
     * [quotedNumreponse] is the cited post id and [quoteRef] is its server-provided 1-based rank
     * inside the page (with `0` reserved for the page-2+ recap row). `quoteRef` is
     * optional by design: obfuscated toolbar rows can still be quoted by sending
     * only `numrep`. Simple reply = both null ; quote fallback = `quotedNumreponse`
     * non-null and `quoteRef` null ; clear-link quote = both non-null. A lone
     * `quoteRef` with no `quotedNumreponse` is rejected by `ReplyContext`.
     *
     * Always uses the authenticated client : a session-expired GET surfaces
     * [SessionExpiredException] via [executeAuthenticatedHtml] rather than
     * silently returning the anonymous composer.
     */
    @Suppress("LongParameterList") // HFR contract: 4 mandatory ids + 2 optional quote params.
    suspend fun getReplyForm(
        cat: Int,
        subcat: Int,
        post: Int,
        page: Int,
        quotedNumreponse: Int? = null,
        quoteRef: Int? = null,
    ): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("message.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", cat.toString())
            .addQueryParameter("post", post.toString())
            .apply {
                // Quote params come before `page` in the canonical HFR URL —
                // mirror that order so a `recorded.requestUrl` round-trip is
                // textually identical to what the web composer sends.
                quotedNumreponse?.let { addQueryParameter("numrep", it.toString()) }
                quoteRef?.let { addQueryParameter("ref", it.toString()) }
            }
            .addQueryParameter("page", page.toString())
            .addQueryParameter("p", "1")
            .addQueryParameter("subcat", subcat.toString())
            .addQueryParameter("sondage", "0")
            .addQueryParameter("owntopic", "0")
            .addQueryParameter("new", "0")
            .build()
        val request = Request.Builder().url(url).get().build()
        return authenticated.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * Phase 2C (#145) — POST the reply payload to `bddpost.php`. The [formBody]
     * is built by the repository from the parsed [ReplyForm] (hidden fields +
     * `hash_check` + the user's BBCode `content_form`). HFR never returns a
     * proper HTTP error code on failure: success and the four documented error
     * variants (`empty`, `invalid_token`, `antiflood`, `locked`) all come back as
     * HTTP 200 with distinct body text — see `ReplySubmitResponseParser` for the
     * classification.
     *
     * `hash_check` is **never** logged, including on transport errors. Reply and quote submissions
     * are non-idempotent: [editorWrite] disables redirects and retries, and
     * [OneShotFormBody] blocks HTTP follow-up replays (ED-168).
     */
    suspend fun submitReply(formBody: FormBody): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("bddpost.php")
            .addQueryParameter("config", "hfr.inc")
            .build()
        return postEditorForm(url, formBody)
    }

    /**
     * #779 — POST one poll vote to HFR's authenticated `vote.php` endpoint.
     *
     * The repository owns the complete browser-style [formBody], including the volatile
     * `hash_check`. A live authenticated submission proved that no `Referer` header is required:
     * the token and the form's hidden `(cat, page, numeropost)` tuple are the request protection.
     * Vote submission is non-idempotent: in addition to this method issuing one application call,
     * the [mutation] client enforces no transport replay with `retryOnConnectionFailure(false)`.
     */
    suspend fun submitPollVote(formBody: FormBody): String {
        val url = baseUrl.newBuilder()
            .addPathSegments("user/vote.php")
            .addQueryParameter("config", "hfr.inc")
            .build()
        val request = Request.Builder().url(url).post(formBody).build()
        return mutation.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * #1201 — GET HFR's authenticated `close_sondage.php` to close a topic's poll.
     *
     * Wire shape (captured live 2026-08-31, cf. `docs/specs/protocol-hfr.md` § Clore un sondage and
     * the fixture `close_sondage_success.html`) :
     *
     * `/user/close_sondage.php?cat={cat}&config=hfr.inc&post={topicId}`
     *
     * A GET link (like `addflag.php` / `delflag.php`), authenticated, with NO `hash_check` and NO
     * `Referer` : the session cookie is the request protection. [topicId] is the topic's post id
     * (there is no `numreponse`). The closure is non-idempotent AND irreversible: this method issues
     * one application call and the [mutation] client enforces no transport replay with
     * `retryOnConnectionFailure(false)`. Returns the response HTML for
     * [fr.forumhfr.redface2.core.parser.write.poll.PollCloseResponseParser] to classify : success
     * carries « Le sondage a bien été clos ». HFR replies HTTP 200 either way, so the body is the
     * only signal.
     *
     * The mutation client carries the authenticated cookie jar : closing a poll is an owner mutation,
     * and a freshly expired session must raise [SessionExpiredException] rather than silently hitting
     * the anonymous page.
     */
    suspend fun closePoll(cat: Int, topicId: Int): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("user")
            .addPathSegment("close_sondage.php")
            .addQueryParameter("cat", cat.toString())
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("post", topicId.toString())
            .build()
        val request = Request.Builder().url(url).get().build()
        return mutation.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /** #293 — user-initiated authenticated read; construct the URL without parsing cryptlinks. */
    suspend fun fetchModerationAlertPage(cat: Int, topicId: Int, numreponse: Int, page: Int): String {
        val url = baseUrl.newBuilder()
            .addPathSegments("user/modo.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", cat.toString())
            .addQueryParameter("post", topicId.toString())
            .addQueryParameter("numreponse", numreponse.toString())
            .addQueryParameter("page", page.toString())
            .addQueryParameter("ref", "1")
            .build()
        return authenticated.newDiagnosticCall(Request.Builder().url(url).get().build()).executeAuthenticatedHtml()
    }

    /** #294 — user-initiated authenticated read of the active account's sanctions. */
    suspend fun fetchSanctionsHistoryPage(): String {
        val url = baseUrl.newBuilder()
            .addPathSegments("modo/historique.php")
            .addQueryParameter("config", "hfr.inc")
            .build()
        return authenticated.newDiagnosticCall(Request.Builder().url(url).get().build()).executeAuthenticatedHtml()
    }

    suspend fun submitModerationAlert(
        action: String,
        hashCheck: String,
        refererPage: String?,
        reason: String,
    ): String {
        val body = moderationAlertBody(hashCheck, refererPage)
            .add("raison", reason)
            .add("Submit", "Valider votre message")
            .build()
        return postModerationAlert(action, body)
    }

    suspend fun joinModerationAlert(action: String, hashCheck: String, refererPage: String?): String {
        val body = moderationAlertBody(hashCheck, refererPage)
            .add("cfmodoalert", "1")
            .add("Submit", "Confirmer")
            .build()
        return postModerationAlert(action, body)
    }

    private fun moderationAlertBody(hashCheck: String, refererPage: String?): FormBody.Builder {
        if (hashCheck.isBlank()) throw IOException("Missing moderation form token")
        return FormBody.Builder(Charsets.UTF_8)
            .add("hash_check", hashCheck)
            .apply { refererPage?.let { add("referer_page", it) } }
    }

    /** Resolve against /user/, retaining every query field supplied by HFR's form. */
    private suspend fun postModerationAlert(action: String, body: FormBody): String {
        val url = baseUrl.resolve("user/")?.resolve(action)
            ?: throw IOException("Invalid moderation form action")
        val sameOrigin = url.scheme == baseUrl.scheme && url.host == baseUrl.host && url.port == baseUrl.port
        val isModerationAction = url.encodedPath == "/user/modo.php" &&
            url.username.isEmpty() && url.password.isEmpty() && url.fragment == null
        if (!sameOrigin || !isModerationAction) throw IOException("Invalid moderation form action")
        val request = Request.Builder().url(url).post(body).build()
        // Authenticated cookie jar, retryOnConnectionFailure(false): never replay a moderation POST.
        return mutation.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * Phase 2D (#147) — GET the HFR edit form for a post the user owns. The URL
     * shape is the same as the reply form, but with a `numreponse={N}` parameter
     * that tells HFR to render the « edit existing post » composer (prefills
     * `<textarea name=content_form>` with the post's current BBCode + flips the
     * action target to `bdd.php`). `numreponse` is unique per category, so the
     * full `(cat, post, page, subcat, numreponse)` tuple is always required —
     * cf. `docs/specs/protocol-hfr.md` § Edit post and the Phase 2A fixture
     * `write_edit_form_test_post.html`.
     *
     * Always uses the authenticated client : edit is destructive enough that we
     * never want to land on the anonymous composer by accident
     * ([SessionExpiredException] is raised instead of silently returning login
     * HTML).
     */
    @Suppress("LongParameterList") // HFR contract : 5 mandatory ids.
    suspend fun getEditPostForm(
        cat: Int,
        subcat: Int,
        post: Int,
        page: Int,
        numreponse: Int,
    ): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("message.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", cat.toString())
            .addQueryParameter("post", post.toString())
            .addQueryParameter("page", page.toString())
            .addQueryParameter("p", "1")
            .addQueryParameter("subcat", subcat.toString())
            .addQueryParameter("sondage", "0")
            .addQueryParameter("owntopic", "0")
            .addQueryParameter("new", "0")
            .addQueryParameter("numreponse", numreponse.toString())
            .build()
        val request = Request.Builder().url(url).get().build()
        return authenticated.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * Phase 2D (#147) — POST the edit payload to `bdd.php` (not `bddpost.php` —
     * HFR routes the two flows through distinct endpoints). The [formBody]
     * carries the same shape as a reply POST (`hash_check`, `verifrequet=1100`,
     * `cat`/`subcat`/`post`/`page`/`sujet`, options) plus the edited post's
     * `numreponse={N}` and a blank `numrep`. The repository is responsible for
     * filtering out the `delete=1` flag that the edit form also exposes —
     * deletion is out of scope for the edit MVP.
     *
     * Same success-vs-error classification as reply : HFR returns HTTP 200 with
     * distinct body text in both cases ; the response parser disambiguates.
     */
    suspend fun submitEditPost(formBody: FormBody): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("bdd.php")
            .addQueryParameter("config", "hfr.inc")
            .build()
        return postEditorForm(url, formBody)
    }

    /**
     * MPStorage write (#6, ADR-014 §4) — POST the edited FIRST post of the dedicated storage MP to
     * `bdd.php?config=hfr.inc`, the same endpoint as [submitEditPost]. The ONLY wire difference is
     * that the storage post lives under `cat=prive`, so the [formBody] carries `cat=prive` as a
     * **String** (the public edit flow passes `cat` as an Int) — that is why this is a distinct
     * method rather than a reuse of [submitEditPost] : the typed public path cannot express `prive`.
     * Everything else (`hash_check`, `verifrequet`, `content_form`, `numreponse`, `sujet`, the
     * preserved hidden fields) is shaped identically by the repository.
     *
     * NOT OBSERVED LIVE : the `bdd.php cat=prive` write contract has never been captured (no device
     * round-trip). The caller GUARDS this — it is reached only via the repository's module-internal,
     * test-only POST path (never from app/prod code). Same HTTP-200-with-body-text contract as the reply
     * / edit flows ; the response
     * (when ever exercised) is classified by `ReplySubmitResponseParser`. `hash_check` is never logged.
     */
    suspend fun submitPrivateMessageEdit(formBody: FormBody): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("bdd.php")
            .addQueryParameter("config", "hfr.inc")
            .build()
        val request = Request.Builder().url(url).post(formBody).build()
        return mutation.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * Phase 2E (#149) — GET the HFR new-topic form for [cat] / [entrySubcat].
     * `entrySubcat` is nullable because the user can land on the create-topic
     * composer either with a sub-category chip selected (`entrySubcat = 550`)
     * or from the « Toutes » view (`entrySubcat = null` → `subcat=0` in the
     * query, which is exactly how HFR serves the form when nothing is
     * pre-selected). The composer is always opened in non-poll mode
     * (`sondage=0`) — active poll creation lives outside #149.
     *
     * Always uses the authenticated client : a session that has just expired
     * must raise [SessionExpiredException] rather than silently returning the
     * anonymous composer HFR happens to serve in that case.
     */
    suspend fun getNewTopicForm(cat: Int, entrySubcat: Int?): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("message.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", cat.toString())
            .addQueryParameter("subcat", (entrySubcat ?: 0).toString())
            .addQueryParameter("sondage", "0")
            .addQueryParameter("owntopic", "0")
            .addQueryParameter("new", "0")
            .build()
        val request = Request.Builder().url(url).get().build()
        return authenticated.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * Phase 2E (#149) — POST the new-topic payload to `bddpost.php`. The wire
     * endpoint is identical to reply/quote, but the body differs (no `post`,
     * `numreponse=""`, `numrep=""`, writable `sujet` + `subcat`). The
     * repository builds [formBody] and is responsible for filtering
     * `password`, `delete` and any inadvertent poll keys.
     *
     * Same HTTP-200-on-failure classification as reply : success and the four
     * documented error variants all come back with distinct body text, see
     * `ReplySubmitResponseParser` for the dispatch.
     */
    suspend fun submitNewTopic(formBody: FormBody): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("bddpost.php")
            .addQueryParameter("config", "hfr.inc")
            .build()
        return postEditorForm(url, formBody)
    }

    /**
     * The durable owner takes precedence over any later cookie/account observation. Direct callers
     * (including deletion) snapshot the jar here instead; the network guard checks the actual Cookie
     * header after OkHttp's later jar read. Neither path can substitute a different sending account.
     */
    private suspend fun postEditorForm(url: HttpUrl, formBody: FormBody): String = withContext(ioDispatcher) {
        val owner = currentCoroutineContext()[EditorWriteOwner] ?: EditorWriteOwner(
            editorCookieOwner(
                editorWrite.cookieJar.loadForRequest(url).filter { it.name == "md_user" }.map { it.value },
            ),
        )
        if (editorWrite.networkInterceptors.none { it is EditorWriteOwnerInterceptor }) owner.emissionUnobserved()
        val request = Request.Builder().url(url).post(OneShotFormBody(formBody))
            .tag(EditorWriteOwner::class.java, owner).build()
        editorWrite.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * Phase 2F-B (#11 partial) — GET HFR's wiki smiley search endpoint. The endpoint accepts
     * `user_id=0` for anonymous probes (cf. `message-smi-mp-aj.php` capture 2026-05-22) but a
     * logged-in form provides the user's own id so HFR pages favourites first.
     *
     * URL : `/message-smi-mp-aj.php?config=hfr.inc&user_id={userId}&findsmilies={query}`.
     * Returns an HTML fragment (no `<html>/<body>` wrapper) consumed by `SmileySearchParser`.
     *
     * Uses the **anonymous** client : the endpoint does not gate on session, and routing through
     * the anonymous jar avoids any chance of leaking the user's cookies into a debug log of the
     * search query (the URL itself contains the `findsmilies=` payload, which is fine).
     */
    suspend fun getSmileySearch(userId: Int, query: String): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("message-smi-mp-aj.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("user_id", userId.toString())
            .addQueryParameter("findsmilies", query)
            .build()
        val request = Request.Builder().url(url).get().build()
        return anonymous.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /** #1154 — public Wiki detail, without cookies. Never log the HTML response body. */
    suspend fun getSmileyWikiDetail(token: String): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("wikismilies.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("detail", token)
            .build()
        val request = Request.Builder().url(url).get().build()
        return anonymous.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * Phase 2G-A/B (#150 partiel) — fetches HFR's search result page.
     *
     * Wire shape (cf. fixtures `search_*.html` captured 2026-05-22) : HFR's search form lives
     * at `POST /search.php` but renders a 1-second meta-refresh wait page that redirects to
     * `GET /forum1.php?recherches=1&...` carrying every form parameter in the query string.
     * Skipping the wait page and hitting `forum1.php` directly is the canonical fetch path.
     *
     * - [query]     : the user's term, forwarded as-is. Echoed back in upper-case by HFR.
     * - [cat]       : the HFR cat id, encoded as `<id>*hfr.inc` (the form's expected shape).
     *                 Pass `null` for an all-categories search (encoded as an empty `cat=`).
     * - [page]      : 1-based pagination ; currently always 1 for the MVP UI but plumbed
     *                 through for the multi-page follow-up.
     * - [date]      : today's date, computed by the repository from an injectable clock.
     *                 HFR's form serialises it even for an unfiltered search.
     * - [textScope] : HFR's `titre` field (`1` titles, `3` titles + posts, `0` posts).
     * - [pseudo]    : HFR's `pseud` field — author filter. `null`/blank = no filter (encoded
     *                 as the empty `pseud=` the form always carries). Author-only searches
     *                 (empty [query]) are supported by HFR ; all-categories author searches
     *                 answer a 302 onto the multi-cat pivot, which OkHttp follows.
     * - [dateFilter]: HFR's `daterange` field. `0` matches one day, `1` starts on the given
     *                 day, and `2` searches the entire archive and serialises [date].
     *
     * Uses the **anonymous** client : the search endpoint is public and we don't want the
     * user's session cookies attached to a request whose URL contains the search payload
     * (logged in proxies / debug captures). The repository layer translates network
     * failures to typed errors and is responsible for stripping the `search=` parameter
     * before logging.
     */
    @Suppress("LongParameterList") // HFR search form : one parameter per wire field.
    suspend fun searchTopics(
        query: String,
        cat: Int?,
        page: Int,
        date: java.time.LocalDate,
        textScope: SearchTextScope,
        pseudo: String? = null,
        dateFilter: SearchDateFilter = SearchDateFilter.All,
    ): String {
        val orderSearch = if (textScope == SearchTextScope.TitlesOnly) {
            ORDER_BY_LAST_TOPIC_REPLY
        } else {
            ORDER_BY_MATCHED_MESSAGE_DATE
        }
        val (pivotDate, dateRange) = when (dateFilter) {
            SearchDateFilter.All -> date to "2"
            is SearchDateFilter.From -> dateFilter.date to "1"
            is SearchDateFilter.On -> dateFilter.date to "0"
        }
        val url = baseUrl.newBuilder()
            .addPathSegment("forum1.php")
            .addQueryParameter("recherches", "1")
            .addQueryParameter("cat", cat?.let { "$it*hfr.inc" } ?: "")
            .addQueryParameter("orderSearch", orderSearch)
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("pseud", pseudo.orEmpty())
            .addQueryParameter("search", query)
            .addQueryParameter("titre", textScope.hfrTitreValue.toString())
            .addQueryParameter("jour", pivotDate.dayOfMonth.toString())
            .addQueryParameter("mois", pivotDate.monthValue.toString())
            .addQueryParameter("annee", pivotDate.year.toString())
            .addQueryParameter("resSearch", "20")
            .addQueryParameter("daterange", dateRange)
            .addQueryParameter("subcat", "0")
            .addQueryParameter("searchtype", "1")
            .addQueryParameter("trash", "0")
            .addQueryParameter("trash_post", "0")
            .addQueryParameter("moderation", "0")
            .also { if (page > 1) it.addQueryParameter("page", page.toString()) }
            .build()
        val request = Request.Builder().url(url).get().build()
        return anonymous.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * Chantier C (#546) — POST the intra-topic search to `/transsearch.php`.
     *
     * **AUTHENTICATED by design.** `transsearch.php` rejects an empty `hash_check`, so the search is
     * only meaningful with the token parsed from an authenticated topic page. Routing through the
     * authenticated client also means a freshly-expired session surfaces [SessionExpiredException]
     * (via [executeAuthenticatedHtml]) instead of silently returning anonymous HTML.
     *
     * Wire shape (cf. the `transsearch` form in fixtures `topic_*.html` / `write_*topic*.html`,
     * captured 2026-05/06) :
     *
     * `POST /transsearch.php` with `hash_check`, `post`(=topic id), `cat`, `config=hfr.inc`, `p=1`,
     * `sondage=0`, `owntopic`, `word`, `spseudo`, `filter` (=`1` only when [onlyMatches]), `dep=0`,
     * `firstnum`, `currentnum`.
     *
     * - [onlyMatches] maps to the form's `filter` checkbox : included as `filter=1` only when `true`
     *   (an unchecked HTML checkbox sends no field at all), so HFR re-renders the page showing ONLY
     *   the matching messages. When `false` we omit `filter`, matching the unchecked form.
     * - [currentnum] is HFR's JS-managed navigation cursor. The static form has NO `currentnum`
     *   input — HFR's own script creates it and the submit button clears it. We therefore send it
     *   empty for a fresh search and carry the current match's `numreponse` for a next/previous
     *   STEP so HFR advances to the following match.
     * - [firstnum] is the page anchor HFR expects on a FRESH search. Pass `null` for a navigation
     *   STEP : when stepping, BOTH `firstnum` AND `dep` are OMITTED from the POST. Re-sending
     *   `firstnum` re-anchors HFR on the FIRST match so the cursor never progresses (the
     *   live-verified stepping bug — Chantier B / #546). A non-null value sends `firstnum` + `dep=0`,
     *   exactly as the web form's fresh submit does.
     *
     * The response IS a topic page → the data layer re-parses it with the existing topic-page parser.
     *
     * `hashCheck`, `word` and `spseudo` are **never** logged here (cf. the submit-reply precedent ;
     * the repository performs the redacted diagnostics).
     */
    @Suppress("LongParameterList") // HFR transsearch form : one parameter per wire field.
    suspend fun searchInTopic(
        cat: Int,
        topicId: Int,
        word: String,
        spseudo: String,
        onlyMatches: Boolean,
        hashCheck: String,
        firstnum: Int?,
        owntopic: Int = 0,
        currentnum: String? = null,
    ): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("transsearch.php")
            .build()
        val formBody = FormBody.Builder()
            .add("hash_check", hashCheck)
            .add("post", topicId.toString())
            .add("cat", cat.toString())
            .add("config", "hfr.inc")
            // #894 — constant hidden field of the web form. NOT a results pager : `p` paginates
            // nothing on transsearch (verified live, `p=2` returns the same page) — result batches
            // beyond HFR's scan window are reached through the `currentnum` resume cursor instead.
            .add("p", "1")
            .add("sondage", "0")
            .add("owntopic", owntopic.toString())
            .add("word", word)
            .add("spseudo", spseudo)
            .apply {
                // An unchecked HTML checkbox sends no field at all ; mirror that so HFR's
                // server-side branch behaves exactly like the web form.
                if (onlyMatches) add("filter", "1")
                // Fresh search → send the page anchor (firstnum) + dep=0, like the web form's
                // initial submit. Navigation STEP (firstnum == null) → OMIT both : re-sending
                // firstnum re-anchors HFR on the first match and the cursor never advances
                // (live-verified stepping bug, Chantier B / #546).
                if (firstnum != null) {
                    add("dep", "0")
                    add("firstnum", firstnum.toString())
                }
            }
            // HFR's JS clears `currentnum` on a fresh submit (empty string) and sets it to the
            // current match's numreponse for in-result navigation, so HFR advances on the step.
            .add("currentnum", currentnum.orEmpty())
            .build()
        val request = Request.Builder().url(url).post(formBody).build()
        return authenticated.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * Phase 4 (#986) — GET `/user/addflag.php` to place a favourite on a precise topic
     * position.
     *
     * Per ADR-003 the drapeau mutations stay HTML : the REST flag resources are read-only
     * for Redface 2 and answer `501` payloads to write attempts. `addflag.php` is also
     * **favourite-only** : the `owntopic` query parameter is ignored by HFR, so callers do
     * not pass a [FlagType] and this method never maps `owntopic` to a drapeau type. Cyan
     * / red side-effects are created by HFR itself.
     *
     * Wire shape (captured from topic-page links and live-verified for #986) :
     *
     * `/user/addflag.php?config=hfr.inc&cat={cat}&post={topicId}&numreponse={numreponse}
     * &page={page}&ref={ref}&p=1&sondage=0&owntopic={ignored}&subcat={subcat}`
     *
     * - [context.ref][FlagAddContext.ref] is the 1-based rank of the post inside its page,
     *   not a `numreponse` and not a global counter. The app forwards the parsed value
     *   verbatim because the `(numreponse, page, ref)` trio anchors the favourite on a
     *   specific position.
     * - [FlagAddContext.subcat] is nullable. As with [removeFlag], a missing sub-category
     *   is serialised as an empty `subcat=`.
     *
     * Returns the response HTML for [fr.forumhfr.redface2.core.parser.write] to classify :
     * success carries « Favori positionné », anything else does not. HFR returns HTTP 200
     * in both cases, so the body text is the only signal.
     *
     * The mutation client carries the authenticated cookie jar : adding a favourite is a user-private
     * mutation, and a freshly expired session must raise [SessionExpiredException] rather than
     * silently hitting the anonymous page.
     */
    suspend fun addFlag(context: FlagAddContext): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("user")
            .addPathSegment("addflag.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", context.cat.toString())
            .addQueryParameter("post", context.topicId.toString())
            .addQueryParameter("numreponse", context.numreponse.toString())
            .addQueryParameter("page", context.page.toString())
            .addQueryParameter("ref", context.ref.toString())
            .addQueryParameter("p", "1")
            .addQueryParameter("sondage", "0")
            .addQueryParameter("owntopic", ADD_FLAG_IGNORED_OWNTOPIC)
            .addQueryParameter("subcat", context.subcat?.toString().orEmpty())
            .build()
        val request = Request.Builder().url(url).get().build()
        return mutation.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * Phase 2 finish (#99) — GET `/user/delflag.php` to remove a single drapeau the user
     * owns. Per ADR-003 the drapeau mutations stay HTML (the REST `PUT topics/{id}/`
     * semantics for downgrade/no-op are opaque), so this is a GET on the legacy endpoint.
     *
     * Wire shape (captured on HFR réel for `FAVORITE -> owntopic=3`, cf.
     * `docs/specs/protocol-hfr.md` § Retirer un drapeau and the fixtures
     * `flag_delete_success.html` / `flag_delete_already_removed.html`) :
     *
     * `/user/delflag.php?config=hfr.inc&cat={cat}&subcat={subcat}&post={topicId}
     * &page={page}&p=1&sondage=0&owntopic={1|2|3}&new=0`
     *
     * - [type] maps to the `owntopic` discriminator that identifies the drapeau bucket :
     *   `CYAN → 1`, `RED → 2`, `FAVORITE → 3`. This is a WRITE-side bucket selector only —
     *   do not read it back from the REST `flag_owntopic` response field, which describes
     *   the strongest flag ON the topic, not bucket membership (cf. `Flag.kt`, #384).
     *   Targeting the right bucket matters : HFR keys the deletion on it.
     *   The `FAVORITE` branch is proven by a destructive capture ; `CYAN` / `RED` reuse the
     *   same proven `owntopic` discriminant and should be recaptured when safe.
     * - [subcat] is nullable. REST flag listings do not always carry a sub-category, so we
     *   emit an empty `subcat=` when it is null — mirroring how HFR's own listing links
     *   serialise a missing sub-category, and matching the `getPrivateMessageListPage`
     *   precedent of an empty `subcat`.
     * - [page] is the drapeau's `lastReadPage` (its current page), forwarded verbatim.
     *
     * Returns the response HTML for [fr.forumhfr.redface2.core.parser.write] to classify :
     * success carries « Drapeau effacé avec succès », anything else (e.g. an already-removed
     * favourite) does not. HFR returns HTTP 200 in both cases, so the body text is the only
     * signal.
     *
     * The mutation client carries the authenticated cookie jar : delflag is a destructive mutation,
     * and a freshly expired session must raise [SessionExpiredException] rather than silently hitting
     * the anonymous page.
     */
    suspend fun removeFlag(
        cat: Int,
        subcat: Int?,
        topicId: Int,
        type: FlagType,
        page: Int,
    ): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("user")
            .addPathSegment("delflag.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", cat.toString())
            .addQueryParameter("subcat", subcat?.toString().orEmpty())
            .addQueryParameter("post", topicId.toString())
            .addQueryParameter("page", page.toString())
            .addQueryParameter("p", "1")
            .addQueryParameter("sondage", "0")
            .addQueryParameter("owntopic", type.toOwntopic().toString())
            .addQueryParameter("new", "0")
            .build()
        val request = Request.Builder().url(url).get()
            .tag(FlagRemovalAccount::class.java, currentCoroutineContext()[FlagRemovalAccount])
            .build()
        return mutation.newDiagnosticCall(request).executeAuthenticatedHtml()
    }

    /**
     * #1689 — bounded exception to the anonymous prefetch rule (see `docs/specs/protocol-hfr.md`).
     * HFR served Apache 403 (2026-11-27) and 404 (2026-12-02) anonymously. The authenticated read
     * is limited to the exact profile endpoint and never follows redirects.
     *
     * [ProfileSessionInterceptor] strips residual cookies without a non-empty `md_user` and
     * checks [session], when supplied, against the outgoing cookies. Network statistics use
     * the AUTH role. The editor write guard belongs to the mutation client. This client has no
     * circuit breaker. A same-origin 302 to `/login.php` and login HTML raise [SessionExpiredException].
     * Other non-2xx responses retain their HTTP status.
     */
    suspend fun getProfile(userId: Int, session: AuthState.Authenticated? = null): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("hfr")
            .addPathSegment("profil-$userId.htm")
            .build()
        val request = Request.Builder().url(url).tag(ProfileRead::class.java, ProfileRead(session)).get().build()
        return authenticatedNoRedirect.newDiagnosticCall(request).executeAuthenticatedHtml(checkLoginRedirect = true)
    }

    /**
     * #1467 — public hardware configuration, fetched separately from the profile page.
     * Always anonymous: this auxiliary read must never carry the user's session cookies.
     */
    suspend fun getUserConfiguration(pseudo: String): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("configuration.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("pseudo", pseudo)
            .build()
        val request = Request.Builder().url(url).get().build()
        return anonymous.newDiagnosticCall(request).executeCancellable { response ->
            if (!response.isSuccessful) {
                throw HfrServerException(response.code, url.toString())
            }
            response.body.string()
        }
    }

    /**
     * #1112 / #221 — GET the GLOBAL staff directory (« Contacter un responsable »), the primary
     * source of the author-role badge.
     *
     * Wire shape (cf. `docs/specs/protocol-hfr.md` § Annuaire staff) — no authentication required :
     * `GET /message-smi-mp-aj.php?config=hfr.inc&user_id=0&responsable=1` (no `cat`). The response
     * is a small AJAX HTML fragment (a `<table class="main">` of `a.s1Topic` anchors) parsed by
     * [fr.forumhfr.redface2.core.parser.staff.StaffParser].
     *
     * Uses the [anonymous] client : the directory is public and global (indexed by pseudo, no
     * profileId), and a read must never mark drapeaux as read (prefetch-non-authentifié rule).
     *
     * No `withContext(ioDispatcher)` here : [executeCancellable] already runs the call off the
     * caller thread (same stance as [getProfile]).
     */
    suspend fun getStaffResponsables(): String {
        val url = baseUrl.newBuilder()
            .addPathSegment("message-smi-mp-aj.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("user_id", "0")
            .addQueryParameter("responsable", "1")
            .build()
        val request = Request.Builder().url(url).get().build()
        return anonymous.newDiagnosticCall(request).executeCancellable { response ->
            if (!response.isSuccessful) {
                throw HfrServerException(response.code, url.toString())
            }
            response.body.string()
        }
    }

    /**
     * Issue #277 — resolves the real topic page of a post by letting HFR's server-side
     * redirect answer for us.
     *
     * HFR's search result hrefs ALWAYS carry `page=1` (verified 2026-06-10 on both the
     * anonymous and the authenticated captures : 34/34 anchors), so the page in the href
     * is useless for navigation. The actual page is resolved server-side : requesting
     * `forum2.php?config=hfr.inc&cat={cat}&post={post}&page=1&numreponse={numreponse}`
     * returns a 301 whose `Location` is the **relative** pretty URL of the right page,
     * with a `#t{numreponse}` fragment. Live proof (2026-06-10, anonymous) :
     *
     * `GET …forum2.php?config=hfr.inc&cat=23&post=35421&page=1&numreponse=2786758`
     * → `301 Location: /hfr/gsmgpspda/redface-dev-sujet_35421_3.htm#t2786758` (page 3).
     *
     * The pretty path may or may not include the sub-category segment — callers must
     * anchor on the `sujet_{post}_{page}.htm` segment, never on path depth. Note that
     * [numreponse] is unique per **category**, not globally, hence the full
     * `(cat, post, numreponse)` tuple.
     *
     * Uses the [anonymousNoRedirect] client : anonymous because a probe must never
     * mark drapeaux as read (prefetch-non-authentifié rule), and no-follow because the
     * redirect target IS the payload — following it would download a full topic page
     * for nothing.
     *
     * @return the raw `Location` header of the 3xx response, or `null` when the
     * response is not a redirect, carries no `Location`, or the request fails with an
     * [IOException] (the caller falls back to the href page — never worse than today).
     */
    suspend fun resolveTopicPageUrl(cat: Int, post: Int, numreponse: Int): String? {
        val url = baseUrl.newBuilder()
            .addPathSegment("forum2.php")
            .addQueryParameter("config", "hfr.inc")
            .addQueryParameter("cat", cat.toString())
            .addQueryParameter("post", post.toString())
            .addQueryParameter("page", "1")
            .addQueryParameter("numreponse", numreponse.toString())
            .build()
        val request = Request.Builder().url(url).get().build()
        // The Location header is the only thing we want ; a network failure simply
        // degrades to the caller's fallback (search-href page). Other exception
        // kinds (cancellation, programming errors) keep propagating.
        @Suppress("SwallowedException")
        return try {
            anonymousNoRedirect.newDiagnosticCall(request).executeCancellable { response ->
                if (response.code in REDIRECT_CODE_RANGE) response.header("Location") else null
            }
        } catch (error: IOException) {
            null
        }
    }

    /**
     * Anonymous client variant that does NOT follow redirects, for callers that consume
     * the `Location` header itself (cf. [resolveTopicPageUrl]). Derived once — sharing
     * the connection pool / dispatcher of [anonymous] — instead of being rebuilt per call.
     *
     * The tight [HfrConstants.ProbeCallTimeout] (3 s vs the 30 s default) remains the probe's
     * intrinsic budget when its caller stays active. Coroutine cancellation can interrupt the call
     * through [executeCancellable], but it is not a substitute for a bounded OkHttp timeout when no
     * external cancellation occurs (promotion review finding).
     */
    private val anonymousNoRedirect: OkHttpClient by lazy {
        anonymous.newBuilder()
            .followRedirects(false)
            .callTimeout(HfrConstants.ProbeCallTimeout)
            .build()
    }

    /**
     * Maps [FlagType] to the WRITE-side `owntopic` bucket selector of `delflag.php` — and that
     * endpoint only (`addflag.php` ignores `owntopic` : favori-only, live-verified ; and the REST
     * `flag_owntopic` response field describes the strongest flag ON the topic, not the bucket,
     * cf. `Flag.kt`). Kept private to the network layer : the mapping is a wire detail of the
     * HFR contract, not a domain concept the rest of the app should know.
     */
    private fun FlagType.toOwntopic(): Int = when (this) {
        FlagType.CYAN -> 1
        FlagType.RED -> 2
        FlagType.FAVORITE -> 3
    }

    /**
     * Executes the call, returns the body as a UTF-8 string, and raises
     * [SessionExpiredException] if HFR redirected to the login page or returned the login form
     * inline. When [tracePrefix] is non-null, the OkHttp call up to headers is wrapped in
     * `<prefix>.network` and the body pull in `<prefix>.body_read` (cf. `docs/guides/profiling.md`).
     * Callers that don't belong to the topic parcours pass `null` to stay out of `rf2.topic.*`.
     *
     * Delegates to [executeCancellable], which owns the IO hop and keeps the cancellation bridge
     * active through both `.execute()` and the body read. Repositories may keep their own
     * `withContext` for defense in depth (notably to cover CPU-bound parsers in the same IO block),
     * but they are not required to do so to avoid `NetworkOnMainThreadException`.
     */
    private suspend fun Call.executeAuthenticatedHtml(
        tracePrefix: String? = null,
        checkLoginRedirect: Boolean = false,
        onRead: (Response) -> Unit = {},
    ): String =
        executeCancellable(tracePrefix) { response ->
            if (checkLoginRedirect) {
                response.hfrLoginRedirect()?.let { throw SessionExpiredException(it.toString()) }
            }
            if (!response.isSuccessful) {
                // #324 — typed so the read screens can tell a 5xx outage from a local
                // network cut (cf. core.domain.error.classifyHfrError).
                throw HfrServerException(response.code, response.request.url.toString())
            }
            val html = if (tracePrefix != null) {
                // Session-expiry detection (login redirect / login form sniff) runs after the
                // body is in memory, so its cost is negligible relative to body_read; not
                // worth a third section.
                trace("$tracePrefix.body_read") { response.body.string() }
            } else {
                response.body.string()
            }
            val finalUrl = response.request.url
            if (finalUrl.isLoginUrl() || html.looksLikeLoginPage()) {
                throw SessionExpiredException(finalUrl.toString())
            }
            onRead(response)
            html
        }

    private suspend fun OkHttpClient.newDiagnosticCall(request: Request): Call =
        newCall(request.withHfrDiagnostics(currentCoroutineContext()))

    /**
     * Runs this blocking call on [ioDispatcher] and consumes its response while the cancellable
     * continuation stays active. Cancelling the coroutine invokes OkHttp [Call.cancel], which
     * interrupts both a call waiting for headers and a body read already in progress. [Response]
     * remains scoped to `use`, so every success, failure, and cancellation path closes it.
     */
    private suspend fun <T> Call.executeCancellable(
        tracePrefix: String? = null,
        readResponse: (Response) -> T,
    ): T = withContext(ioDispatcher) {
        val call = this@executeCancellable
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            continuation.resumeWith(
                runCatching {
                    call.request().tag(HfrCallTag::class.java)?.executing()
                    val response = if (tracePrefix != null) {
                        trace("$tracePrefix.network") { call.execute() }
                    } else {
                        call.execute()
                    }
                    response.use(readResponse)
                },
            )
        }
    }

    private companion object {
        // Prefix consumed by `docs/guides/profiling.md` — keep in lockstep with the catalogue.
        private const val TOPIC_TRACE_PREFIX = "rf2.topic"
        private const val ORDER_BY_MATCHED_MESSAGE_DATE = "0"
        private const val ORDER_BY_LAST_TOPIC_REPLY = "1"
        private const val ADD_FLAG_IGNORED_OWNTOPIC = "0"

        // 3xx — any redirect status whose Location header points at the resolved pretty URL
        // (HFR serves 301 in practice, cf. resolveTopicPageUrl ; the range is defensive).
        private val REDIRECT_CODE_RANGE = 300..399
    }

}

private fun Response.hfrLoginRedirect(): HttpUrl? {
    if (code != 302) return null
    val origin = request.url
    return header("Location")?.let(origin::resolve)?.takeIf { target ->
        target.scheme == origin.scheme && target.host == origin.host && target.port == origin.port &&
            target.encodedPath == "/login.php"
    }
}

private fun HttpUrl.isLoginUrl(): Boolean =
    encodedPath.endsWith("/login.php") || encodedPath.endsWith("/login_validation.php")

private fun String.looksLikeLoginPage(): Boolean {
    val lower = lowercase()
    return "login_validation.php" in lower &&
        "name=\"pseudo\"" in lower &&
        "name=\"password\"" in lower
}
