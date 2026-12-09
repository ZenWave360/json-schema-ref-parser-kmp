# json-schema-ref-parser-kmp 0.9.25

- Added `RefParserOptions.refSiblingPrecedence` (`RefSiblingPrecedence`): choose whether `$ref` siblings or the referenced target win when both define a key. The default (`TARGET_WINS`) keeps the previous behaviour; siblings-win matches `@apidevtools/json-schema-ref-parser`.
- Added `RefParser.fromValue(...)` to dereference an already-parsed `Map`/`List` value, and `RefParser.withOptions(...)`.
- Added `RefParserPlatform.workingDirectoryUri()` (JS export `workingDirectoryUri()`) to get the current working directory as a base `file:` URI.
- HTTP: authentication is now propagated to every loader, proxy support was added, and failed requests throw a typed `HttpStatusException` (status, status text, URL).
- JS facade: `dereferenceSchema` and the new `dereferenceSchemaValue` accept an options object (base URI, `mergeAllOf`, `$ref` sibling precedence, authentication, dispatcher).
- Fixed circular `$ref` resolution that depended on the walk order.
- Fixed `$ref` to a non-object target: it now returns the target value and ignores siblings.
- Releases are published to Maven Central and to https://www.zenwave360.io/maven-releases/ from the same build. Maven Central now includes the root module and the `-js` artifact again (Kotlin/JS consumers), with md5 + sha1 checksums only.
