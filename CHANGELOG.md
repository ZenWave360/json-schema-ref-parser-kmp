# Changelog

This project keeps detailed release notes in the [release-notes](release-notes/) folder.

Use this file as an index for finding the changes included in each published version.

## Unreleased

- Added `refSiblingPrecedence` option (`TARGET_WINS` default, `SIBLINGS_WIN` like `@apidevtools/json-schema-ref-parser`) for `$ref` siblings on key conflict.
- Fixed circular `$ref`s left unresolved under `OnCircular.RESOLVE` depending on walk order: targets are registered before descent, so cycles point to the same (eventually complete) instance.

- `$ref` to a non-map target (scalar, list) with siblings now returns the target value; siblings are ignored (as `@apidevtools/json-schema-ref-parser`).

- Added `RefParser.fromValue`, `JavaRefParser.fromValue` and JS `dereferenceSchemaValue` to dereference already-parsed Map/List values (deep-copied, input not mutated) with an optional base URI.

- Added `RefParserPlatform.workingDirectoryUri()` (JS `workingDirectoryUri()`) to default the base URI to the cwd. Default base URI remains `memory://anonymous`.
- Fixed `RefParser.withAuthentication` and constructor `auth` not reaching the HTTP loaders (new `AuthenticatedLoader`; `HttpLoader`/`FetchLoader` implement it).
- Added `HttpLoader` proxy support (`HttpProxy`, explicit or from `HTTP(S)_PROXY`/`NO_PROXY`, with credentials) and `FetchLoader(auth, dispatcher)` for a Node undici dispatcher.
- Added typed `HttpStatusException(status, statusText, url)` for HTTP errors on JVM and JS (JVM 404 stays a `FileNotFoundException` with it as cause).
- JS facade: `options` argument on `dereferenceSchema`/`dereferenceSchemaText`/`dereferenceSchemaValue` exposing `onCircular`, `onMissing`, `refSiblingPrecedence`, `mergeAllOf`, `baseUri`, `auth`, `dispatcher`. Fixed stack overflow when exporting circular documents to JS.

## Releases

- [0.9.24](release-notes/release-notes.v0.9.24.md) - 2026-09-17
- [0.9.23](release-notes/release-notes.v0.9.23.md) - 2026-07-28
- [0.9.22](release-notes/release-notes.v0.9.22.md) - 2026-07-16
- [0.9.21](release-notes/release-notes.v0.9.21.md) - 2026-05-29
