package io.zenwave360.jsonrefparser

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class NonStringRefKeyTest {

    @Test
    fun propertyNamedRefIsDescended() = runTest {
        val value: MutableMap<String, Any?> = linkedMapOf(
            "definitions" to linkedMapOf<String, Any?>("reference" to linkedMapOf<String, Any?>("type" to "string")),
            "properties" to linkedMapOf<String, Any?>(
                "\$ref" to linkedMapOf<String, Any?>("\$ref" to "#/definitions/reference"),
            ),
        )
        val doc = RefParser.fromValue(value).dereference().getParsedDocument()
        @Suppress("UNCHECKED_CAST")
        val properties = doc.schema["properties"] as Map<String, Any?>
        assertEquals(mapOf("type" to "string"), properties["\$ref"])
    }

    @Test
    fun nonStringRefWithNestedRefsIsDescended() = runTest {
        val value: MutableMap<String, Any?> = linkedMapOf(
            "defs" to linkedMapOf<String, Any?>("a" to 1L),
            "node" to linkedMapOf<String, Any?>(
                "\$ref" to 42L,
                "child" to linkedMapOf<String, Any?>("\$ref" to "#/defs/a"),
            ),
        )
        val doc = RefParser.fromValue(value).dereference().getParsedDocument()
        @Suppress("UNCHECKED_CAST")
        val node = doc.schema["node"] as Map<String, Any?>
        assertEquals(42L, node["\$ref"])
        assertEquals(1L, node["child"])
    }
}
