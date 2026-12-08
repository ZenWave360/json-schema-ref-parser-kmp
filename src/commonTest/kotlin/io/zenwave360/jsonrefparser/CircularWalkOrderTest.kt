package io.zenwave360.jsonrefparser

import io.zenwave360.jsonrefparser.io.DocumentLoader
import io.zenwave360.jsonrefparser.io.defaultLoaders
import io.zenwave360.jsonrefparser.model.RefParserOptions
import io.zenwave360.jsonrefparser.model.RefSiblingPrecedence
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

class CircularWalkOrderTest {
    private val R = "${'$'}ref"

    @Suppress("UNCHECKED_CAST")
    private fun Any?.m() = this as Map<String, Any?>

    private suspend fun deref(text: String, loaders: List<DocumentLoader>? = null, options: RefParserOptions = RefParserOptions()) =
        RefParser.fromText(text, options = options, loaders = loaders).dereference().getParsedDocument().schema

    private fun node(order: String) = """
        definitions:
          Node:
            type: object
            properties:
              next:
                $R: '#/definitions/Node'
        """.trimIndent().let { defs ->
        val schema = "schema:\n  $R: '#/definitions/Node'"
        if (order == "defs-first") "$defs\n$schema" else "$schema\n$defs"
    }

    private fun hasRef(n: Any?, seen: MutableList<Any> = mutableListOf()): Boolean = when (n) {
        is Map<*, *> -> if (seen.any { it === n }) false else { seen.add(n); n.containsKey("\$ref") || n.values.any { hasRef(it, seen) } }
        is List<*> -> if (seen.any { it === n }) false else { seen.add(n); n.any { hasRef(it, seen) } }
        else -> false
    }

    @Test
    fun selfReferenceAnyWalkOrder() = runTest {
        for (order in listOf("defs-first", "schema-first")) {
            val s = deref(node(order))
            val n = s["definitions"].m()["Node"].m()
            assertSame(n, s["schema"], order)
            assertSame(n, n["properties"].m()["next"], order)
            assertFalse(hasRef(n), order)
        }
    }

    private fun mutual(order: String): String {
        val defs = "definitions:\n  A:\n    properties:\n      b:\n        $R: '#/definitions/B'\n  B:\n    properties:\n      a:\n        $R: '#/definitions/A'"
        val schema = "schema:\n  $R: '#/definitions/A'"
        return if (order == "defs-first") "$defs\n$schema" else "$schema\n$defs"
    }

    @Test
    fun mutualRefsAnyWalkOrder() = runTest {
        for (order in listOf("defs-first", "schema-first")) {
            val s = deref(mutual(order))
            val a = s["definitions"].m()["A"].m()
            val b = s["definitions"].m()["B"].m()
            assertSame(b, a["properties"].m()["b"], order)
            assertSame(a, b["properties"].m()["a"], order)
            assertSame(a, s["schema"], order)
            assertFalse(hasRef(a), order)
        }
    }

    @Test
    fun cyclicRefWithSiblingsMergesCopy() = runTest {
        val text = "definitions:\n  Node:\n    type: object\n    description: remote\n    properties:\n      next:\n        $R: '#/definitions/Node'\n        description: local\n"
        for (p in RefSiblingPrecedence.entries) {
            val s = deref(text, options = RefParserOptions(refSiblingPrecedence = p))
            val n = s["definitions"].m()["Node"].m()
            val next = n["properties"].m()["next"].m()
            assertFalse(next.containsKey("\$ref"))
            assertEquals("object", next["type"])
            assertEquals(if (p == RefSiblingPrecedence.SIBLINGS_WIN) "local" else "remote", next["description"])
        }
    }

    @Test
    fun externalFileCycle() = runTest {
        val ext = object : DocumentLoader {
            override fun canLoad(uri: String) = uri.endsWith("ext.yml")
            override suspend fun load(uri: String) =
                "X:\n  properties:\n    back:\n      $R: 'root.yml#/definitions/Node'\n    self:\n      $R: '#/X'\n"
        }
        val text = "definitions:\n  Node:\n    properties:\n      x:\n        $R: 'ext.yml#/X'\n"
        val s = RefParser.fromText(text, baseUri = "file:///tmp/root.yml", loaders = listOf(ext) + defaultLoaders(emptyList())).dereference().getParsedDocument().schema
        val node = s["definitions"].m()["Node"].m()
        val x = node["properties"].m()["x"].m()
        assertSame(node, x["properties"].m()["back"])
        assertSame(x, x["properties"].m()["self"])
        assertFalse(hasRef(node))
    }
}

class NonMapTargetSiblingsTest {
    @Test
    fun nonMapTargetsIgnoreSiblings() = runTest {
        val text = "definitions:\n  S: hello\n  L: [1, 2]\n  N: 5\none:\n  \$ref: '#/definitions/S'\n  description: x\ntwo:\n  \$ref: '#/definitions/L'\n  title: y\nthree:\n  \$ref: '#/definitions/N'\n  title: y\n"
        for (p in RefSiblingPrecedence.entries) {
            val s = RefParser.fromText(text, options = RefParserOptions(refSiblingPrecedence = p)).dereference().getParsedDocument().schema
            assertEquals("hello", s["one"])
            assertEquals("[1, 2]", s["two"].toString())
            assertEquals("5", s["three"].toString())
        }
    }
}
