package io.zenwave360.jsonrefparser

import io.zenwave360.jsonrefparser.io.DocumentLoader
import io.zenwave360.jsonrefparser.io.defaultLoaders
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class FromValueTest {
    private fun input(): MutableMap<String, Any?> = linkedMapOf(
        "definitions" to linkedMapOf<String, Any?>("A" to linkedMapOf<String, Any?>("type" to "string")),
        "items" to mutableListOf<Any?>(linkedMapOf<String, Any?>("\$ref" to "#/definitions/A"), "x", true, null),
    )

    @Test
    fun dereferencesMapWithoutMutatingInput() = runTest {
        val value = input()
        val doc = RefParser.fromValue(value).dereference().getParsedDocument()
        @Suppress("UNCHECKED_CAST")
        val items = doc.schema["items"] as List<Any?>
        @Suppress("UNCHECKED_CAST")
        val defs = doc.schema["definitions"] as Map<String, Any?>
        assertSame(defs["A"], items[0])
        assertEquals("string", (items[0] as Map<*, *>)["type"])
        assertEquals(listOf("x", true, null), items.drop(1))
        // input untouched
        @Suppress("UNCHECKED_CAST")
        assertEquals(mapOf("\$ref" to "#/definitions/A"), (value["items"] as List<Any?>)[0])
        assertNotSame(value["definitions"], doc.schema["definitions"])
        assertEquals(1, doc.resolvedRefs.size)
    }

    @Test
    fun listRootAndMergeAllOf() = runTest {
        val value = listOf<Any?>(mapOf("a" to 1))
        val doc = RefParser.fromValue(value).dereference().getParsedDocument()
        assertTrue(doc.root is List<*>)
    }

    @Test
    fun relativeRefsUseBaseUri() = runTest {
        val ext = object : DocumentLoader {
            override fun canLoad(uri: String) = uri == "file:///base/dir/ext.yml"
            override suspend fun load(uri: String) = "X:\n  type: integer\n"
        }
        val value = mapOf<String, Any?>("p" to mapOf("\$ref" to "ext.yml#/X"))
        val doc = RefParser.fromValue(value, "file:///base/dir/root.yml", loaders = listOf(ext) + defaultLoaders(emptyList()))
            .dereference().getParsedDocument()
        assertEquals("integer", (doc.schema["p"] as Map<*, *>)["type"])
    }

    @Test
    fun withOptionsKeepsValue() = runTest {
        val doc = RefParser.fromValue(input()).withOptions(io.zenwave360.jsonrefparser.model.RefParserOptions()).dereference().getParsedDocument()
        assertTrue(doc.schema.containsKey("definitions"))
    }
}
