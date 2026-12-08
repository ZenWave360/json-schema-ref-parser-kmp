package io.zenwave360.jsonrefparser.io

import io.zenwave360.jsonrefparser.model.AuthenticationValue

/**
 * Thrown by the HTTP loaders ([io.zenwave360.jsonrefparser.io.HttpLoader] on JVM, `FetchLoader` on JS)
 * when the server answers with a status >= 400. When a `$ref` fails to load, it is the `cause` of the
 * resulting [io.zenwave360.jsonrefparser.model.MissingRefException].
 *
 * On the JVM a 404 is thrown as `java.io.FileNotFoundException` (backward compatible) whose `cause` is this exception.
 */
class HttpStatusException(
    val status: Int,
    val statusText: String,
    val url: String,
) : RuntimeException("HTTP $status${if (statusText.isEmpty()) "" else " $statusText"} loading: $url")

/**
 * A [DocumentLoader] that sends [AuthenticationValue]s. [io.zenwave360.jsonrefparser.RefParser.withAuthentication]
 * calls [withAuthentication] on every loader implementing this interface, so credentials reach the HTTP loaders.
 */
interface AuthenticatedLoader : DocumentLoader {
    /** A copy of this loader that additionally sends [extra]. */
    fun withAuthentication(extra: List<AuthenticationValue>): DocumentLoader
}
