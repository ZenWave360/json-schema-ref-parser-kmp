package io.zenwave360.jsonrefparser.io

import java.net.URI
import java.net.URLDecoder

/**
 * HTTP proxy for [HttpLoader] (JVM). Credentials, when present, are sent as `Proxy-Authorization: Basic`
 * (and through a per-connection authenticator). Note: Basic auth for HTTPS tunnels (CONNECT) is disabled by
 * default in the JDK; start the JVM with `-Djdk.http.auth.tunneling.disabledSchemes=""` to enable it.
 *
 * @param noProxy hosts that bypass the proxy: `*`, `example.com` (also matches subdomains) or `.example.com`.
 */
data class HttpProxy @JvmOverloads constructor(
    val host: String,
    val port: Int,
    val username: String? = null,
    val password: String? = null,
    val noProxy: List<String> = emptyList(),
) {
    /** `false` when [targetHost] is excluded through [noProxy]. */
    fun appliesTo(targetHost: String): Boolean {
        val h = targetHost.lowercase()
        return noProxy.none { raw ->
            val pattern = raw.trim().lowercase().substringBefore(':').removePrefix("*").removePrefix(".")
            raw.trim() == "*" || (pattern.isNotEmpty() && (h == pattern || h.endsWith(".$pattern")))
        }
    }

    companion object {
        /**
         * Reads the proxy for [uri] from the environment: `HTTPS_PROXY` for https, `HTTP_PROXY` for http, then
         * `ALL_PROXY` (lower-case names win), honoring `NO_PROXY`. Value format: `[http://][user:pass@]host:port`.
         * Returns `null` when none is set or the host is excluded.
         */
        @JvmStatic
        @JvmOverloads
        fun fromEnvironment(uri: String, env: Map<String, String> = System.getenv()): HttpProxy? {
            fun get(name: String) = (env[name.lowercase()] ?: env[name.uppercase()])?.takeIf { it.isNotBlank() }
            val https = uri.startsWith("https://")
            val value = (if (https) get("https_proxy") else get("http_proxy")) ?: get("all_proxy") ?: return null
            val noProxy = get("no_proxy")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
            val parsed = URI.create(if (value.contains("://")) value else "http://$value")
            val host = parsed.host ?: return null
            val creds = parsed.rawUserInfo?.split(':', limit = 2)
            val proxy = HttpProxy(
                host = host,
                port = if (parsed.port >= 0) parsed.port else 80,
                username = creds?.getOrNull(0)?.let { URLDecoder.decode(it, "UTF-8") },
                password = creds?.getOrNull(1)?.let { URLDecoder.decode(it, "UTF-8") },
                noProxy = noProxy,
            )
            val targetHost = URI.create(uri).host ?: return proxy
            return if (proxy.appliesTo(targetHost)) proxy else null
        }
    }
}
