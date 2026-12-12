package io.zenwave360.jsonrefparser.io

import kotlinx.io.buffered
import kotlinx.io.files.FileNotFoundException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString

/**
 * Loads schema documents from the local filesystem (Kotlin/Native).
 * Handles `file:` URIs (`file:///C:/x/y.yml`, `file:///x/y.yml`, percent-encoded) and bare paths
 * (POSIX, relative, Windows drive letters with `\` or `/`).
 *
 * A missing file throws [kotlinx.io.files.FileNotFoundException] ("File not found: uri"), the native
 * counterpart of the JVM `java.io.FileNotFoundException`.
 */
class FileLoader : DocumentLoader {

    override fun canLoad(uri: String): Boolean =
        uri.startsWith("file:") || (!uri.contains("://") && !uri.startsWith("classpath:"))

    override suspend fun load(uri: String): String {
        val path = Path(toFilePath(uri))
        if (!SystemFileSystem.exists(path)) throw FileNotFoundException("File not found: $uri")
        return try {
            SystemFileSystem.source(path).buffered().use { it.readString() }
        } catch (e: FileNotFoundException) {
            throw FileNotFoundException("File not found: $uri")
        }
    }

    internal companion object {
        private val driveUri = Regex("""^/[A-Za-z]:([/\\].*)?$""")

        /** The filesystem path denoted by a `file:` URI or a bare path (fragment dropped). */
        fun toFilePath(uri: String): String {
            val noFragment = uri.substringBefore('#')
            if (!noFragment.startsWith("file:")) return noFragment
            var rest = noFragment.removePrefix("file:")
            if (rest.startsWith("//")) {
                // file://host/path or file:///path: drop the (empty or local) authority
                rest = rest.removePrefix("//")
                rest = if (rest.startsWith("/")) rest else "/" + rest.substringAfter('/', "")
            }
            val decoded = percentDecode(rest.substringBefore('?'))
            return if (driveUri.matches(decoded)) decoded.substring(1) else decoded
        }

        fun percentDecode(s: String): String {
            if ('%' !in s) return s
            val out = ArrayList<Byte>()
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '%' && i + 2 < s.length + 0 && s.substring(i + 1, i + 3).all { it in "0123456789abcdefABCDEF" }) {
                    out.add(s.substring(i + 1, i + 3).toInt(16).toByte())
                    i += 3
                } else {
                    out.addAll(c.toString().encodeToByteArray().toList())
                    i++
                }
            }
            return out.toByteArray().decodeToString()
        }
    }
}
