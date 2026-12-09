# json-schema-ref-parser-kmp 0.9.25

Bug fixes and additive features driven by the AsyncAPI tooling port (asyncapi-tools-kmp: parser, Modelina, CLI).

**Compatibility:** source- and binary-compatible with 0.9.24.
- **JVM:** japicmp shows 0 incompatible changes against the 0.9.24 jar.
- **Kotlin/JS:** exported signatures are unchanged, and the `.d.mts` only gains additions.
- **Tests:** the 0.9.24 test suites (JVM 158, JS 122, browser 9, npm 5) pass unmodified.
- **Deprecations:** none.

The legacy JVM API (`$RefParser`, `$RefParserOptions`, `io.zenwave360.jsonrefparser.AuthenticationValue`, `JavaRefParser`, …) is unchanged.

The fixes below are real bugs, but each one can change what an existing client observes. Each section has a "Client impact" note.

## Fixes

### Circular `$ref`s resolved regardless of walk order — `4834c97`
- **Before:** with `OnCircular.RESOLVE`, a map or list was registered as resolved only *after* the resolver descended into it. A cycle reached from a node that was still being resolved was therefore not found, and a raw `{"$ref": "…"}` map was left in the graph. Whether that happened depended on key and walk order: `A → B → A` resolved when entered from `A` but not from `B`.
- **Now:** the node is registered in `resolvedObjects` before descending. Every cycle resolves to the same instance, external-file cycles included.
- **Client impact:** documents that used to come back with leftover `$ref` maps now come back as real cyclic graphs. Code that walks the result must use identity-based visited sets.

### `$ref` to a non-object target — `85a84b3`
- **Before:** a `$ref` with siblings (`{"$ref": "#/defs/name", "description": "…"}`) pointing to a scalar, list or `null` produced a map with only the siblings. The target value was lost.
- **Now:** if the target is not a map, the siblings are ignored and the target value is returned, as `@apidevtools/json-schema-ref-parser` does.
- **Client impact:** callers relying on the siblings-only map now get the target value.

### Maps with a non-string `$ref` key — `c585dae`
- **Before:** any map with a `$ref` key was treated as a reference. When the value was not a string, the resolver left the map in place as a "malformed ref" and did not descend into it. This includes a schema property named `$ref`, e.g. `properties: { $ref: { $ref: "#/definitions/x" } }`. `$ref`s nested inside it stayed unresolved.
- **Now:** only a string `$ref` is a reference, as in `@apidevtools/json-schema-ref-parser`. Other maps are walked like any object.
- **Client impact:** nested `$ref`s under such keys are now resolved.

### Authentication reaches the HTTP loaders — `7622cf5`
- **Before:** `RefParser(…, auth = …)` and `withAuthentication(…)` stored the credentials, but the default HTTP loaders were built without them. No header or query parameter was ever sent for remote `$ref`s.
- **Now:** default loaders are created with the parser's auth (`defaultLoaders(auth)`). `withAuthentication` also propagates to loaders implementing the new `AuthenticatedLoader` interface (`HttpLoader`, `FetchLoader`). URL matching is unchanged.
- **Client impact:** remote requests now carry the configured credentials.

### JS: network failures honor `onMissing` — `878f224`
- **Before:** on Node, a failing `fetch` rejects with a JS `TypeError: fetch failed`, which is not a Kotlin `Exception`. It escaped the resolver's error handling: `OnMissing.SKIP` did not skip, and the whole dereference failed.
- **Now:** `FetchLoader` wraps native rejections in a Kotlin exception. `SKIP` leaves the `$ref` in place; `FAIL` throws `MissingRefException`, as on the JVM.
- **Client impact:** on JS, `SKIP` now skips instead of throwing.

### JS: exporting circular documents — `7dcaae5`
- **Before:** converting a resolved cyclic graph to JS objects recursed without a visited set and overflowed the stack.
- **Now:** conversion is identity-based, and cycles come back as cyclic JS objects.

## Added

### `$ref` sibling precedence option — `097fd71`
`RefParserOptions(refSiblingPrecedence = RefSiblingPrecedence.SIBLINGS_WIN)`, also available in the JS options.

It decides which value wins when a `$ref` sibling and the target define the same key:
- **Default `TARGET_WINS`:** unchanged 0.9.24 behavior.
- **`SIBLINGS_WIN`:** matches `@apidevtools/json-schema-ref-parser`, the OpenAPI 3.1 Reference Object (`summary`/`description` override) and JSON Schema 2019-09+ semantics. AsyncAPI Modelina parity needs it.

### `RefParser.fromValue(…)` and `withOptions(…)` — `e3daf5a`
- **`fromValue`:** dereferences an already-parsed `Map`/`List` without serializing it to text and parsing it again. The input is deep-copied and never mutated.
- **Availability:** also on Java and in JS as `dereferenceSchemaValue(value, baseUri?, mergeAllOf?, options?)`.
- **`withOptions`:** derives a parser with other options.
- **Internal:** `dereference()` now tracks a `parsed` flag instead of checking whether the schema is empty, so an empty document is no longer parsed twice.

### `RefParserPlatform.workingDirectoryUri()` — `e41fa10`
Returns the current working directory as a `file:` base URI on JVM and Node (JS export `workingDirectoryUri()`). Use it to resolve relative `$ref`s against the cwd, as Node tools do.

### HTTP proxy support and typed HTTP errors — `7622cf5`, `42438d0`
- **JVM proxy:** `HttpLoader(auth).withProxy(HttpProxy(host, port, username?, password?, noProxy))`, or `.withProxyFromEnvironment()` to read `HTTPS_PROXY`/`HTTP_PROXY`/`NO_PROXY`. No JVM-wide `ProxySelector` is needed.
- **Node proxy:** `FetchLoader(auth).withDispatcher(dispatcher)` passes an undici `Dispatcher`/`ProxyAgent` to `fetch`.
- **`HttpStatusException(status, statusText, url)`:** a `RuntimeException` for HTTP status ≥ 400. Its message keeps the previous text (`HTTP <status> loading: <url>`). On the JVM a 404 is still a `FileNotFoundException`, now with the `HttpStatusException` as its `cause`.

### JS facade options — `7dcaae5`, `135a291`
`dereferenceSchema`, `dereferenceSchemaText` and `dereferenceSchemaValue` accept a trailing options object:
- `baseUri`
- `mergeAllOf`
- `onCircular`
- `onMissing`
- `refSiblingPrecedence`
- `authentication`
- `dispatcher`

The previous signatures are kept: the options variants are exported under the original names via `@JsName`.

### `SchemaText`: synchronous YAML/JSON parsing — `8c831da`
`SchemaText.parse(text, uri)` and `SchemaText.parseDocument(text, uri)` parse text into plain values without resolving `$ref`s or loading anything:
- values are `LinkedHashMap` with key order preserved, `List`, `String`, `Long`, `Double`, `Boolean` and `null`;
- the functions are synchronous, common to JVM and JS, and `@JvmStatic`;
- `parseDocument` also returns the source locations.

Invalid input throws `SchemaParseException(message, uri, line?, column?)`.

## API compatibility work — `42438d0`, `135a291`
The new options and loaders were added without breaking 0.9.24 binaries:
- `RefParserOptions` keeps its constructors and `copy`.
- `HttpLoader` and `FetchLoader` keep their `(auth)` constructors. Proxy and dispatcher are set with `with…` methods.
- Kotlin/JS signatures are unchanged.

## Build and release
- Releases are published to Maven Central and to https://www.zenwave360.io/maven-releases/ from the same build.
- Maven Central again includes the root module and the `-js` artifact for Kotlin/JS consumers, with md5 + sha1 checksums only.
