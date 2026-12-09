@file:JsExport

package io.zenwave360.jsonrefparser

import io.zenwave360.jsonrefparser.io.FetchLoader
import io.zenwave360.jsonrefparser.model.AuthenticationType
import io.zenwave360.jsonrefparser.model.AuthenticationValue
import io.zenwave360.jsonrefparser.model.OnCircular
import io.zenwave360.jsonrefparser.model.OnMissing
import io.zenwave360.jsonrefparser.model.ParsedDocument
import io.zenwave360.jsonrefparser.model.RefParserOptions
import io.zenwave360.jsonrefparser.model.RefSiblingPrecedence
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

/**
 * Dereference the document at [uri].
 *
 * [options] (all optional): `{ onCircular: "resolve"|"skip"|"fail", onMissing: "fail"|"skip",
 * refSiblingPrecedence: "targetWins"|"siblingsWin", mergeAllOf: boolean, baseUri: string,
 * auth: [{ key, value, type?: "header"|"query", urlPattern?: string, urlPatterns?: string[] }],
 * dispatcher: any }`. `dispatcher` is an undici dispatcher (e.g. `ProxyAgent`) passed to `fetch`.
 */
@OptIn(ExperimentalJsExport::class, DelicateCoroutinesApi::class)
@JsExport
@JsName("dereferenceSchema")
fun dereferenceSchemaWithOptions(uri: String, mergeAllOf: Boolean = false, options: dynamic = null): Promise<Any?> = GlobalScope.promise {
    runPipeline(configure(RefParser(uri), options), mergeAllOf, options)
}

/** 0.9.24 Kotlin signature, kept for Kotlin/JS binary compatibility; exported to JS as [dereferenceSchemaWithOptions]. */
@OptIn(ExperimentalJsExport::class)
@JsExport.Ignore
fun dereferenceSchema(uri: String, mergeAllOf: Boolean = false): Promise<Any?> =
    dereferenceSchemaWithOptions(uri, mergeAllOf, null)

/** 0.9.24 Kotlin signature, kept for Kotlin/JS binary compatibility; exported to JS as [dereferenceSchemaTextWithOptions]. */
@OptIn(ExperimentalJsExport::class)
@JsExport.Ignore
fun dereferenceSchemaText(input: String, baseUri: String = "memory://anonymous", mergeAllOf: Boolean = false): Promise<Any?> =
    dereferenceSchemaTextWithOptions(input, baseUri, mergeAllOf, null)

/** Dereference YAML/JSON [input]. Relative refs resolve against [baseUri]; see [dereferenceSchemaWithOptions] for [options]. */
@OptIn(ExperimentalJsExport::class, DelicateCoroutinesApi::class)
@JsExport
@JsName("dereferenceSchemaText")
fun dereferenceSchemaTextWithOptions(
    input: String,
    baseUri: String = "memory://anonymous",
    mergeAllOf: Boolean = false,
    options: dynamic = null,
): Promise<Any?> = GlobalScope.promise {
    val base = optString(options, "baseUri") ?: baseUri
    runPipeline(configure(RefParser.fromText(input, baseUri = base), options), mergeAllOf, options)
}

/** The cwd as a `file:///.../` URI, usable as `baseUri`. Throws in browsers. */
@OptIn(ExperimentalJsExport::class)
@JsExport
fun workingDirectoryUri(): String = RefParserPlatform.workingDirectoryUri()

/**
 * Dereference an already-parsed plain JS value (object, array, primitives) without serializing it.
 * The input is deep-copied and never mutated. Relative refs resolve against [baseUri]; see
 * [dereferenceSchema] for [options].
 */
@OptIn(ExperimentalJsExport::class, DelicateCoroutinesApi::class)
@JsExport
fun dereferenceSchemaValue(
    value: dynamic,
    baseUri: String = "memory://anonymous",
    mergeAllOf: Boolean = false,
    options: dynamic = null,
): Promise<Any?> = GlobalScope.promise {
    val base = optString(options, "baseUri") ?: baseUri
    runPipeline(configure(RefParser.fromValue(jsToKotlin(value), base), options), mergeAllOf, options)
}

private suspend fun runPipeline(initial: RefParser, mergeAllOf: Boolean, options: dynamic): Any? {
    val parser = initial.dereference()
    val merge = (if (hasOption(options, "mergeAllOf")) options["mergeAllOf"] as Boolean else mergeAllOf)
    if (merge) parser.mergeAllOf()
    return exportParsedDocument(parser.getParsedDocument())
}

private fun hasOption(options: dynamic, name: String): Boolean =
    options != null && options != undefined && options[name] != null && options[name] != undefined

private fun optString(options: dynamic, name: String): String? =
    if (hasOption(options, name)) options[name] as String else null

private fun normalizeEnum(value: String): String = value.filter { it.isLetter() }.lowercase()

private fun configure(parser: RefParser, options: dynamic): RefParser {
    if (options == null || options == undefined) return parser
    val defaults = RefParserOptions()
    val onCircular = optString(options, "onCircular")?.let { v ->
        OnCircular.entries.firstOrNull { normalizeEnum(it.name) == normalizeEnum(v) }
            ?: throw IllegalArgumentException("Invalid onCircular: $v (resolve|skip|fail)")
    } ?: defaults.onCircular
    val onMissing = optString(options, "onMissing")?.let { v ->
        OnMissing.entries.firstOrNull { normalizeEnum(it.name) == normalizeEnum(v) }
            ?: throw IllegalArgumentException("Invalid onMissing: $v (fail|skip)")
    } ?: defaults.onMissing
    val precedence = optString(options, "refSiblingPrecedence")?.let { v ->
        RefSiblingPrecedence.entries.firstOrNull { normalizeEnum(it.name) == normalizeEnum(v) }
            ?: throw IllegalArgumentException("Invalid refSiblingPrecedence: $v (targetWins|siblingsWin)")
    } ?: defaults.refSiblingPrecedence
    var result = parser.withOptions(RefParserOptions(onCircular, onMissing, precedence))

    val authList = mutableListOf<AuthenticationValue>()
    if (hasOption(options, "auth")) {
        val entries = options["auth"]
        val n = entries.length as Int
        for (i in 0 until n) {
            val e = entries[i]
            val patterns: List<String> = when {
                hasOption(e, "urlPatterns") -> (0 until (e.urlPatterns.length as Int)).map { e.urlPatterns[it] as String }
                hasOption(e, "urlPattern") -> listOf(e.urlPattern as String)
                else -> listOf(".*")
            }
            val type = when (optString(e, "type")?.lowercase()) {
                null, "header" -> AuthenticationType.HEADER
                "query" -> AuthenticationType.QUERY
                else -> throw IllegalArgumentException("Invalid auth type: ${e.type} (header|query)")
            }
            authList += AuthenticationValue(e.key as String, e.value as String, type, urlPatterns = patterns)
        }
    }
    if (authList.isNotEmpty()) result = result.withAuthentication(*authList.toTypedArray())
    if (hasOption(options, "dispatcher")) {
        result = result.withDefaultLoaders(FetchLoader(authList).withDispatcher(options["dispatcher"]))
    }
    return result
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

/** Converts to plain JS values; cyclic graphs map to cyclic JS objects (shared instances stay shared). */
private fun convertToPlain(value: Any?, seen: dynamic = js("new Map()")): Any? {
    return when (value) {
        null -> null
        is SourceLocation -> exportSourceLocation(value)
        is Map<*, *> -> {
            if (seen.has(value) as Boolean) return seen.get(value)
            val result = js("{}")
            seen.set(value, result)
            value.forEach { (key, childValue) ->
                result[key.toString()] = convertToPlain(childValue, seen)
            }
            result
        }
        is Collection<*> -> {
            if (seen.has(value) as Boolean) return seen.get(value)
            val result = js("[]")
            seen.set(value, result)
            value.forEach { item ->
                result.push(convertToPlain(item, seen))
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
