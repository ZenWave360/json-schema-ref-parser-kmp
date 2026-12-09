JSON Schema $Ref Parser for JVM and Node.js
===========================================

[![Maven Central](https://img.shields.io/maven-central/v/io.zenwave360.jsonrefparser/json-schema-ref-parser-kmp.svg?label=Maven%20Central&logo=apachemaven)](https://search.maven.org/artifact/io.zenwave360.jsonrefparser/json-schema-ref-parser-kmp)
[![build](https://github.com/ZenWave360/json-schema-ref-parser-kmp/actions/workflows/main.yml/badge.svg?branch=main)](https://github.com/ZenWave360/json-schema-ref-parser-kmp/actions/workflows/main.yml)
[![line coverage](https://raw.githubusercontent.com/ZenWave360/json-schema-ref-parser-kmp/badges/coverage.svg)](https://github.com/ZenWave360/json-schema-ref-parser-kmp/actions/workflows/main.yml)
[![branch coverage](https://raw.githubusercontent.com/ZenWave360/json-schema-ref-parser-kmp/badges/branches.svg)](https://github.com/ZenWave360/json-schema-ref-parser-kmp/actions/workflows/main.yml)
[![License](https://img.shields.io/badge/license-MIT-green.svg)](https://github.com/ZenWave360/json-schema-ref-parser-kmp/blob/main/LICENSE)

Parse, resolve, and dereference JSON Schema `$ref` pointers on the JVM and Node.js.

This library is the Kotlin Multiplatform evolution of [json-schema-ref-parser-jvm](https://github.com/ZenWave360/json-schema-ref-parser-jvm). It provides:

- `RefParser` as the primary API for Kotlin and Node.js integrations
- `JavaRefParser` as the blocking JVM facade for Java and Kotlin/JVM callers
- a JVM compatibility layer for existing `$RefParser` and `$Refs` users
- JS exports for Node.js runtimes

## Project Status

This is the library to choose for new JVM and Node.js integrations.

- New users should start with `json-schema-ref-parser-kmp`.
- Existing `json-schema-ref-parser-jvm` users can migrate incrementally using the JVM compatibility layer.
- The `$RefParser` API remains available on the JVM for compatibility, but it is not the primary API going forward.

Current status:

- The Kotlin Multiplatform core is working and is intended to match the JVM implementation behavior.
- The main API has been reshaped around `RefParser`.
- Circular reference handling has been reworked in the new implementation and still benefits from broader real-world validation.

## The Problem

If you work with JSON Schema, OpenAPI, or AsyncAPI specifications, you know the pain: schemas spread across multiple files, `$ref` pointers everywhere, and yet another ad hoc parser seems inevitable.

This library handles all of that for you. It is a full [JSON Reference](https://tools.ietf.org/html/draft-pbryan-zyp-json-ref-03) and [JSON Pointer](https://tools.ietf.org/html/rfc6901) implementation that crawls even complex schemas and returns a simple object tree with source locations and resolved ref tracking.

## Features

- Parses JSON, YAML, and Avro schemas, or any mix of them
- Dereferences `$ref` pointers into a plain object tree
- Cross-file references: local files, remote URLs, and classpath resources on the JVM
- Object identity: two `$ref` pointers to the same target resolve to the same object instance
- Source locations for every parsed node
- Original ref tracking for resolved objects
- Merges `allOf` arrays into a single object
- Non-mutating, graph-safe JSON Merge Patch utility that powers trait composition in [asyncapi-parser-kmp](https://github.com/ZenWave360/asyncapi-parser-kmp)
- Authentication headers and query parameters for remote loading
- Circular reference detection with resolve, skip, and fail modes
- Missing reference handling with skip and fail modes
- JVM and Node.js support through Kotlin Multiplatform
- JVM compatibility layer for existing `json-schema-ref-parser-jvm` users

## Quick Start

### Kotlin with `RefParser`

```kotlin
val doc = RefParser("path/to/openapi.yml")
    .dereference()
    .mergeAllOf()
    .getParsedDocument()

val schema: Map<String, Any?> = doc.schema
```

### Java with `JavaRefParser`

For blocking callers on the JVM, use the `JavaRefParser` facade built on top of `RefParser`.

```java
import io.zenwave360.jsonrefparser.JavaRefParser;
import io.zenwave360.jsonrefparser.model.ParsedDocument;
import java.io.File;
import java.util.Map;

File file = new File("src/main/resources/openapi.yml");

ParsedDocument doc = JavaRefParser.from(file)
        .dereference()
        .mergeAllOf()
        .getParsedDocument();

Map<String, Object> schema = (Map<String, Object>) doc.getSchema();
```

### Node.js

```js
import { dereferenceSchema } from "@zenwave360/json-schema-ref-parser-kmp";

const doc = await dereferenceSchema("file:///workspace/openapi.yml", true);
console.log(doc.schema);
```

## Installation

### Java and Kotlin on the JVM

Gradle:

```kotlin
dependencies {
    implementation("io.zenwave360.jsonrefparser:json-schema-ref-parser-kmp-jvm:<version>")
}
```

Maven:

```xml
<dependency>
  <groupId>io.zenwave360.jsonrefparser</groupId>
  <artifactId>json-schema-ref-parser-kmp-jvm</artifactId>
  <version>${json-schema-ref-parser-kmp-jvm.version}</version>
</dependency>
```

### Kotlin Multiplatform

```kotlin
dependencies {
    implementation("io.zenwave360.jsonrefparser:json-schema-ref-parser-kmp:<version>")
}
```

### Node.js

The Node.js API is available from the JS target exports:

- `parseSchemaText(input, baseUri?)`
- `dereferenceSchema(uri, mergeAllOf?, options?)`
- `dereferenceSchemaText(input, baseUri?, mergeAllOf?, options?)`
- `dereferenceSchemaValue(value, baseUri?, mergeAllOf?, options?)` - plain JS object/array in, no text serialization
- `workingDirectoryUri()` - cwd as `file:///.../` for use as `baseUri`

`options` (all optional; typed `any` in the generated `.d.ts`):

```js
{
  onCircular: "resolve" | "skip" | "fail",          // default "resolve"
  onMissing: "fail" | "skip",                       // default "fail"
  refSiblingPrecedence: "targetWins" | "siblingsWin", // default "targetWins"
  mergeAllOf: boolean,                              // overrides the positional flag
  baseUri: string,                                  // overrides the positional baseUri
  auth: [{ key, value, type: "header" | "query", urlPattern: "regex", urlPatterns: ["regex"] }],
  dispatcher: any,                                  // undici dispatcher (e.g. ProxyAgent) for http(s) loads, Node only
}
```

Invalid enum values reject the promise. Circular documents are returned as cyclic JS objects (shared instances), as `@apidevtools/json-schema-ref-parser` does.

The npm package name is `@zenwave360/json-schema-ref-parser-kmp`. npm publishing is not enabled yet, so this repository currently publishes Maven Central artifacts only.

## Usage

### `RefParser` Primary API

`RefParser` is the main suspend-first API for Kotlin and Node.js integrations. Blocking callers on the JVM should use `JavaRefParser`.

### Dereference

Resolves all `$ref` pointers and replaces them inline, including references to external files and remote URLs.

```kotlin
val doc = RefParser("path/to/schema.yml")
    .dereference()
    .getParsedDocument()
```

### Dereference an already-parsed value

`RefParser.fromValue(value, baseUri)` (Java: `JavaRefParser.fromValue(value[, baseUri])`; JS: `dereferenceSchemaValue`) dereferences a parsed `Map<String, Any?>` / `List<Any?>` / primitives without serializing to text. The input is **deep-copied** and never mutated (it must be acyclic). Results have no source locations. Relative `$ref`s resolve against `baseUri` (default `memory://anonymous`).

```kotlin
val doc = RefParser.fromValue(mapOf("a" to mapOf("type" to "string"), "b" to mapOf("\$ref" to "#/a")))
    .dereference()
    .getParsedDocument()
```

### Base URI and the working directory

When no base URI is given, `fromText`/`fromValue` use `memory://anonymous`, so relative `$ref`s do not resolve to the filesystem. To resolve them against the current working directory (as `@apidevtools/json-schema-ref-parser` does), pass `RefParserPlatform.workingDirectoryUri()` (JVM `user.dir`, Node `process.cwd()`, always `file:///.../` with trailing slash; throws `CapabilityUnavailableException` in browsers). JS: `workingDirectoryUri()`. The default stays `memory://anonymous`: changing it would silently make existing in-memory documents hit the filesystem.

```kotlin
RefParser.fromText(yaml, baseUri = RefParserPlatform.workingDirectoryUri())
```

### Merge `allOf`

After dereferencing, merges every `allOf` array into its parent object, combining fields such as `properties` and `required`.

```kotlin
val doc = RefParser("path/to/schema.yml")
    .dereference()
    .mergeAllOf()
    .getParsedDocument()
```

### Circular references

By default, circular references are resolved by preserving object identity. You can also skip them or fail fast.

```kotlin
val doc = RefParser(
    uri = "path/to/schema.yml",
    options = RefParserOptions(onCircular = OnCircular.SKIP),
).dereference().getParsedDocument()

println(doc.hasCircularRefs) // true
```

### `$ref` sibling precedence

When a `$ref` has sibling keys (e.g. `description` next to `$ref`), the merged node always lists siblings first, then the target keys not already present. On a key conflict, `refSiblingPrecedence` decides the value:

| Value | Behavior |
| --- | --- |
| `RefSiblingPrecedence.TARGET_WINS` (default) | the resolved target's value wins |
| `RefSiblingPrecedence.SIBLINGS_WIN` | the sibling's value wins, as in `@apidevtools/json-schema-ref-parser` and OpenAPI 3.1 |

```kotlin
val doc = RefParser(
    uri = "path/to/schema.yml",
    options = RefParserOptions(refSiblingPrecedence = RefSiblingPrecedence.SIBLINGS_WIN),
).dereference().getParsedDocument()
```

Java: `new RefParserOptions(OnCircular.RESOLVE, OnMissing.FAIL, RefSiblingPrecedence.SIBLINGS_WIN)`, or `new $RefParserOptions().withRefSiblingPrecedence(SIBLINGS_WIN)` in the `$Ref` compatibility API. Nodes without siblings are still the same instance as the target. If the target is not a map (string, number, list, null), siblings are ignored and the target value is returned, as in `@apidevtools/json-schema-ref-parser`. For cyclic refs with siblings the merged copy is shallow, taken when the cycle is hit.

### Missing references

```kotlin
val doc = RefParser(
    uri = "path/to/schema.yml",
    options = RefParserOptions(onMissing = OnMissing.SKIP),
).dereference().getParsedDocument()
```

### Authentication for remote files

```kotlin
val doc = RefParser(
    uri = "path/to/schema.yml",
    auth = listOf(
        AuthenticationValue(
            key = "Authorization",
            value = "Bearer <token>",
            urlMatcher = { url -> url.contains("api.example.com") },
        )
    ),
).dereference().getParsedDocument()
```

Credentials set through the constructor or `withAuthentication(...)` reach the HTTP loaders (`HttpLoader` on JVM, `FetchLoader` on JS), including loaders you pass to `withLoaders`/`withDefaultLoaders` (any `AuthenticatedLoader`). Header auth is matched per URL (`urlPatterns` regexes or `urlMatcher`).

### HTTP errors

HTTP loaders throw `HttpStatusException(status, statusText, url)` for status >= 400 (on the JVM a 404 is a `FileNotFoundException` whose `cause` is the `HttpStatusException`, as before). For a failed `$ref` it is the `cause` of `MissingRefException`. Network failures (connection refused, DNS) follow `onMissing` on JVM and JS alike.

### HTTP proxy

| Platform | Support |
|----------|---------|
| JVM | `HttpLoader(auth).withProxy(HttpProxy(host, port, username, password, noProxy))`; `HttpProxy.fromEnvironment(uri)` reads `HTTPS_PROXY`/`HTTP_PROXY`/`ALL_PROXY`/`NO_PROXY`; `HttpLoader(auth).withProxyFromEnvironment()` applies it per URL. Without these the JDK defaults apply (`-Dhttps.proxyHost` etc., not env vars). HTTPS tunnels with Basic proxy credentials need `-Djdk.http.auth.tunneling.disabledSchemes=""`. |
| Node.js | `FetchLoader(auth).withDispatcher(dispatcher)` (JS facade: `options.dispatcher`) passes an `undici` dispatcher (e.g. `ProxyAgent`) as `fetch`'s `init.dispatcher`. Node 24+ also honors `HTTP(S)_PROXY`/`NO_PROXY` with `NODE_USE_ENV_PROXY=1`. No dependency on undici is added. |
| Browser | Browser/network settings only. |

### Loader configuration

Replace the loader chain completely:

```kotlin
val doc = RefParser("classpath:/schemas/openapi.yml")
    .withLoaders(
        ClasspathLoader(pluginClassLoader),
        FileLoader(),
        HttpLoader(),
    )
    .dereference()
    .getParsedDocument()
```

Patch only the default chain, replacing matching loader types and preserving the rest:

```kotlin
val doc = RefParser("classpath:/schemas/openapi.yml")
    .withDefaultLoaders(
        ClasspathLoader(pluginClassLoader),
    )
    .dereference()
    .getParsedDocument()
```

### Classpath loading on the JVM

```kotlin
val doc = RefParser("classpath:/schemas/openapi.yml")
    .dereference()
    .getParsedDocument()
```

### Source locations

Every node in the parsed document carries its original file and line and column range, even after dereferencing across multiple files.

```kotlin
val doc = RefParser("path/to/schema.yml")
    .dereference()
    .getParsedDocument()

val location = doc.locations["/info"]
println("${location?.file}:${location?.line}:${location?.column}")
```

### Original ref tracking

After dereferencing, you can look up which `$ref` string a given object came from.

```kotlin
val doc = RefParser("path/to/schema.yml")
    .dereference()
    .getParsedDocument()

val ref = doc.getOriginalRef(someSchemaObject)
println(ref?.refString) // e.g. "#/components/schemas/Pet"
```

### Loading from a string

Useful in tests or when you already have the document text in memory.

```kotlin
val yaml = """
    type: object
    properties:
      name:
        type: string
""".trimIndent()

val doc = RefParser.fromText(yaml).dereference().getParsedDocument()
```

### Parsing text without `$ref` resolution

`SchemaText.parse(text, uri?)` parses YAML/JSON synchronously into the map contract (`Map` with key order preserved, `List`, String, Long, Double, Boolean, null), on every platform, without resolving `$ref`. `SchemaText.parseDocument(text, uri?)` also returns source locations. Invalid text throws `SchemaParseException` (`uri`, 0-based `line`/`column` when known). Both are `@JvmStatic` for Java.

```kotlin
val root = SchemaText.parse("a: 1
b: [x, y]") // {a=1, b=[x, y]}
```

### Java on the JVM

Blocking JVM callers should use the JVM facade:

```java
import io.zenwave360.jsonrefparser.JavaRefParser;
import io.zenwave360.jsonrefparser.model.OnCircular;
import io.zenwave360.jsonrefparser.model.OnMissing;
import io.zenwave360.jsonrefparser.model.ParsedDocument;
import io.zenwave360.jsonrefparser.model.RefParserOptions;
import java.io.File;

File file = new File("src/main/resources/openapi.yml");

ParsedDocument doc = JavaRefParser.from(file)
        .withOptions(new RefParserOptions(OnCircular.SKIP, OnMissing.FAIL))
        .dereference()
        .mergeAllOf()
        .getParsedDocument();

System.out.println(doc.getSchema());
```

Patch only the default classpath loader while keeping the default file and HTTP loaders:

```java
import io.zenwave360.jsonrefparser.JavaRefParser;
import java.net.URI;

var doc = JavaRefParser.from(URI.create("classpath:catalog/service/asyncapi.yml"))
        .withResourceClassLoader(pluginClassLoader)
        .dereference()
        .getParsedDocument();
```

Patch the default loader chain explicitly:

```java
import io.zenwave360.jsonrefparser.JavaRefParser;
import io.zenwave360.jsonrefparser.io.ClasspathLoader;
import java.util.Arrays;

var doc = JavaRefParser.from("classpath:catalog/service/asyncapi.yml")
        .withDefaultLoaders(Arrays.asList(
                new ClasspathLoader(pluginClassLoader)
        ))
        .dereference()
        .getParsedDocument();
```

Replace the loader chain completely:

```java
import io.zenwave360.jsonrefparser.JavaRefParser;
import io.zenwave360.jsonrefparser.io.ClasspathLoader;
import io.zenwave360.jsonrefparser.io.FileLoader;
import io.zenwave360.jsonrefparser.io.HttpLoader;
import java.util.Arrays;

var doc = JavaRefParser.from("classpath:catalog/service/asyncapi.yml")
        .withLoaders(Arrays.asList(
                new ClasspathLoader(pluginClassLoader),
                new FileLoader(),
                new HttpLoader()
        ))
        .dereference()
        .getParsedDocument();
```

### `$Ref` Compatibility API on the JVM

The JVM module still ships the legacy compatibility API for existing `json-schema-ref-parser-jvm` users:

- `$RefParser`
- `$Refs`
- `$Ref`
- `$RefParserOptions`

Use this when you want a low-friction migration path from the old JVM library. For new JVM code, prefer `JavaRefParser`.

```java
import static io.zenwave360.jsonrefparser.$RefParserOptions.OnCircular.SKIP;

import io.zenwave360.jsonrefparser.$RefParser;
import io.zenwave360.jsonrefparser.$RefParserOptions;
import io.zenwave360.jsonrefparser.$Refs;
import java.io.File;

File file = new File("src/main/resources/openapi.yml");

$Refs refs = new $RefParser(file)
        .withOptions(new $RefParserOptions().withOnCircular(SKIP))
        .dereference()
        .mergeAllOf()
        .getRefs();

Object schema = refs.schema();
```

### Source locations with `$Refs`

```java
import io.zenwave360.jsonrefparser.$RefParser;
import java.io.File;

File file = new File("src/main/resources/openapi.yml");

var range = new $RefParser(file)
        .parse()
        .getRefs()
        .getJsonLocationRange("$.info");
```

### Node.js

The JS target exports plain object APIs designed for ESM runtimes in Node.js.

Dereference a file:

```js
import { dereferenceSchema } from "@zenwave360/json-schema-ref-parser-kmp";

const doc = await dereferenceSchema("file:///workspace/openapi.yml", true);

console.log(doc.hasCircularRefs);
console.log(doc.locations["/info"]);
```

Dereference in-memory text:

```js
import { dereferenceSchemaText } from "@zenwave360/json-schema-ref-parser-kmp";

const yaml = `
type: object
properties:
  pet:
    $ref: "#/definitions/Pet"
definitions:
  Pet:
    type: object
    properties:
      name:
        type: string
`;

const doc = await dereferenceSchemaText(yaml, "memory://pet.yml", true);
console.log(doc.schema);
```

Parse without dereferencing:

```js
import { parseSchemaText } from "@zenwave360/json-schema-ref-parser-kmp";

const doc = parseSchemaText("{\"type\":\"object\"}", "memory://schema.json");
console.log(doc.locations[""]);
```

### Browsers and Web Workers

The JS artifact also loads in a browser or a Web Worker. The Node.js `fs` module is resolved only when a
file is actually read, so loading the library never requires Node.js. In a browser, `FetchLoader` reads
`http(s)://` documents with the global `fetch`, and reaching a `file:` or `classpath:` URI throws
`CapabilityUnavailableException` instead of a generic error.

Supply your own loader when content is only reachable through the embedding application:

```kotlin
val workspaceLoader = object : DocumentLoader {
    override fun canLoad(uri: String) = uri.startsWith("workspace://")
    override suspend fun load(uri: String): String = readFromHost(uri)
}

val doc = RefParser("workspace://specs/openapi.yml")
    .withLoaders(workspaceLoader)
    .dereference()
    .getParsedDocument()
```

Ask what is available before depending on it; asking never throws:

```kotlin
RefParserPlatform.name                                         // "jvm", "node" or "browser"
RefParserPlatform.isAvailable(RefParserPlatform.FILESYSTEM)    // false in a browser
```

```js
import { refParserPlatform } from "@zenwave360/json-schema-ref-parser-kmp";

refParserPlatform(); // { name: "browser", capabilities: ["jsonrefparser.http"] }
```

The build runs `jsBrowserTest` (Karma with a headless Chromium browser) as part of `check`, so a
module-level Node.js import fails the build. Set `CHROME_BIN` if Chrome, Chromium or Edge is not found
in a standard location.

## JSON Merge Patch

The generic core module contains a non-mutating, graph-safe JSON Merge Patch utility:

```kotlin
import io.zenwave360.jsonrefparser.merge.JsonMergePatch
import io.zenwave360.jsonrefparser.merge.jsonMergePatch

val effective = JsonMergePatch.apply(target, patch)
val equivalent = jsonMergePatch(target, patch)
```

It implements RFC 7396 semantics: object members merge recursively, `null` removes an object member, and arrays/scalars replace atomically. The result does not alias mutable maps or lists from either input. Circular and shared parser graphs terminate safely.

This is the same utility that powers trait composition in [asyncapi-parser-kmp](https://github.com/ZenWave360/asyncapi-parser-kmp).

## Release

Maven Central publishing is handled by GitHub Actions. Repository prerequisites and the release sequence are documented in [RELEASING.md](RELEASING.md).

## License

JSON Schema $Ref Parser KMP is free and open-source under the [MIT license](LICENSE).
