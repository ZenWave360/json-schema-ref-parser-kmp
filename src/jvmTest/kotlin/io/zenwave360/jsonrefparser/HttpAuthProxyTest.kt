package io.zenwave360.jsonrefparser

import com.sun.net.httpserver.HttpServer
import io.zenwave360.jsonrefparser.io.HttpLoader
import io.zenwave360.jsonrefparser.io.HttpProxy
import io.zenwave360.jsonrefparser.io.HttpStatusException
import io.zenwave360.jsonrefparser.model.AuthenticationValue
import kotlinx.coroutines.test.runTest
import java.net.InetSocketAddress
import java.util.Base64
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HttpAuthProxyTest {
    private fun <T> withServer(handler: (com.sun.net.httpserver.HttpExchange) -> Unit, block: suspend (Int) -> T): T {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val executor = Executors.newSingleThreadExecutor()
        server.executor = executor
        server.createContext("/") { ex -> handler(ex) }
        server.start()
        try {
            return kotlinx.coroutines.runBlocking { block(server.address.port) }
        } finally {
            server.stop(0)
            executor.shutdownNow()
        }
    }

    private fun respond(ex: com.sun.net.httpserver.HttpExchange, status: Int, body: String = "") {
        val bytes = body.toByteArray()
        ex.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) ex.responseBody.use { it.write(bytes) } else ex.close()
    }

    @Test
    fun withAuthenticationReachesDefaultHttpLoader() {
        var seen: String? = null
        withServer({ ex -> seen = ex.requestHeaders.getFirst("Authorization"); respond(ex, 200, "a: 1") }) { port ->
            val doc = RefParser("http://127.0.0.1:$port/root.yml")
                .withAuthentication(AuthenticationValue("Authorization", "Bearer tok", urlPatterns = listOf(".*127\\.0\\.0\\.1.*")))
                .dereference().getParsedDocument()
            assertEquals("1", doc.schema["a"].toString())
        }
        assertEquals("Bearer tok", seen)
    }

    @Test
    fun constructorAuthReachesDefaultHttpLoader() {
        var seen: String? = null
        withServer({ ex -> seen = ex.requestHeaders.getFirst("Authorization"); respond(ex, 200, "a: 1") }) { port ->
            RefParser("http://127.0.0.1:$port/root.yml", auth = listOf(AuthenticationValue("Authorization", "Bearer c"))).dereference()
        }
        assertEquals("Bearer c", seen)
    }

    @Test
    fun withAuthenticationAccumulatesOnExplicitLoader() = runTest {
        var seen: String? = null
        withServer({ ex -> seen = ex.requestHeaders.getFirst("X-Key"); respond(ex, 200, "a: 1") }) { port ->
            val parser = RefParser("http://127.0.0.1:$port/root.yml").withLoaders(HttpLoader())
                .withAuthentication(AuthenticationValue("X-Key", "k"))
            parser.dereference()
        }
        assertEquals("k", seen)
    }

    @Test
    fun explicitProxyRoutesRequestWithCredentials() {
        var uri: String? = null
        var proxyAuth: String? = null
        withServer({ ex ->
            uri = ex.requestURI.toString(); proxyAuth = ex.requestHeaders.getFirst("Proxy-Authorization")
            respond(ex, 200, "b: 2")
        }) { port ->
            val loader = HttpLoader().withProxy(HttpProxy("127.0.0.1", port, "u", "p"))
            assertEquals("b: 2", loader.load("http://example.invalid/x.yml"))
        }
        assertEquals("http://example.invalid/x.yml", uri)
        assertEquals("Basic " + Base64.getEncoder().encodeToString("u:p".toByteArray()), proxyAuth)
    }

    @Test
    fun proxyFromEnvironmentOptIn() {
        var hits = 0
        withServer({ ex -> hits++; respond(ex, 200, "b: 2") }) { port ->
            val env = mapOf("HTTP_PROXY" to "http://127.0.0.1:$port")
            val proxy = HttpProxy.fromEnvironment("http://example.invalid/x.yml", env)
            assertNotNull(proxy)
            assertEquals("b: 2", HttpLoader().withProxy(proxy).load("http://example.invalid/x.yml"))
        }
        assertEquals(1, hits)
    }

    @Test
    fun environmentParsing() {
        val env = mapOf("https_proxy" to "http://us%40r:pw@proxy.corp:3128", "NO_PROXY" to "localhost,.internal.com")
        val p = HttpProxy.fromEnvironment("https://api.example.com/x", env)!!
        assertEquals("proxy.corp", p.host)
        assertEquals(3128, p.port)
        assertEquals("us@r", p.username)
        assertEquals("pw", p.password)
        assertNull(HttpProxy.fromEnvironment("https://a.internal.com/x", env))
        assertNull(HttpProxy.fromEnvironment("https://localhost/x", env))
        assertNull(HttpProxy.fromEnvironment("http://api.example.com/x", env)) // no HTTP_PROXY
        assertNull(HttpProxy.fromEnvironment("https://x/y", emptyMap()))
        val all = HttpProxy.fromEnvironment("http://x.org/y", mapOf("ALL_PROXY" to "proxy:8080"))!!
        assertEquals(8080, all.port)
    }

    @Test
    fun noProxyMatching() {
        val p = HttpProxy("h", 1, noProxy = listOf("example.com", ".foo.org", "bar:80"))
        assertFalse(p.appliesTo("example.com"))
        assertFalse(p.appliesTo("api.example.com"))
        assertFalse(p.appliesTo("x.foo.org"))
        assertFalse(p.appliesTo("bar"))
        assertTrue(p.appliesTo("other.com"))
        assertTrue(p.appliesTo("notexample.com"))
        assertFalse(HttpProxy("h", 1, noProxy = listOf("*")).appliesTo("any"))
    }

    @Test
    fun noProxyHostGoesDirect() {
        var direct = false
        withServer({ ex -> direct = true; respond(ex, 200, "c: 3") }) { port ->
            val loader = HttpLoader().withProxy(HttpProxy("127.0.0.1", 1, noProxy = listOf("127.0.0.1")))
            assertEquals("c: 3", loader.load("http://127.0.0.1:$port/x.yml"))
        }
        assertTrue(direct)
    }

    @Test
    fun statusErrorsAreTyped() {
        withServer({ ex -> respond(ex, if (ex.requestURI.path == "/nf") 404 else 403) }) { port ->
            val e = assertFailsWith<HttpStatusException> { HttpLoader().load("http://127.0.0.1:$port/forbidden") }
            assertEquals(403, e.status)
            assertTrue(e.url.endsWith("/forbidden"))
            assertTrue(e.message!!.contains("HTTP 403"))
            val nf = assertFailsWith<java.io.FileNotFoundException> { HttpLoader().load("http://127.0.0.1:$port/nf") }
            assertEquals(404, (nf.cause as HttpStatusException).status)
        }
    }
}
