package io.zenwave360.jsonrefparser.model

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

/**
 * Resolution options.
 *
 * Value class with data-class semantics (`equals`, `hashCode`, `toString`, `componentN`, `copy`). It is not a
 * `data class` only to keep the 0.9.x constructor and `copy` signatures binary compatible while adding
 * [refSiblingPrecedence].
 */
class RefParserOptions(
    val onCircular: OnCircular = OnCircular.RESOLVE,
    val onMissing: OnMissing = OnMissing.FAIL,
) {
    /** Which value wins when a `$ref` sibling key conflicts with a target key. Default [RefSiblingPrecedence.TARGET_WINS]. */
    var refSiblingPrecedence: RefSiblingPrecedence = RefSiblingPrecedence.TARGET_WINS
        private set

    constructor(
        onCircular: OnCircular = OnCircular.RESOLVE,
        onMissing: OnMissing = OnMissing.FAIL,
        refSiblingPrecedence: RefSiblingPrecedence,
    ) : this(onCircular, onMissing) {
        this.refSiblingPrecedence = refSiblingPrecedence
    }

    operator fun component1(): OnCircular = onCircular

    operator fun component2(): OnMissing = onMissing

    /** Copy keeping [refSiblingPrecedence]. */
    fun copy(onCircular: OnCircular = this.onCircular, onMissing: OnMissing = this.onMissing): RefParserOptions =
        RefParserOptions(onCircular, onMissing, refSiblingPrecedence)

    fun copy(
        onCircular: OnCircular = this.onCircular,
        onMissing: OnMissing = this.onMissing,
        refSiblingPrecedence: RefSiblingPrecedence,
    ): RefParserOptions = RefParserOptions(onCircular, onMissing, refSiblingPrecedence)

    override fun equals(other: Any?): Boolean =
        this === other || (other is RefParserOptions && onCircular == other.onCircular &&
            onMissing == other.onMissing && refSiblingPrecedence == other.refSiblingPrecedence)

    override fun hashCode(): Int = (onCircular.hashCode() * 31 + onMissing.hashCode()) * 31 + refSiblingPrecedence.hashCode()

    override fun toString(): String =
        "RefParserOptions(onCircular=$onCircular, onMissing=$onMissing" +
            (if (refSiblingPrecedence != RefSiblingPrecedence.TARGET_WINS) ", refSiblingPrecedence=$refSiblingPrecedence" else "") + ")"
}

class CircularReferenceException(message: String) : RuntimeException(message)
class MissingRefException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)
