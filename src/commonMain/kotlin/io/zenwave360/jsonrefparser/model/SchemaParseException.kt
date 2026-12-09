package io.zenwave360.jsonrefparser.model

/**
 * Thrown when YAML/JSON text cannot be parsed.
 *
 * @param uri    URI of the document being parsed.
 * @param line   0-based line of the problem (as [SourceLocation.line]), or `null` when unknown.
 * @param column 0-based column of the problem, or `null` when unknown.
 */
class SchemaParseException(
    message: String,
    val uri: String,
    val line: Int? = null,
    val column: Int? = null,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
