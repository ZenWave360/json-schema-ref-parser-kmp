package io.zenwave360.jsonrefparser.io

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.engine.ProxyBuilder
import io.ktor.client.engine.http
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpHeaders
import io.zenwave360.jsonrefparser.model.AuthenticationType
import io.zenwave360.jsonrefparser.model.AuthenticationValue

/**
 * Loads schema documents over HTTP/HTTPS (Kotlin/Native, Ktor: curl on Linux/macOS, WinHTTP on Windows).
 * Mirrors the JVM loader: [AuthenticationValue] header/query injection with URL matching, manual redirects
 * (301/302/303/307/308, max 10), `Accept`/`User-Agent` headers, [HttpProxy] and proxy-from-environment.
 *
 * Differences from the JVM loader: a 404 throws [HttpStatusException] (as on JS) rather than a
 * `FileNotFoundException` wrapping it; proxy credentials are sent as a plain `Proxy-Authorization` request header.
 */
class HttpLoader private constructor(
    private val auth: List<AuthenticationValue>,
    private val proxy: HttpProxy?,
    private val proxyFromEnvironment: Boolean,
) : AuthenticatedLoader {

    constructor(auth: List<AuthenticationValue> = emptyList()) : this(auth, null, false)

    /** A copy that routes requests through [proxy] (unless excluded by its `noProxy`); `null` = direct. */
    fun withProxy(proxy: HttpProxy?): HttpLoader = HttpLoader(auth, proxy, proxyFromEnvironment)

    /** A copy that, when no explicit [withProxy] is set, reads the proxy per URL from the environment ([HttpProxy.fromEnvironment]). */
    fun withProxyFromEnvironment(enabled: Boolean = true): HttpLoader = HttpLoader(auth, proxy, enabled)

    override fun withAuthentication(extra: List<AuthenticationValue>): HttpLoader =
        HttpLoader(auth + extra, proxy, proxyFromEnvironment)

    /** Proxy for [uri]: the explicit [proxy] (unless excluded by `noProxy`), else the environment one when enabled. */
    internal fun proxyFor(uri: String): HttpProxy? {
        val explicit = proxy
        if (explicit != null) {
            val host = HttpProxy.hostOf(uri)
            return if (host == null || explicit.appliesTo(host)) explicit else null
        }
        return if (proxyFromEnvironment) HttpProxy.fromEnvironment(uri) else null
    }

    override fun canLoad(uri: String): Boolean =
        uri.startsWith("http://") || uri.startsWith("https://")

    override suspend fun load(uri: String): String {
        var currentUri = applyQueryAuth(cleanUrl(uri))
        var redirectCount = 0
        while (redirectCount < 10) {
            val target = currentUri
            val p = proxyFor(target)
            val client = HttpClient {
                followRedirects = false
                expectSuccess = false
                engine {
                    if (p != null) proxy = ProxyBuilder.http("http://${p.host}:${p.port}")
                }
            }
            try {
                val response: HttpResponse = client.get(target) {
                    for (a in auth) {
                        if (a.type == AuthenticationType.HEADER && a.matches(target)) header(a.key, a.value)
                    }
                    header(HttpHeaders.Accept, "application/json, application/yaml, */*")
                    header(HttpHeaders.UserAgent, "json-schema-ref-parser-kmp")
                    if (p?.username != null) {
                        header(HttpHeaders.ProxyAuthorization, "Basic " + base64("${p.username}:${p.password ?: ""}"))
                    }
                }
                val status = response.status.value
                if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                    val location = response.headers[HttpHeaders.Location] ?: break
                    currentUri = resolveLocation(target, location)
                    redirectCount++
                    continue
                }
                if (status >= 400) throw HttpStatusException(status, response.status.description, target)
                return response.readRawBytes().decodeToString()
            } finally {
                client.close()
            }
        }
        throw RuntimeException("Too many redirects for: $uri")
    }

    private fun cleanUrl(url: String): String =
        url.replace("{", "%7B").replace("}", "%7D").replace(" ", "%20")

    private fun applyQueryAuth(url: String): String {
        val params = auth
            .filter { it.type == AuthenticationType.QUERY && it.matches(url) }
            .map { "${encode(it.key)}=${encode(it.value)}" }
        if (params.isEmpty()) return url
        val separator = if (url.contains("?")) "&" else "?"
        return url + separator + params.joinToString("&")
    }

    /** `application/x-www-form-urlencoded` encoding, like `java.net.URLEncoder`. */
    private fun encode(value: String): String = buildString {
        for (b in value.encodeToByteArray()) {
            val c = (b.toInt() and 0xFF).toChar()
            when {
                c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '.' || c == '-' || c == '*' || c == '_' -> append(c)
                c == ' ' -> append('+')
                else -> append('%').append("0123456789ABCDEF"[(b.toInt() shr 4) and 0xF]).append("0123456789ABCDEF"[b.toInt() and 0xF])
            }
        }
    }

    private fun resolveLocation(base: String, location: String): String = when {
        location.startsWith("http://") || location.startsWith("https://") -> location
        location.startsWith("//") -> base.substringBefore("://") + ":" + location
        location.startsWith("/") -> base.substringBefore("://") + "://" + base.substringAfter("://").substringBefore('/') + location
        else -> base.substringBefore('?').substringBeforeLast('/') + "/" + location
    }

    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    private fun base64(s: String): String = kotlin.io.encoding.Base64.encode(s.encodeToByteArray())
}
