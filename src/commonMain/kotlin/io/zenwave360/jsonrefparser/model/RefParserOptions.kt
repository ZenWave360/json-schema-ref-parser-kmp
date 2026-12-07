package io.zenwave360.jsonrefparser.model

import kotlin.jvm.JvmOverloads

enum class OnCircular {
    /** Replace circular $ref with a reference to the already-resolved object. */
    RESOLVE,
    /** Leave the $ref map node unresolved in place. */
    SKIP,
    /** Throw a CircularReferenceException. */
    FAIL,
}

enum class OnMissing {
    /** Throw a MissingRefException when a $ref target cannot be loaded. */
    FAIL,
    /** Leave the $ref node unresolved and continue. */
    SKIP,
}

enum class RefSiblingPrecedence {
    /** On key conflict between `$ref` siblings and the resolved target, the target wins (default). */
    TARGET_WINS,
    /** On key conflict, the `$ref` siblings win (like @apidevtools/json-schema-ref-parser and OpenAPI 3.1). */
    SIBLINGS_WIN,
}

data class RefParserOptions @JvmOverloads constructor(
    val onCircular: OnCircular = OnCircular.RESOLVE,
    val onMissing: OnMissing = OnMissing.FAIL,
    val refSiblingPrecedence: RefSiblingPrecedence = RefSiblingPrecedence.TARGET_WINS,
)

class CircularReferenceException(message: String) : RuntimeException(message)
class MissingRefException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)
