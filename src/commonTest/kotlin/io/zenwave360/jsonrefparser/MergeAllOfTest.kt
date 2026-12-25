package io.zenwave360.jsonrefparser

import io.zenwave360.jsonrefparser.io.DocumentLoader
import io.zenwave360.jsonrefparser.resolver.mergeAllOf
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

    /** https://github.com/ZenWave360/zenwave-sdk/issues/186 */
    @Test
    fun mergeAllOfMergesAllOfNestedInsideAllOfEntriesAcrossFiles() = runTest {
        val documents = mapOf(
            "file:///schemas/wrapper.yml" to """
                type: object
                properties:
                  service:
                    description: Service description
                    allOf:
                      - ${'$'}ref: ./service.yml
            """.trimIndent(),
            "file:///schemas/service.yml" to """
                type: object
                properties:
                  amount:
                    description: Amount description
                    allOf:
                      - ${'$'}ref: ./types.yml#/Amount
                  rate:
                    description: Rate description
                    allOf:
                      - ${'$'}ref: ./types.yml#/Rate
                  codes:
                    type: array
                    items:
                      allOf:
                        - type: string
            """.trimIndent(),
            "file:///schemas/types.yml" to """
                Amount: {type: number, minimum: 0}
                Rate: {type: object, properties: {value: {type: number}}}
            """.trimIndent(),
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
                  - ${'$'}ref: ./schemas/wrapper.yml
        """.trimIndent()

        val doc = RefParser.fromText(yaml, "file:///root.yml", loaders = listOf(loader))
            .dereference().mergeAllOf().getParsedDocument()

        val service = mapOf(
            "description" to "Service description",
            "type" to "object",
            "properties" to mapOf(
                "amount" to mapOf("description" to "Amount description", "type" to "number", "minimum" to 0L),
                "rate" to mapOf(
                    "description" to "Rate description",
                    "type" to "object",
                    "properties" to mapOf("value" to mapOf("type" to "number")),
                ),
                "codes" to mapOf("type" to "array", "items" to mapOf("type" to "string")),
            ),
        )
        val wrapper = mapOf(
            "description" to "Wrapper description",
            "type" to "object",
            "properties" to mapOf("service" to service),
        )
        assertEquals<Any?>(mapOf("type" to "object", "properties" to mapOf("wrapper" to wrapper)), doc.schema)
    }

    @Test
    fun mergeAllOfVisitsSharedSchemasOnce() {
        val backing = mutableMapOf<String, Any?>("type" to "string")
        var visits = 0
        val shared = object : MutableMap<String, Any?> by backing {
            override val entries: MutableSet<MutableMap.MutableEntry<String, Any?>>
                get() {
                    visits++
                    return backing.entries
                }
        }
        val target = mutableMapOf<String, Any?>(
            "type" to "object",
            "properties" to mutableMapOf("name" to shared),
        )
        val schema = mutableMapOf<String, Any?>(
            "first" to mutableMapOf("allOf" to mutableListOf(target)),
            "second" to mutableMapOf("allOf" to mutableListOf(target)),
        )

        mergeAllOf(schema)

        assertEquals(1, visits, "shared schema should be traversed only once")
        assertEquals("string", shared["type"])
    }

    @Test
    fun mergeAllOfMergesSchemasThatReferenceEachOther() = runTest {
        val yaml = (0..2).joinToString("\n") { i ->
            val properties = (0..2).filter { it != i }.joinToString { "p$it: {allOf: [{${'$'}ref: '#/S$it'}]}" }
            "S$i: {type: object, properties: {$properties}}"
        }

        val schema = RefParser.fromText(yaml).dereference().mergeAllOf().getParsedDocument().schema

        for (i in 0..2) for (j in 0..2) if (i != j) {
            val target = schema.getValue("S$j") as Map<*, *>
            val property = ((schema.getValue("S$i") as Map<*, *>)["properties"] as Map<*, *>)["p$j"] as Map<*, *>
            assertFalse(property.containsKey("allOf"), "S$i.p$j should be merged")
            assertEquals<Any?>("object", property["type"])
            assertEquals<Any?>((target["properties"] as Map<*, *>).keys, (property["properties"] as Map<*, *>).keys)
        }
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
