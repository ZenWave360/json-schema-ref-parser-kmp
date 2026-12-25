package io.zenwave360.jsonrefparser

import io.zenwave360.jsonrefparser.io.FileLoader
import io.zenwave360.jsonrefparser.io.HttpLoader
import io.zenwave360.jsonrefparser.io.HttpProxy
import io.zenwave360.jsonrefparser.platform.RefParserPlatform
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.FileNotFoundException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NativeLoadersTest {
    private val fixture = "GH-18.json"
    private val expected get() = readTestFile(fixture)

    @Test
    fun capabilities() {
        assertEquals("native", RefParserPlatform.name)
        assertTrue(RefParserPlatform.isAvailable(RefParserPlatform.FILESYSTEM))
        assertTrue(RefParserPlatform.isAvailable(RefParserPlatform.HTTP))
        assertFalse(RefParserPlatform.isAvailable(RefParserPlatform.CLASSPATH))
    }

    @Test
    fun filePathParsing() {
        assertEquals("C:/x/y.yml", FileLoader.toFilePath("file:///C:/x/y.yml"))
        assertEquals("/x/y.yml", FileLoader.toFilePath("file:///x/y.yml"))
        assertEquals("/x/a b.yml", FileLoader.toFilePath("file:///x/a%20b.yml#/foo"))
        assertEquals("C:\\x\\y.yml", FileLoader.toFilePath("C:\\x\\y.yml"))
        assertEquals("rel/y.yml", FileLoader.toFilePath("rel/y.yml"))
    }

    @Test
    fun loadsRelativeAbsoluteAndFileUri() = runTest {
        val loader = FileLoader()
        val relative = "src/commonTest/resources/$fixture"
        assertEquals(expected, loader.load(relative))
        val uri = testResourceUri(fixture)
        assertTrue(uri.startsWith("file:///"), uri)
        assertEquals(expected, loader.load(uri))
        val absolute = FileLoader.toFilePath(uri)
        assertEquals(expected, loader.load(absolute))
        // Windows-style absolute path with backslashes
        if (absolute.length > 2 && absolute[1] == ':') assertEquals(expected, loader.load(absolute.replace('/', '\\')))
    }

    @Test
    fun missingFileThrowsNotFound() = runTest {
        assertFailsWith<FileNotFoundException> { FileLoader().load("no/such/file.yml") }
        assertFailsWith<FileNotFoundException> { FileLoader().load("file:///no/such/file.yml") }
    }

    @Test
    fun httpLoaderConstructionAndProxy() {
        val loader = HttpLoader()
        assertTrue(loader.canLoad("https://example.com/a.yml"))
        assertFalse(loader.canLoad("file:///a.yml"))
        assertNull(loader.proxyFor("http://example.com/"))
        val p = HttpProxy("proxy", 3128, noProxy = listOf("internal.com"))
        val withProxy = loader.withProxy(p)
        assertEquals(p, withProxy.proxyFor("http://example.com/"))
        assertNull(withProxy.proxyFor("http://api.internal.com/x"))
    }

    @Test
    fun proxyFromEnvironment() {
        val env = mapOf("HTTPS_PROXY" to "http://u%40x:pw@proxy.local:8080", "NO_PROXY" to "localhost,.corp.com")
        val p = assertNotNull(HttpProxy.fromEnvironment("https://example.com/a") { env[it] })
        assertEquals("proxy.local", p.host)
        assertEquals(8080, p.port)
        assertEquals("u@x", p.username)
        assertEquals("pw", p.password)
        assertNull(HttpProxy.fromEnvironment("https://a.corp.com/a") { env[it] })
        assertNull(HttpProxy.fromEnvironment("http://example.com/a") { env[it] })
    }

    @Test
    fun refParserLoadsFromFileUri() = runTest {
        val doc = RefParser(testResourceUri("GH-36/root.json")).dereference().getParsedDocument()
        assertNotNull(doc.schema)
    }
}
