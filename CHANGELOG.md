# Changelog

This project keeps detailed release notes in the [release-notes](release-notes/) folder.

Use this file as an index for finding the changes included in each published version.

## Unreleased

No breaking changes: the 0.9.24 public API (JVM binary API, Kotlin/JS API and the npm facade) is kept; everything below is a fix or an addition.

### Fixes

- Circular `$ref`s were left unresolved (as `{"$ref": ...}` maps) under `OnCircular.RESOLVE` depending on walk order. Targets are now registered before descent, so cycles point to the same (eventually complete) instance. Note: documents that were left with such leftover `$ref` maps now come back as cyclic object graphs; code that walks them must handle cycles (`ParsedDocument.hasCircularRefs`).
- A `$ref` to a non-map target (string, number, list, null) with sibling keys returned a map of the siblings only and lost the target value. It now returns the target value and ignores the siblings (as `@apidevtools/json-schema-ref-parser`).
- `RefParser.withAuthentication(...)` and the constructor `auth` did not reach the default HTTP loaders, so no credentials were sent. They now do (new `AuthenticatedLoader`, implemented by `HttpLoader`/`FetchLoader`); this also covers `JavaRefParser` and `$RefParser.withAuthentication`.
- JS: a network failure in `FetchLoader` (e.g. `TypeError: fetch failed`) escaped `onMissing`: `OnMissing.SKIP` did not skip and `FAIL` did not throw `MissingRefException`. Fixed, as on the JVM.
- JS facade: exporting a circular document overflowed the stack. Circular documents are now returned as cyclic JS objects (shared instances), as `@apidevtools/json-schema-ref-parser` does.

### Added

- `RefParserOptions.refSiblingPrecedence` (`RefSiblingPrecedence.TARGET_WINS` default, unchanged behavior; `SIBLINGS_WIN` opt-in, like `@apidevtools/json-schema-ref-parser` and OpenAPI 3.1). Also `$RefParserOptions.withRefSiblingPrecedence` and JS `options.refSiblingPrecedence` (`"targetWins"`/`"siblingsWin"`).
- `RefParser.fromValue`, `JavaRefParser.fromValue` and JS `dereferenceSchemaValue` to dereference already-parsed Map/List values (deep-copied, input not mutated) with an optional base URI.
- `SchemaText.parse(text, uri?)` / `SchemaText.parseDocument(text, uri?)`: public synchronous YAML/JSON parsing into the map contract (key order preserved, no `$ref` resolution), `@JvmStatic`; invalid text throws the new `SchemaParseException(message, uri, line, column)` (0-based position). `RefParser` error types are unchanged.
- `RefParserPlatform.workingDirectoryUri()` (JS `workingDirectoryUri()`) to use the cwd as base URI. Default base URI remains `memory://anonymous`.
- `HttpStatusException(status, statusText, url)` for HTTP status >= 400 on JVM and JS. It extends `RuntimeException` with the same message as before (`HTTP <status> loading: <url>`); on the JVM a 404 is still a `java.io.FileNotFoundException`, now with the `HttpStatusException` as `cause`.
- JVM `HttpLoader.withProxy(HttpProxy)` / `withProxyFromEnvironment()` (`HttpProxy`: explicit or from `HTTP(S)_PROXY`/`ALL_PROXY`/`NO_PROXY`, with credentials); JS `FetchLoader.withDispatcher(dispatcher)` for an undici dispatcher (e.g. `ProxyAgent`).
- JS facade: optional trailing `options` argument on `dereferenceSchema`/`dereferenceSchemaText`/`dereferenceSchemaValue`: `onCircular`, `onMissing`, `refSiblingPrecedence`, `mergeAllOf`, `baseUri`, `auth`, `dispatcher`. Positional arguments are unchanged. From Kotlin/JS the options variants are `dereferenceSchemaWithOptions`/`dereferenceSchemaTextWithOptions` (exported to JS under the original names), so the 0.9.24 Kotlin signatures stay binary compatible.

### Deprecations

- None. The `$RefParser`/`$Refs` compatibility API is kept as is (not deprecated, so builds with warnings-as-errors keep compiling).

## Releases

- [0.9.26](release-notes/release-notes.v0.9.26.md) - 2026-12-25

- [0.9.25](release-notes/release-notes.v0.9.25.md) - 2026-12-09
- [0.9.24](release-notes/release-notes.v0.9.24.md) - 2026-09-17
- [0.9.23](release-notes/release-notes.v0.9.23.md) - 2026-07-28
- [0.9.22](release-notes/release-notes.v0.9.22.md) - 2026-07-16
- [0.9.21](release-notes/release-notes.v0.9.21.md) - 2026-05-29
