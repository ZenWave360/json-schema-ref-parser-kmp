package io.zenwave360.jsonrefparser.io

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import platform.posix.getenv

/**
 * HTTP proxy for [HttpLoader] (Kotlin/Native). Credentials, when present, are sent as `Proxy-Authorization: Basic`.
 * Note: unlike the JVM there is no per-connection authenticator, and the header is sent on the request itself;
 * whether it reaches the proxy for HTTPS (CONNECT) depends on the engine (curl on Linux/macOS, WinHTTP on Windows).
 *
 * @param noProxy hosts that bypass the proxy: `*`, `example.com` (also matches subdomains) or `.example.com`.
 */
data class HttpProxy(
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
         * Returns `null` when none is set or the host is excluded. [env] looks up a variable (default: process env).
         */
        @OptIn(ExperimentalForeignApi::class)
        fun fromEnvironment(uri: String, env: (String) -> String? = { getenv(it)?.toKString() }): HttpProxy? {
            fun get(name: String) = (env(name.lowercase()) ?: env(name.uppercase()))?.takeIf { it.isNotBlank() }
            val https = uri.startsWith("https://")
            val value = (if (https) get("https_proxy") else get("http_proxy")) ?: get("all_proxy") ?: return null
            val noProxy = get("no_proxy")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
            val authority = value.substringAfter("://").substringBefore('/')
            val userInfo = if ('@' in authority) authority.substringBeforeLast('@') else null
            val hostPort = authority.substringAfterLast('@')
            val host = hostPort.substringBeforeLast(':').takeIf { ':' in hostPort } ?: hostPort
            if (host.isEmpty()) return null
            val port = if (':' in hostPort) hostPort.substringAfterLast(':').toIntOrNull() ?: 80 else 80
            val creds = userInfo?.split(':', limit = 2)
            val proxy = HttpProxy(
                host = host,
                port = port,
                username = creds?.getOrNull(0)?.let { FileLoader.percentDecode(it) },
                password = creds?.getOrNull(1)?.let { FileLoader.percentDecode(it) },
                noProxy = noProxy,
            )
            val targetHost = hostOf(uri) ?: return proxy
            return if (proxy.appliesTo(targetHost)) proxy else null
        }

        internal fun hostOf(uri: String): String? {
            val authority = uri.substringAfter("://", "").substringBefore('/').substringBefore('?').substringBefore('#')
            val hostPort = authority.substringAfterLast('@')
            val host = if (hostPort.startsWith("[")) hostPort.substringBefore(']') + "]" else hostPort.substringBefore(':')
            return host.takeIf { it.isNotEmpty() }
        }
    }
}
