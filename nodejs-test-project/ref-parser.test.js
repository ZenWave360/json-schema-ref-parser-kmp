import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import http from 'node:http';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import {
    parseSchemaText,
    dereferenceSchema,
    dereferenceSchemaText,
    dereferenceSchemaValue,
    workingDirectoryUri,
    refParserPlatform,
} from '@zenwave360/json-schema-ref-parser-kmp';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const repoRoot = path.resolve(__dirname, '..');
const resourcesDir = path.join(repoRoot, 'src', 'commonTest', 'resources');

describe('JSON Schema Ref Parser KMP Node smoke tests', () => {
    it('parses inline schema text and records source locations', () => {
        const document = parseSchemaText(`
type: object
properties:
  id:
    type: string
required:
  - id
`.trim(), 'memory://node-smoke.yaml');

        assert.equal(document.schema.type, 'object');
        assert.equal(document.schema.properties.id.type, 'string');
        assert.deepEqual(document.schema.required, ['id']);
        assert.equal(document.locations['/properties/id/type'].file, 'memory://node-smoke.yaml');
        assert.equal(document.locations['/properties/id/type'].line, 3);
    });

    it('dereferences inline schema text and tracks resolved refs', async () => {
        const document = await dereferenceSchemaText(`
definitions:
  Address:
    type: object
    properties:
      street:
        type: string
type: object
properties:
  shippingAddress:
    $ref: '#/definitions/Address'
`.trim(), 'memory://inline-ref.yaml');

        assert.equal(document.schema.properties.shippingAddress.type, 'object');
        assert.equal(document.schema.properties.shippingAddress.properties.street.type, 'string');
        assert.equal(document.resolvedRefs.length, 1);
        assert.equal(document.resolvedRefs[0].refString, '#/definitions/Address');
    });

    it('dereferences file-based refs, merges allOf, and reports file locations', async () => {
        const rootSchemaPath = path.join(resourcesDir, 'GH-36', 'root.json');
        const rootSchemaUri = pathToFileURL(rootSchemaPath).href;

        const document = await dereferenceSchema(rootSchemaUri, true);

        assert.equal(document.schema.type, 'object');
        assert.equal(document.schema.properties.a.type, 'integer');
        assert.equal(document.schema.properties.ingressDomain.type, 'string');
        assert.deepEqual([...document.schema.required].sort(), ['a', 'ingressDomain']);

        const ingressLocation = document.documentLocations[rootSchemaUri.replace('root.json', 'common.schema.json')]['/properties/ingressDomain/type'];
        assert.equal(ingressLocation.file, rootSchemaUri.replace('root.json', 'common.schema.json'));
    });

    it('keeps external file information in resolved refs and source locations', async () => {
        const asyncApiPath = path.join(resourcesDir, 'asyncapi', 'original-ref', 'asyncapi-original-ref.yml');
        const asyncApiUri = pathToFileURL(asyncApiPath).href;
        const externalSchemaUri = pathToFileURL(path.join(resourcesDir, 'asyncapi', 'original-ref', 'schema.yaml')).href;

        const document = await dereferenceSchema(asyncApiUri);

        assert.equal(document.schema.components.schemas.UserSignedUpPayload.allOf[0].type, 'object');
        assert.equal(document.resolvedRefs.some(ref => ref.targetUri === externalSchemaUri), true);
        assert.equal(
            document.documentLocations[externalSchemaUri]['/BusinessEventMetadata/properties/data/type'].file,
            externalSchemaUri,
        );
    });

    it('reports the node platform with filesystem and http capabilities', () => {
        const platform = refParserPlatform();

        assert.equal(platform.name, 'node');
        assert.deepEqual([...platform.capabilities].sort(), ['jsonrefparser.filesystem', 'jsonrefparser.http']);
    });

    it('dereferences a plain JS object without mutating the input', async () => {
        const input = {
            definitions: { A: { type: 'string' } },
            items: [{ $ref: '#/definitions/A' }, 'x', true, null],
        };
        const document = await dereferenceSchemaValue(input);

        assert.equal(document.schema.items[0].type, 'string');
        assert.deepEqual(document.schema.items.slice(1), ['x', true, null]);
        assert.deepEqual(input.items[0], { $ref: '#/definitions/A' });
    });

    it('exposes the cwd as a file URI base', () => {
        assert.equal(workingDirectoryUri(), pathToFileURL(process.cwd()).href.replace(/\/?$/, '/'));
    });

    describe('options', () => {
        const cyclic = `
definitions:
  Node:
    type: object
    description: remote
    properties:
      next:
        $ref: '#/definitions/Node'
        description: local
schema:
  $ref: '#/definitions/Node'
`;

        it('onCircular fail rejects, skip keeps $ref, resolve is the default', async () => {
            await assert.rejects(dereferenceSchemaText(cyclic, 'memory://c.yml', false, { onCircular: 'fail' }), /Circular/);
            const skipped = await dereferenceSchemaText(cyclic, 'memory://c.yml', false, { onCircular: 'skip' });
            assert.ok(skipped.schema.definitions.Node.properties.next.$ref);
            const resolved = await dereferenceSchemaText(cyclic);
            assert.equal(resolved.hasCircularRefs, true);
            assert.equal(resolved.schema.definitions.Node.properties.next.$ref, undefined);
        });

        it('refSiblingPrecedence', async () => {
            const target = await dereferenceSchemaText(cyclic);
            assert.equal(target.schema.definitions.Node.properties.next.description, 'remote');
            const siblings = await dereferenceSchemaText(cyclic, 'memory://c.yml', false, { refSiblingPrecedence: 'siblingsWin' });
            assert.equal(siblings.schema.definitions.Node.properties.next.description, 'local');
        });

        it('onMissing skip keeps the $ref, fail (default) rejects', async () => {
            const text = 'a:\n  $ref: "#/definitions/Nope"\n';
            await assert.rejects(dereferenceSchemaText(text));
            const doc = await dereferenceSchemaText(text, 'memory://m.yml', false, { onMissing: 'skip' });
            assert.equal(doc.schema.a.$ref, '#/definitions/Nope');
        });

        it('onMissing skip also skips an unreachable http $ref', async () => {
            const server = http.createServer();
            await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
            const port = server.address().port;
            await new Promise(resolve => server.close(resolve));
            const text = `a:
  $ref: "http://127.0.0.1:${port}/gone.yml"
`;
            const doc = await dereferenceSchemaText(text, 'memory://m.yml', false, { onMissing: 'skip' });
            assert.equal(doc.schema.a.$ref, `http://127.0.0.1:${port}/gone.yml`);
            await assert.rejects(dereferenceSchemaText(text), /Failed to load/);
        });

        it('baseUri and mergeAllOf options', async () => {
            const doc = await dereferenceSchemaValue({ allOf: [{ properties: { a: { type: 'string' } } }] }, 'memory://x', false, { mergeAllOf: true });
            assert.equal(doc.schema.properties.a.type, 'string');
            assert.equal(doc.schema.allOf, undefined);
        });

        it('auth headers per url pattern', async () => {
            const seen = [];
            const server = http.createServer((req, res) => {
                seen.push(req.headers.authorization);
                res.end('a: x\n');
            });
            await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
            try {
                const url = `http://127.0.0.1:${server.address().port}/root.yml`;
                const doc = await dereferenceSchema(url, false, {
                    auth: [
                        { key: 'Authorization', value: 'Bearer yes', urlPattern: '.*127\\.0\\.0\\.1.*' },
                        { key: 'Authorization', value: 'Bearer no', urlPattern: '.*other\\.host.*' },
                    ],
                });
                assert.equal(doc.schema.a, 'x');
                assert.deepEqual(seen, ['Bearer yes']);
            } finally {
                server.close();
            }
        });

        it('rejects invalid enum values', async () => {
            await assert.rejects(dereferenceSchemaText('a: 1', 'memory://x', false, { onCircular: 'nope' }), /Invalid onCircular/);
        });
    });
});
