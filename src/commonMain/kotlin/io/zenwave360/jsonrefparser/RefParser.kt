package io.zenwave360.jsonrefparser

import io.zenwave360.jsonrefparser.io.AuthenticatedLoader
import io.zenwave360.jsonrefparser.io.DocumentLoader
import io.zenwave360.jsonrefparser.io.InMemoryLoader
import io.zenwave360.jsonrefparser.io.defaultLoaders
import io.zenwave360.jsonrefparser.model.AuthenticationValue
import io.zenwave360.jsonrefparser.model.OriginalAllOf
import io.zenwave360.jsonrefparser.model.ParsedDocument
import io.zenwave360.jsonrefparser.model.RefParserOptions
import io.zenwave360.jsonrefparser.model.ResolvedRef
import io.zenwave360.jsonrefparser.model.SourceLocation
import io.zenwave360.jsonrefparser.parser.parseText
import io.zenwave360.jsonrefparser.platform.RefParserPlatform
import io.zenwave360.jsonrefparser.resolver.ResolvingContext
import io.zenwave360.jsonrefparser.resolver.mergeAllOf
import io.zenwave360.jsonrefparser.resolver.resolveDocument
import kotlin.jvm.JvmOverloads
import kotlin.jvm.JvmStatic

/**
 * Entry point for parsing, dereferencing, and merging JSON Schema documents.
 *
 * All pipeline steps are `suspend` and can be chained:
 * ```kotlin
 * val doc = RefParser("path/to/schema.yaml")
 *     .parse()
 *     .dereference()
 *     .mergeAllOf()
 *     .getParsedDocument()
 * ```
 *
 * @param uri     URI of the root schema document (file path, file://, http://, classpath:).
 * @param options Behaviour options for circular and missing references.
 * @param auth    HTTP authentication headers to inject for matching URLs.
 * @param loaders Document loader chain.  Defaults to the platform loaders.
 */
class RefParser(
    val uri: String,
    private val options: RefParserOptions = RefParserOptions(),
    private val auth: List<AuthenticationValue> = emptyList(),
    private val loaders: List<DocumentLoader> = defaultLoaders(auth),
) {
    private val normalizedUri: String = normalizeUri(uri)

    // Mutable pipeline state
    private var schema: MutableMap<String, Any?> = linkedMapOf()
    private var locations: MutableMap<String, SourceLocation> = mutableMapOf()
    private var documentLocations: MutableMap<String, MutableMap<String, SourceLocation>> = mutableMapOf()
    private var resolvedRefEntries: List<ResolvedRef> = emptyList()
    private var originalAllOfEntries: MutableList<OriginalAllOf> = mutableListOf()
    private var hasCircularRefs: Boolean = false
    /** The actual parsed root value — may be a List for top-level-array documents (e.g. AVSC). */
    internal var rawRoot: Any? = null
        private set

    /** Already-parsed input supplied through [fromValue]; copied on [parse]. */
    private var initialValue: InitialValue? = null
    private var parsed: Boolean = false

    private class InitialValue(val value: Any?)

    // -----------------------------------------------------------------------
    // Builder-style configuration
    // -----------------------------------------------------------------------

    private fun derive(
        options: RefParserOptions = this.options,
        auth: List<AuthenticationValue> = this.auth,
        loaders: List<DocumentLoader> = this.loaders,
    ): RefParser = RefParser(uri, options, auth, loaders).also { it.initialValue = initialValue }

    fun withOptions(options: RefParserOptions): RefParser = derive(options = options)

    fun withAuthentication(vararg auth: AuthenticationValue): RefParser =
        derive(
            auth = this.auth + auth.toList(),
            loaders = loaders.map { if (it is AuthenticatedLoader) it.withAuthentication(auth.toList()) else it },
        )

    fun withLoaders(vararg loaders: DocumentLoader): RefParser =
        derive(loaders = loaders.toList())

    fun withLoaders(loaders: List<DocumentLoader>): RefParser =
        derive(loaders = loaders)

    fun withDefaultLoaders(vararg loaders: DocumentLoader): RefParser =
        derive(loaders = mergeDefaultLoaders(loaders.toList()))

    fun withDefaultLoaders(loaders: List<DocumentLoader>): RefParser =
        derive(loaders = mergeDefaultLoaders(loaders))

    // -----------------------------------------------------------------------
    // Pipeline steps
    // -----------------------------------------------------------------------

    /**
     * Load and parse the root document.  Must be called before [dereference].
     */
    suspend fun parse(): RefParser {
        initialValue?.let { initial ->
            val root = copyValue(initial.value)
            @Suppress("UNCHECKED_CAST")
            schema = (root as? MutableMap<String, Any?>) ?: linkedMapOf()
            locations = mutableMapOf()
            documentLocations = mutableMapOf(normalizedUri to mutableMapOf())
            rawRoot = root
            parsed = true
            return this
        }
        val loader = loaders.firstOrNull { it.canLoad(normalizedUri) }
            ?: throw RefParserPlatform.unavailableFor(normalizedUri)
                ?: IllegalStateException("No loader available for URI: $normalizedUri")
        val text = loader.load(normalizedUri)
        val raw = parseText(text, normalizedUri)
        schema = raw.map
        locations = raw.locations
        documentLocations = mutableMapOf(raw.uri to raw.locations.toMutableMap())
        rawRoot = raw.root
        parsed = true
        return this
    }

    /**
     * Resolve all `$ref` nodes in the parsed document (including cross-file refs).
     * Calls [parse] implicitly if not already called.
     */
    suspend fun dereference(): RefParser {
        if (!parsed) parse()
        val ctx = ResolvingContext(options, loaders, auth, locations)
        val raw = io.zenwave360.jsonrefparser.parser.RawDocument(normalizedUri, schema, schema, locations)
        schema = resolveDocument(raw, ctx)
        resolvedRefEntries = ctx.resolvedRefEntries
        documentLocations = ctx.documentLocations
        hasCircularRefs = ctx.hasCircular
        return this
    }

    /**
     * Merge every `allOf` array into its parent map.
     * Should be called after [dereference].
     */
    suspend fun mergeAllOf(): RefParser {
        originalAllOfEntries = mutableListOf()
        mergeAllOf(schema, collector = originalAllOfEntries)
        return this
    }

    // -----------------------------------------------------------------------
    // Output
    // -----------------------------------------------------------------------

    fun getParsedDocument(): ParsedDocument = ParsedDocument(
        root = rawRoot ?: schema,
        schema = schema,
        locations = locations,
        documentLocations = documentLocations,
        resolvedRefs = resolvedRefEntries,
        originalAllOfs = originalAllOfEntries,
        hasCircularRefs = hasCircularRefs,
    )

    fun getRoot(): Any? = rawRoot ?: schema

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    companion object {
        /**
         * Build a [RefParser] from an already-loaded text string.
         *
         * Useful in tests and when the caller has already fetched the document.
         * Relative `$ref` values inside the document are resolved against [baseUri].
         *
         * @param text    Raw YAML/JSON text.
         * @param baseUri Base URI for relative-ref resolution. Defaults to `memory://anonymous`.
         */
        fun fromText(
            text: String,
            baseUri: String = "memory://anonymous",
            options: RefParserOptions = RefParserOptions(),
            auth: List<AuthenticationValue> = emptyList(),
            loaders: List<DocumentLoader>? = null,
        ): RefParser {
            val memLoader = InMemoryLoader(baseUri, text)
            val resolvedLoaders = loaders ?: defaultLoaders(auth)
            return RefParser(baseUri, options, auth, listOf(memLoader) + resolvedLoaders)
        }

        /**
         * Build a [RefParser] from an already-parsed value, without serializing it to text.
         *
         * [value] follows the map contract: `Map<String, Any?>`, `List<Any?>` and primitives
         * (String, Number, Boolean, null). Other values are kept as-is. The input is **deep-copied**
         * on [parse]/[dereference] and never mutated; the input must be acyclic. The result has no
         * source locations. Relative `$ref` values are resolved against [baseUri].
         *
         * @param baseUri Base URI for relative-ref resolution. Defaults to `memory://anonymous`.
         */
        @JvmStatic
        @JvmOverloads
        fun fromValue(
            value: Any?,
            baseUri: String = "memory://anonymous",
            options: RefParserOptions = RefParserOptions(),
            auth: List<AuthenticationValue> = emptyList(),
            loaders: List<DocumentLoader>? = null,
        ): RefParser {
            val resolvedLoaders = loaders ?: defaultLoaders(auth)
            return RefParser(baseUri, options, auth, resolvedLoaders).also { it.initialValue = InitialValue(value) }
        }

        /** Deep copy of a map-contract value into mutable maps and lists. */
        @Suppress("UNCHECKED_CAST")
        internal fun copyValue(value: Any?): Any? = when (value) {
            is Map<*, *> -> {
                val copy = linkedMapOf<String, Any?>()
                for ((k, v) in value) copy[k.toString()] = copyValue(v)
                copy
            }
            is Collection<*> -> value.mapTo(mutableListOf<Any?>()) { copyValue(it) }
            else -> value
        }

        /**
         * Normalise the user-supplied URI string:
         * - Bare filesystem path (no scheme) → `file:///...`
         * - Windows drive letter (e.g. `C:\...`) → `file:///C:/...`
         * - `classpath:` without leading `/` → `classpath:/...`
         */
        fun normalizeUri(rawUri: String): String {
            if (rawUri.startsWith("classpath:") && !rawUri.startsWith("classpath:/")) {
                return "classpath:/" + rawUri.removePrefix("classpath:")
            }
            val colonIdx = rawUri.indexOf(':')
            if (colonIdx < 0) {
                // No scheme – treat as filesystem path
                val normalized = rawUri.replace('\\', '/')
                return if (normalized.startsWith("/")) "file://$normalized"
                else "file:///$normalized"
            }
            if (colonIdx == 1) {
                // Windows drive letter like C:\path\to\file.yaml
                val normalized = rawUri.replace('\\', '/')
                return "file:///$normalized"
            }
            return rawUri
        }
    }

    private fun mergeDefaultLoaders(replacements: List<DocumentLoader>): List<DocumentLoader> {
        val seed = mutableListOf<DocumentLoader>()
        val currentRootLoader = loaders.firstOrNull()
        if (currentRootLoader is InMemoryLoader) {
            seed += currentRootLoader
        }
        seed += defaultLoaders(auth)

        replacements.forEach { replacement ->
            val index = seed.indexOfFirst { it::class == replacement::class }
            if (index >= 0) {
                seed[index] = replacement
            } else {
                seed += replacement
            }
        }
        return seed
    }
}
