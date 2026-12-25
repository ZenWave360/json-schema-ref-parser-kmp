package io.zenwave360.jsonrefparser

import io.zenwave360.jsonrefparser.io.DocumentLoader
import io.zenwave360.jsonrefparser.io.defaultLoaders
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MergeAllOfTest {

    @Test
    fun mergeAllOfRemovesAllOfKey() = runTest {
        val text = readTestFile("asyncapi/multiple-allOf.yml")
        val doc = RefParser.fromText(text, testResourceUri("asyncapi/multiple-allOf.yml"))
            .dereference()
            .mergeAllOf()
            .getParsedDocument()

        fun hasAllOf(obj: Any?): Boolean = when (obj) {
            is Map<*, *> -> obj.containsKey("allOf") || obj.values.any { hasAllOf(it) }
            is List<*>   -> obj.any { hasAllOf(it) }
            else         -> false
        }
        assertFalse(hasAllOf(doc.schema), "No allOf keys should remain after mergeAllOf")
    }

    @Test
    fun mergeAllOfMergesPropertiesFromAllEntries() = runTest {
        val text = readTestFile("asyncapi/multiple-allOf.yml")
        val doc = RefParser.fromText(text, testResourceUri("asyncapi/multiple-allOf.yml"))
            .dereference()
            .mergeAllOf()
            .getParsedDocument()

        @Suppress("UNCHECKED_CAST")
        val schemas = (doc.schema["components"] as Map<String, Any?>)["schemas"] as Map<String, Any?>
        val test = schemas["Test"] as Map<*, *>
        val properties = test["properties"] as Map<*, *>

        assertTrue(properties.containsKey("test1a"))
        assertTrue(properties.containsKey("test1b"))
        assertTrue(properties.containsKey("test2a"))
        assertTrue(properties.containsKey("test2b"))
    }

    @Test
    fun mergeAllOfAtRootLevel() = runTest {
        val text = readTestFile("gh-32-mergeAllOf-root.yml")
        val doc = RefParser.fromText(text, testResourceUri("gh-32-mergeAllOf-root.yml"))
            .dereference()
            .mergeAllOf()
            .getParsedDocument()

        assertFalse(doc.schema.containsKey("allOf"), "root allOf should be removed")
        assertTrue(doc.schema.containsKey("properties"), "merged properties should be at root")
    }

    @Test
    fun mergesNestedAllOfFromExternalReferences() = runTest {
        val documents = mapOf(
            "file:///schemas/wrapper.yml" to """
                type: object
                properties:
                  service:
                    description: Service description
                    allOf:
                      - ${'$'}ref: service.yml
            """.trimIndent(),
            "file:///schemas/service.yml" to """
                type: object
                properties:
                  amount:
                    description: Amount description
                    allOf:
                      - ${'$'}ref: number.yml
                  code:
                    allOf:
                      - type: string
            """.trimIndent(),
            "file:///schemas/number.yml" to "type: number\nminimum: 0",
        )
        val loader = object : DocumentLoader {
            override fun canLoad(uri: String) = uri in documents
            override suspend fun load(uri: String) = documents.getValue(uri)
        }
        val yaml = """
            type: object
            properties:
              wrapper:
                description: Wrapper description
                allOf:
                  - ${'$'}ref: wrapper.yml
        """.trimIndent()
        val doc = RefParser.fromText(yaml, "file:///schemas/root.yml", loaders = listOf(loader) + defaultLoaders(emptyList()))
            .dereference().mergeAllOf().getParsedDocument()

        fun property(schema: Map<*, *>, name: String) = (schema["properties"] as Map<*, *>)[name] as Map<*, *>
        val wrapper = property(doc.schema, "wrapper")
        val service = property(wrapper, "service")
        val amount = property(service, "amount")
        val code = property(service, "code")
        assertEquals("object", wrapper["type"])
        assertEquals("object", service["type"])
        assertEquals("number", amount["type"])
        assertEquals("Amount description", amount["description"])
        assertEquals(0L, amount["minimum"])
        assertEquals("string", code["type"])
        assertFalse(wrapper.containsKey("allOf"))
        assertFalse(service.containsKey("allOf"))
        assertFalse(amount.containsKey("allOf"))
        assertFalse(code.containsKey("allOf"))
    }

    @Test
    fun mergeAllOfConcatenatesRequiredArrays() = runTest {
        val yaml = """
            allOf:
              - type: object
                required: [id]
                properties:
                  id: {type: string}
              - type: object
                required: [name]
                properties:
                  name: {type: string}
        """.trimIndent()
        val doc = RefParser.fromText(yaml).dereference().mergeAllOf().getParsedDocument()

        val required = doc.schema["required"] as List<*>
        assertTrue(required.contains("id"))
        assertTrue(required.contains("name"))
    }
}
