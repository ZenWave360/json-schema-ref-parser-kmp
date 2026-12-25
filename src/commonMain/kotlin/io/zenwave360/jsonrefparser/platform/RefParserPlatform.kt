package io.zenwave360.jsonrefparser.platform

/**
 * Thrown when a caller reaches a capability that the current platform cannot provide
 * (for example reading the local filesystem from a browser or a Web Worker).
 *
 * It reports an absent platform facility, not a defect: use [RefParserPlatform.isAvailable]
 * to find out beforehand.
 *
 * [capability] is always one of this library's own ids, declared on [RefParserPlatform]. A library
 * built on top of this one declares its own capability ids and its own exception type for them,
 * so that its failures stay legible without reference to a `$ref` parser.
 *
 * @param capability the capability id, e.g. [RefParserPlatform.FILESYSTEM]
 * @param platform   the platform name, `"jvm"`, `"node"` or `"browser"`
 */
class CapabilityUnavailableException(
    val capability: String,
    val platform: String,
    message: String = "Capability '$capability' is not available on $platform",
) : UnsupportedOperationException(message)

/**
 * Side-effect-free query of what this library can do on the platform it is running on.
 * Asking never throws and never loads a platform module.
 *
 * - JVM: `{FILESYSTEM, CLASSPATH, HTTP}`
 * - JS on Node.js: `{FILESYSTEM, HTTP}`
 * - JS in a browser or Web Worker: `{HTTP}` (when a global `fetch` exists)
 */
object RefParserPlatform {
    const val FILESYSTEM = "jsonrefparser.filesystem"
    const val CLASSPATH = "jsonrefparser.classpath"
    const val HTTP = "jsonrefparser.http"

    /** `"jvm"`, `"node"` or `"browser"`; computed when read. */
    val name: String
        get() = currentPlatformName()

    fun capabilities(): Set<String> = currentPlatformCapabilities()

    /**
     * The current working directory (JVM `user.dir`, Node `process.cwd()`) as a `file:///.../` URI
     * with a trailing slash, for use as a `baseUri` so relative `$ref`s resolve against the cwd,
     * as @apidevtools/json-schema-ref-parser does. Throws [CapabilityUnavailableException]
     * where there is no filesystem (browsers). The default base URI stays `memory://anonymous`.
     */
    fun workingDirectoryUri(): String = currentWorkingDirectoryUri()

    /** `false` for unknown capability ids. */
    fun isAvailable(capability: String): Boolean = capability in capabilities()

    /** The capability a normalized [uri] needs, or `null` when it needs no platform facility. */
    internal fun capabilityFor(uri: String): String? = when {
        uri.startsWith("classpath:") -> CLASSPATH
        uri.startsWith("file:") -> FILESYSTEM
        uri.startsWith("http://") || uri.startsWith("https://") -> HTTP
        !uri.contains("://") -> FILESYSTEM
        else -> null
    }

    /** An exception to throw when [uri] needs a capability this platform lacks, otherwise `null`. */
    internal fun unavailableFor(uri: String): CapabilityUnavailableException? {
        val capability = capabilityFor(uri) ?: return null
        return if (isAvailable(capability)) null else CapabilityUnavailableException(capability, name)
    }
}

internal expect fun currentPlatformName(): String

internal expect fun currentPlatformCapabilities(): Set<String>

internal expect fun currentWorkingDirectoryUri(): String

internal fun directoryToFileUri(path: String): String {
    val p = path.replace("\\", "/").trimEnd('/')
    return "file://" + (if (p.startsWith("/")) p else "/$p") + "/"
}

/** A set of objects compared by identity (`===`), with constant-time [add]. */
internal expect class IdentitySet() {
    /** `false` when [obj] was already in the set. */
    fun add(obj: Any): Boolean
}
