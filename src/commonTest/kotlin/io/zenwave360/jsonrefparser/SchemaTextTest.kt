package io.zenwave360.jsonrefparser

import io.zenwave360.jsonrefparser.model.SchemaParseException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SchemaTextTest {

    @Test
    fun parsesYamlIntoMapContractPreservingKeyOrder() {
        val root = SchemaText.parse("z: 1\na:\n  - x\n  - 2.5\n  - true\n  - null\nm: {\$ref: '#/z'}\n")
        root as Map<*, *>
        assertEquals(listOf("z", "a", "m"), root.keys.toList())
        assertEquals(1L, root["z"])
        assertEquals(listOf("x", 2.5, true, null), root["a"])
        // no $ref resolution
        assertEquals(mapOf("\$ref" to "#/z"), root["m"])
    }

    @Test
    fun parsesJsonAndTopLevelArraysAndScalars() {
        assertEquals(mapOf("b" to "x", "a" to listOf(1L)), SchemaText.parse("""{"b":"x","a":[1]}"""))
        assertEquals(listOf(mapOf("a" to 1L)), SchemaText.parse("""[{"a":1}]"""))
        assertEquals("hello", SchemaText.parse("hello"))
        assertEquals(emptyMap<String, Any?>(), SchemaText.parse(""))
    }

    @Test
    fun parseDocumentHasLocations() {
        val doc = SchemaText.parseDocument("a:\n  b: 1\n", "memory://x.yml")
        assertEquals(1, doc.locations["/a/b"]?.line)
        assertEquals("memory://x.yml", doc.locations["/a/b"]?.file)
        assertEquals(1L, (doc.schema["a"] as Map<*, *>)["b"])
    }

    @Test
    fun invalidTextThrowsTypedExceptionWithPosition() {
        val e = assertFailsWith<SchemaParseException> { SchemaText.parse("a: 1\nb: [1, 2\nc: 3\n", "memory://bad.yml") }
        assertEquals("memory://bad.yml", e.uri)
        assertTrue(e.line != null && e.line!! >= 1, "line: ${e.line}")
        assertTrue(e.column != null)
        assertTrue(e.message!!.contains("memory://bad.yml"))
        assertFailsWith<SchemaParseException> { SchemaText.parse("""{"a": 1""") }
    }
}
