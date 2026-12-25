# json-schema-ref-parser-kmp 0.9.26

## Fixes

- `mergeAllOf()` now merges nested schemas inside `allOf` entries, including schemas reached through external references. Previously, nested `allOf` entries could remain unmerged, leaving downstream generators without the referenced types.
- `originalAllOfs` records for outer schemas can now contain nested `allOf` entries already merged in place.
- `mergeAllOf()` visits each shared schema once. Schemas that reference each other through `allOf` no longer multiply the work, and the time grows in line with the size of the document.
