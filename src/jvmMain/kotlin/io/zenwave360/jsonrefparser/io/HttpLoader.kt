package io.zenwave360.jsonrefparser.io

import io.zenwave360.jsonrefparser.model.AuthenticationValue
import io.zenwave360.jsonrefparser.model.AuthenticationType
import java.io.FileNotFoundException
import java.net.Authenticator
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.util.Base64
import java.net.URI
import java.net.URLEncoder

/**
 * Loads schema documents over HTTP/HTTPS.
 * Supports [AuthenticationValue] header injection with URL matching.
 */
class HttpLoader private constructor(
    private val auth: List<AuthenticationValue>,
    private val proxy: HttpProxy?,
    private val proxyFromEnvironment: Boolean,
) : AuthenticatedLoader {

    @JvmOverloads
    constructor(auth: List<AuthenticationValue> = emptyList()) : this(auth, null, false)

    /** A copy that routes requests through [proxy] (unless excluded by its `noProxy`); `null` = direct/JDK defaults. */
    fun withProxy(proxy: HttpProxy?): HttpLoader = HttpLoader(auth, proxy, proxyFromEnvironment)

    /**
     * A copy that, when no explicit [withProxy] is set, reads the proxy per URL from `HTTPS_PROXY`/`HTTP_PROXY`/
     * `ALL_PROXY`/`NO_PROXY` ([HttpProxy.fromEnvironment]).
     */
    @JvmOverloads
    fun withProxyFromEnvironment(enabled: Boolean = true): HttpLoader = HttpLoader(auth, proxy, enabled)

    override fun withAuthentication(extra: List<AuthenticationValue>): HttpLoader =
        HttpLoader(auth + extra, proxy, proxyFromEnvironment)

    /** Proxy for [uri]: the explicit [proxy] (unless excluded by `noProxy`), else the environment one when enabled. */
    private fun proxyFor(uri: String): HttpProxy? {
        val explicit = proxy
        if (explicit != null) {
            val host = URI.create(uri).host
            return if (host == null || explicit.appliesTo(host)) explicit else null
        }
        return if (proxyFromEnvironment) HttpProxy.fromEnvironment(uri) else null
    }

    private fun open(uri: String): HttpURLConnection {
        val url = URI.create(uri).toURL()
        val p = proxyFor(uri) ?: return url.openConnection() as HttpURLConnection
        val jProxy = Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved(p.host, p.port))
        val conn = url.openConnection(jProxy) as HttpURLConnection
        if (p.username != null) {
            val password = p.password ?: ""
            val token = Base64.getEncoder().encodeToString("${p.username}:$password".toByteArray(Charsets.UTF_8))
            conn.setRequestProperty("Proxy-Authorization", "Basic $token")
            conn.setAuthenticator(object : Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication? =
                    if (requestorType == RequestorType.PROXY) PasswordAuthentication(p.username, password.toCharArray()) else null
            })
        }
        return conn
    }

    override fun canLoad(uri: String): Boolean =
        uri.startsWith("http://") || uri.startsWith("https://")

    override suspend fun load(uri: String): String {
        var currentUri = applyQueryAuth(cleanUrl(uri))
        var redirectCount = 0

        while (redirectCount < 10) {
            val conn = open(currentUri)

            // Inject matching auth headers
            for (a in auth) {
                if (a.type == AuthenticationType.HEADER && a.matches(currentUri)) {
                    conn.setRequestProperty(a.key, a.value)
                }
            }
            conn.setRequestProperty("Accept", "application/json, application/yaml, */*")
            conn.setRequestProperty("User-Agent", "json-schema-ref-parser-kmp")

            conn.connect()
            val status = conn.responseCode
            if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                // Query-param auth is currently applied only to the initial URL before the redirect loop.
                // If we later need redirect-aware query auth parity, re-apply applyQueryAuth(...) here.
                currentUri = conn.getHeaderField("Location") ?: break
                redirectCount++
                conn.disconnect()
                continue
            }
            if (status >= 400) {
                val error = HttpStatusException(status, conn.responseMessage ?: "", currentUri)
                if (status == 404) throw FileNotFoundException("HTTP 404: $currentUri").apply { initCause(error) }
                throw error
            }

            return conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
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

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
}
