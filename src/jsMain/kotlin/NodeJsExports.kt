@file:JsExport

package io.zenwave360.jsonrefparser

import io.zenwave360.jsonrefparser.model.ParsedDocument
import io.zenwave360.jsonrefparser.model.ResolvedRef
import io.zenwave360.jsonrefparser.model.SourceLocation
import io.zenwave360.jsonrefparser.parser.parseText
import io.zenwave360.jsonrefparser.platform.RefParserPlatform
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.promise
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.js.Promise

@OptIn(ExperimentalJsExport::class)
@JsExport
fun parseSchemaText(input: String, baseUri: String = "memory://anonymous"): Any? {
    val normalizedBaseUri = RefParser.normalizeUri(baseUri)
    val raw = parseText(input, normalizedBaseUri)
    return exportParsedDocument(
        ParsedDocument(
            root = raw.root,
            schema = raw.map,
            locations = raw.locations,
            documentLocations = mapOf(raw.uri to raw.locations),
        ),
    )
}

/**
 * Reports the platform this library is running on and the capabilities available there,
 * as `{ name: "node" | "browser", capabilities: string[] }`. Never throws.
 */
@OptIn(ExperimentalJsExport::class)
@JsExport
fun refParserPlatform(): Any? {
    val result = js("{}")
    result.name = RefParserPlatform.name
    val capabilities = js("[]")
    RefParserPlatform.capabilities().forEach { capabilities.push(it) }
    result.capabilities = capabilities
    return result
}

/** The cwd as a `file:///.../` URI, usable as `baseUri`. Throws in browsers. */
@OptIn(ExperimentalJsExport::class)
@JsExport
fun workingDirectoryUri(): String = RefParserPlatform.workingDirectoryUri()

@OptIn(ExperimentalJsExport::class, DelicateCoroutinesApi::class)
@JsExport
fun dereferenceSchema(uri: String, mergeAllOf: Boolean = false): Promise<Any?> = GlobalScope.promise {
    val parser = RefParser(uri).dereference()
    if (mergeAllOf) {
        parser.mergeAllOf()
    }
    exportParsedDocument(parser.getParsedDocument())
}

@OptIn(ExperimentalJsExport::class, DelicateCoroutinesApi::class)
@JsExport
fun dereferenceSchemaText(
    input: String,
    baseUri: String = "memory://anonymous",
    mergeAllOf: Boolean = false,
): Promise<Any?> = GlobalScope.promise {
    val parser = RefParser.fromText(input, baseUri = baseUri).dereference()
    if (mergeAllOf) {
        parser.mergeAllOf()
    }
    exportParsedDocument(parser.getParsedDocument())
}

/**
 * Dereference an already-parsed plain JS value (object, array, primitives) without serializing it.
 * The input is deep-copied and never mutated. Relative refs resolve against [baseUri].
 */
@OptIn(ExperimentalJsExport::class, DelicateCoroutinesApi::class)
@JsExport
fun dereferenceSchemaValue(
    value: dynamic,
    baseUri: String = "memory://anonymous",
    mergeAllOf: Boolean = false,
): Promise<Any?> = GlobalScope.promise {
    val parser = RefParser.fromValue(jsToKotlin(value), baseUri).dereference()
    if (mergeAllOf) {
        parser.mergeAllOf()
    }
    exportParsedDocument(parser.getParsedDocument())
}

private fun jsToKotlin(value: dynamic): Any? {
    if (value == null || value == undefined) return null
    return when (jsTypeOf(value)) {
        "string", "number", "boolean" -> value
        "object" -> if (js("Array.isArray(value)") as Boolean) {
            val list = mutableListOf<Any?>()
            val n = value.length as Int
            for (i in 0 until n) list.add(jsToKotlin(value[i]))
            list
        } else {
            val map = linkedMapOf<String, Any?>()
            val keys = js("Object.keys(value)").unsafeCast<Array<String>>()
            for (k in keys) map[k] = jsToKotlin(value[k])
            map
        }
        else -> null
    }
}

private fun exportParsedDocument(document: ParsedDocument): Any? {
    val result = js("{}")
    result.root = convertToPlain(document.root)
    result.schema = convertToPlain(document.schema)
    result.locations = convertToPlain(document.locations)
    result.documentLocations = convertToPlain(document.documentLocations)
    result.resolvedRefs = exportResolvedRefs(document.resolvedRefs)
    result.hasCircularRefs = document.hasCircularRefs
    return result
}

private fun exportResolvedRefs(resolvedRefs: List<ResolvedRef>): Any? {
    val result = js("[]")
    resolvedRefs.forEach { ref ->
        val item = js("{}")
        item.refString = ref.refString
        item.targetUri = ref.targetUri
        result.push(item)
    }
    return result
}

private fun convertToPlain(value: Any?): Any? {
    return when (value) {
        null -> null
        is SourceLocation -> exportSourceLocation(value)
        is Map<*, *> -> {
            val result = js("{}")
            value.forEach { (key, childValue) ->
                result[key.toString()] = convertToPlain(childValue)
            }
            result
        }
        is Collection<*> -> {
            val result = js("[]")
            value.forEach { item ->
                result.push(convertToPlain(item))
            }
            result
        }
        else -> value
    }
}

private fun exportSourceLocation(location: SourceLocation): Any? {
    val result = js("{}")
    result.file = location.file
    result.line = location.line
    result.column = location.column
    result.endLine = location.endLine
    result.endColumn = location.endColumn
    return result
}
