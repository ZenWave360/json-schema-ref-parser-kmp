package io.zenwave360.jsonrefparser

import io.zenwave360.jsonrefparser.model.ParsedDocument
import io.zenwave360.jsonrefparser.model.SchemaParseException
import io.zenwave360.jsonrefparser.parser.RawDocument
import io.zenwave360.jsonrefparser.parser.parseText
import it.krzeminski.snakeyaml.engine.kmp.exceptions.MarkedYamlEngineException
import it.krzeminski.snakeyaml.engine.kmp.exceptions.YamlEngineException
import kotlin.jvm.JvmOverloads
import kotlin.jvm.JvmStatic

/**
 * Synchronous YAML/JSON parsing into the map contract: `Map<String, Any?>` (key order preserved),
 * `List<Any?>`, String, Long, Double, Boolean and null. No `$ref` is resolved and nothing is loaded.
 * Same result on every platform. Empty text parses to an empty map.
 */
object SchemaText {
    private const val DEFAULT_URI = "memory://anonymous"

    /**
     * Parse [text] and return its root value (a map, a list or a scalar).
     * [uri] only labels the document in errors. Throws [SchemaParseException] on invalid text.
     */
    @JvmStatic
    @JvmOverloads
    fun parse(text: String, uri: String = DEFAULT_URI): Any? = parseRaw(text, uri).root

    /**
     * Parse [text] into a [ParsedDocument] with source [ParsedDocument.locations] for every node, labelled with [uri].
     * Throws [SchemaParseException] on invalid text.
     */
    @JvmStatic
    @JvmOverloads
    fun parseDocument(text: String, uri: String = DEFAULT_URI): ParsedDocument {
        val raw = parseRaw(text, uri)
        return ParsedDocument(
            root = raw.root,
            schema = raw.map,
            locations = raw.locations,
            documentLocations = mapOf(raw.uri to raw.locations),
        )
    }

    private fun parseRaw(text: String, uri: String): RawDocument {
        val fileUri = RefParser.normalizeUri(uri)
        return try {
            parseText(text, fileUri)
        } catch (e: MarkedYamlEngineException) {
            val mark = e.problemMark ?: e.contextMark
            throw SchemaParseException("Cannot parse $fileUri: ${e.message}", fileUri, mark?.line, mark?.column, e)
        } catch (e: YamlEngineException) {
            throw SchemaParseException("Cannot parse $fileUri: ${e.message}", fileUri, cause = e)
        }
    }
}
