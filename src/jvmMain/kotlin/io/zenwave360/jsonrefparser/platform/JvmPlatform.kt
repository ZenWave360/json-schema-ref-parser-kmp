package io.zenwave360.jsonrefparser.platform

internal actual fun currentPlatformName(): String = "jvm"

internal actual fun currentPlatformCapabilities(): Set<String> =
    setOf(RefParserPlatform.FILESYSTEM, RefParserPlatform.CLASSPATH, RefParserPlatform.HTTP)

internal actual fun currentWorkingDirectoryUri(): String = directoryToFileUri(System.getProperty("user.dir"))

internal actual class IdentitySet {
    private val objects = java.util.IdentityHashMap<Any, Boolean>()
    actual fun add(obj: Any): Boolean = objects.put(obj, true) == null
}
