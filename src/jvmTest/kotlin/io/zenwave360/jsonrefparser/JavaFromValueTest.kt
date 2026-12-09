package io.zenwave360.jsonrefparser

import kotlin.test.Test
import kotlin.test.assertEquals

class JavaFromValueTest {
    @Test
    fun javaFromValueDereferences() {
        val value = mapOf<String, Any?>("a" to mapOf("t" to 1), "b" to mapOf("\$ref" to "#/a"))
        val doc = JavaRefParser.fromValue(value).dereference().getParsedDocument()
        assertEquals("{t=1}", doc.schema["b"].toString())
        val doc2 = JavaRefParser.fromValue(value, "file:///x/y.yml").dereference().getParsedDocument()
        assertEquals(2, doc2.schema.size)
    }
}
