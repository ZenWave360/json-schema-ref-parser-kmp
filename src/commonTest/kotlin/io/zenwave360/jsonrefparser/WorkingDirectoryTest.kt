package io.zenwave360.jsonrefparser

import io.zenwave360.jsonrefparser.io.DocumentLoader
import io.zenwave360.jsonrefparser.io.defaultLoaders
import io.zenwave360.jsonrefparser.platform.RefParserPlatform
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class WorkingDirectoryTest {
    @Test
    fun cwdUriIsAbsoluteDirectory() {
        if (!RefParserPlatform.isAvailable(RefParserPlatform.FILESYSTEM)) {
            assertFailsWith<io.zenwave360.jsonrefparser.platform.CapabilityUnavailableException> { RefParserPlatform.workingDirectoryUri() }
            return
        }
        val uri = RefParserPlatform.workingDirectoryUri()
        assertTrue(uri.startsWith("file:///"), uri)
        assertTrue(uri.endsWith("/"), uri)
        assertTrue(!uri.contains("\\"), uri)
    }

    @Test
    fun relativeRefsResolveAgainstCwd() = runTest {
        if (!RefParserPlatform.isAvailable(RefParserPlatform.FILESYSTEM)) return@runTest
        val cwd = RefParserPlatform.workingDirectoryUri()
        val ext = object : DocumentLoader {
            override fun canLoad(uri: String) = uri == cwd + "ext.yml"
            override suspend fun load(uri: String) = "X:\n  type: integer\n"
        }
        val doc = RefParser.fromText(
            "p:\n  \$ref: 'ext.yml#/X'\n",
            baseUri = cwd,
            loaders = listOf(ext) + defaultLoaders(emptyList()),
        ).dereference().getParsedDocument()
        assertEquals("integer", (doc.schema["p"] as Map<*, *>)["type"])
    }

    @Test
    fun defaultBaseUriUnchanged() = runTest {
        val doc = RefParser.fromText("a: 1").dereference().getParsedDocument()
        assertEquals("memory://anonymous", doc.documentLocations.keys.single())
    }
}
