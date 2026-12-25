package io.zenwave360.jsonrefparser.platform

import kotlin.native.identityHashCode
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

// Kotlin/Native (mingwX64, linuxX64, linuxArm64, macosArm64). Source-built only, never published to Maven Central.
// There is no classpath: `classpath:` refs fail with CapabilityUnavailableException, as on JS.

internal actual fun currentPlatformName(): String = "native"

internal actual fun currentPlatformCapabilities(): Set<String> =
    setOf(RefParserPlatform.FILESYSTEM, RefParserPlatform.HTTP)

internal actual fun currentWorkingDirectoryUri(): String =
    directoryToFileUri(SystemFileSystem.resolve(Path(".")).toString())

internal actual class IdentitySet {
    private val objects = mutableMapOf<Int, MutableList<Any>>()

    @OptIn(kotlin.experimental.ExperimentalNativeApi::class)
    actual fun add(obj: Any): Boolean {
        val sameHash = objects.getOrPut(obj.identityHashCode()) { mutableListOf() }
        if (sameHash.any { it === obj }) return false
        sameHash.add(obj)
        return true
    }
}
