package io.zenwave360.jsonrefparser.io

import io.zenwave360.jsonrefparser.model.AuthenticationValue
import io.zenwave360.jsonrefparser.model.AuthenticationType
import kotlinx.coroutines.await

// External declaration for the global `fetch` API (Node.js 18+, browsers and Web Workers)
@JsName("fetch")
private external fun nativeFetch(url: String, init: dynamic = definedExternally): kotlin.js.Promise<dynamic>

@JsName("encodeURIComponent")
private external fun nativeEncodeURIComponent(value: String): String

/**
 * Loads schema documents over HTTP/HTTPS using the global `fetch` API, on Node.js and in browsers.
 * Supports [AuthenticationValue] header injection with URL matching.
 *
 * [withDispatcher] (Node.js only) sets a dispatcher passed to `fetch` as `init.dispatcher`; use it to set a
 * proxy, e.g. an `undici` `ProxyAgent`. Node's global `fetch` does not read `HTTPS_PROXY` unless Node 24+ runs with
 * `NODE_USE_ENV_PROXY=1`. Failures with a status >= 400 throw [HttpStatusException].
 */
class FetchLoader private constructor(
    private val auth: List<AuthenticationValue>,
    private val dispatcher: dynamic,
) : AuthenticatedLoader {

    constructor(auth: List<AuthenticationValue> = emptyList()) : this(auth, null)

    /** A copy that passes [dispatcher] (an undici dispatcher, Node.js only) to `fetch`. */
    fun withDispatcher(dispatcher: dynamic): FetchLoader = FetchLoader(auth, dispatcher)

    override fun withAuthentication(extra: List<AuthenticationValue>): FetchLoader =
        FetchLoader(auth + extra, dispatcher)

    override fun canLoad(uri: String): Boolean =
        uri.startsWith("http://") || uri.startsWith("https://")

    override suspend fun load(uri: String): String {
        // Query-param auth is currently applied once to the request URL before fetch().
        // If redirect-aware query auth parity is needed later, this loader will need explicit redirect handling.
        val requestUri = applyQueryAuth(uri)
        val headers: dynamic = js("{}")
        headers["Accept"] = "application/json, application/yaml, */*"
        for (a in auth) {
            if (a.type == AuthenticationType.HEADER && a.matches(requestUri)) {
                headers[a.key] = a.value
            }
        }

        val init: dynamic = js("{}")
        init["headers"] = headers
        // Node only: an undici dispatcher (e.g. `new ProxyAgent(url)`) routes the request through a proxy
        if (dispatcher != null && dispatcher != undefined) init["dispatcher"] = dispatcher

        val response: dynamic = fetchFailure(requestUri) { nativeFetch(requestUri, init).await() }
        val status = response.status as Int
        if (status >= 400) throw HttpStatusException(status, (response.statusText as String?) ?: "", requestUri)

        return fetchFailure(requestUri) { (response.text() as kotlin.js.Promise<String>).await() }
    }

    /** Runs [block], turning a native rejection (e.g. `TypeError: fetch failed`) into a Kotlin exception. */
    private suspend fun <T> fetchFailure(uri: String, block: suspend () -> T): T =
        try {
            block()
        } catch (e: dynamic) {
            if (e is Exception) throw e
            val message = (e?.message as? String)?.takeIf { it.isNotBlank() } ?: e.toString()
            throw RuntimeException("Failed to fetch $uri: $message", e as? Throwable)
        }

    private fun applyQueryAuth(url: String): String {
        val params = auth
            .filter { it.type == AuthenticationType.QUERY && it.matches(url) }
            .map { "${encode(it.key)}=${encode(it.value)}" }
        if (params.isEmpty()) return url
        val separator = if (url.contains("?")) "&" else "?"
        return url + separator + params.joinToString("&")
    }

    private fun encode(value: String): String = nativeEncodeURIComponent(value)
}
