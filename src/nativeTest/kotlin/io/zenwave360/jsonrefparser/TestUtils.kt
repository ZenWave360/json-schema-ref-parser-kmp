package io.zenwave360.jsonrefparser

import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString

// Native test binaries run with the project directory as working directory.
private fun resourcePath(path: String): String =
    SystemFileSystem.resolve(Path("src/commonTest/resources/$path")).toString().replace('\\', '/')

actual fun readTestFile(path: String): String =
    SystemFileSystem.source(Path(resourcePath(path))).buffered().use { it.readString() }

actual fun testResourceUri(path: String): String {
    val p = resourcePath(path)
    return if (p.startsWith("/")) "file://$p" else "file:///$p"
}
