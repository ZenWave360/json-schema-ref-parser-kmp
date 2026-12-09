package io.zenwave360.jsonrefparser

import io.zenwave360.jsonrefparser.io.DocumentLoader
import io.zenwave360.jsonrefparser.model.OnCircular
import io.zenwave360.jsonrefparser.model.RefParserOptions
import io.zenwave360.jsonrefparser.model.RefSiblingPrecedence
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class RefSiblingPrecedenceTest {

    private val doc = """
        definitions:
          A:
            type: string
            description: remote
        schema:
          ${'$'}ref: '#/definitions/A'
          description: local
          title: T
    """.trimIndent()

    private suspend fun schema(
        text: String,
        precedence: RefSiblingPrecedence?,
        loaders: List<DocumentLoader>? = null,
        onCircular: OnCircular = OnCircular.RESOLVE,
    ): Map<String, Any?> {
        val options = RefParserOptions(
            onCircular = onCircular,
            refSiblingPrecedence = precedence ?: RefSiblingPrecedence.TARGET_WINS,
        )
        val parser = if (precedence == null) {
            RefParser.fromText(text, loaders = loaders).withOptions(RefParserOptions(onCircular = onCircular))
        } else {
            RefParser.fromText(text, options = options, loaders = loaders)
        }
        return parser.dereference().getParsedDocument().schema
    }

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.map(key: String) = this[key] as Map<String, Any?>

    @Test
    fun defaultIsTargetWins() = runTest {
        assertEquals(RefSiblingPrecedence.TARGET_WINS, RefParserOptions().refSiblingPrecedence)
        val s = schema(doc, null).map("schema")
        assertEquals("remote", s["description"])
        assertEquals(listOf("description", "title", "type"), s.keys.toList())
    }

    @Test
    fun targetWinsKeepsTargetValueOnConflict() = runTest {
        val s = schema(doc, RefSiblingPrecedence.TARGET_WINS).map("schema")
        assertEquals("remote", s["description"])
        assertEquals("T", s["title"])
        assertEquals("string", s["type"])
    }

    @Test
    fun siblingsWinKeepsSiblingValueAndKeyOrder() = runTest {
        val s = schema(doc, RefSiblingPrecedence.SIBLINGS_WIN).map("schema")
        assertEquals("local", s["description"])
        assertEquals("T", s["title"])
        assertEquals("string", s["type"])
        // siblings first, then target keys not already present (as @apidevtools)
        assertEquals(listOf("description", "title", "type"), s.keys.toList())
    }

    @Test
    fun siblingsWinInNestedRefs() = runTest {
        val text = """
            definitions:
              B:
                type: integer
                description: B-remote
              A:
                description: A-remote
                properties:
                  b:
                    ${'$'}ref: '#/definitions/B'
                    description: b-local
            schema:
              ${'$'}ref: '#/definitions/A'
              description: a-local
        """.trimIndent()
        val s = schema(text, RefSiblingPrecedence.SIBLINGS_WIN).map("schema")
        assertEquals("a-local", s["description"])
        val b = s.map("properties").map("b")
        assertEquals("b-local", b["description"])
        assertEquals("integer", b["type"])
        val t = schema(text, RefSiblingPrecedence.TARGET_WINS).map("schema")
        assertEquals("A-remote", t["description"])
        assertEquals("B-remote", t.map("properties").map("b")["description"])
    }

    @Test
    fun siblingsWinWithCachedTarget() = runTest {
        val text = """
            definitions:
              A:
                type: string
                description: remote
            one:
              ${'$'}ref: '#/definitions/A'
              description: one-local
            two:
              ${'$'}ref: '#/definitions/A'
              description: two-local
        """.trimIndent()
        val s = schema(text, RefSiblingPrecedence.SIBLINGS_WIN)
        assertEquals("one-local", s.map("one")["description"])
        assertEquals("two-local", s.map("two")["description"])
        assertEquals("remote", s.map("definitions").map("A")["description"])
    }

    @Test
    fun siblingsWinWithExternalFileRef() = runTest {
        val external = object : DocumentLoader {
            override fun canLoad(uri: String) = uri.endsWith("ext.yml")
            override suspend fun load(uri: String) = "A:\n  type: string\n  description: remote\n"
        }
        val text = """
            schema:
              ${'$'}ref: 'ext.yml#/A'
              description: local
        """.trimIndent()
        val loaders = listOf(external) + io.zenwave360.jsonrefparser.io.defaultLoaders(emptyList())
        val s = schema(text, RefSiblingPrecedence.SIBLINGS_WIN, loaders).map("schema")
        assertEquals("local", s["description"])
        assertEquals("string", s["type"])
        assertEquals(listOf("description", "type"), s.keys.toList())
        val t = schema(text, RefSiblingPrecedence.TARGET_WINS, loaders).map("schema")
        assertEquals("remote", t["description"])
    }

    @Test
    fun circularRefWithSiblingsHonorsOption() = runTest {
        val text = """
            schema:
              ${'$'}ref: '#/definitions/Node'
            definitions:
              Node:
                type: object
                description: remote
                properties:
                  next:
                    ${'$'}ref: '#/definitions/Node'
                    description: next-local
        """.trimIndent()
        val s = schema(text, RefSiblingPrecedence.SIBLINGS_WIN).map("schema")
        val next = s.map("properties").map("next")
        assertEquals("next-local", next["description"])
        assertEquals("object", next["type"])
        assertEquals(listOf("description", "type", "properties"), next.keys.toList())
        val t = schema(text, RefSiblingPrecedence.TARGET_WINS).map("schema")
        assertEquals("remote", t.map("properties").map("next")["description"])
    }

    @Test
    fun noSiblingsKeepsSameInstance() = runTest {
        val text = """
            definitions:
              A:
                type: string
            one:
              ${'$'}ref: '#/definitions/A'
            two:
              ${'$'}ref: '#/definitions/A'
        """.trimIndent()
        for (p in RefSiblingPrecedence.entries) {
            val s = schema(text, p)
            assertSame(s.map("definitions").map("A"), s.map("one"))
            assertSame(s.map("one"), s.map("two"))
        }
    }
}
