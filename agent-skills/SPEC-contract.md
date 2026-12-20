# Spec Delta: approved MCP contract

Status: implemented, then re-sourced from the Spring context by [`SPEC-spring-first-8822.md`](SPEC-spring-first-8822.md) and folded into [`SPEC.md`](SPEC.md).
Original spec: [`SPEC.md`](SPEC.md) (V1, shipped). Source study: the author's study on documentation and UI for Spring AI MCP servers (19/12/2026), which found that no standard static catalog format exists (the registry `server.json` and the Server Cards both omit tools, prompts and resources), and that no Java tool exports a catalog or shows its changes in a pull request.

## Objective

The equivalent of a committed OpenAPI file for a native MCP server, as a test: a JUnit 5 / AssertJ assertion that reads the **live** server through the protocol, turns what it lists into one canonical JSON file, compares it with an approved file committed in the repository, and fails with a diff a reviewer can read element by element.

User: the same Java developer as V1, who maintains an MCP server. The question: "what exactly did this pull request change in what my server shows to clients?".

Link with V1: the contract says **what** changed (a readable description diff); the tool-choice cassette says **whether it changes the model's choice** (stale cassette, then re-recording). Both use the same per-tool fingerprint.

## Current Behavior

- `McpCatalogReader` (mcp module) reads `tools/list` only (Streamable HTTP, spec `2026-07-28`, JSON or SSE, `nextCursor` pagination) and keeps name, description and input schema of each tool.
- `CatalogFingerprint` (core) hashes name, description and canonical input schema per tool and for the whole catalog.
- Nothing reads prompts or resources, nothing keeps output schemas, titles or annotations.

## New Behavior

### 1. Reader (mcp module, extended, no new dependency)

- `McpCatalogReader.list(method, field)` reads any paginated list method (`tools/list`, `prompts/list`, `resources/list`, `resources/templates/list`) and returns the raw items in order, following `nextCursor` up to 100 pages; the request carries the `Mcp-Method` header and the `_meta` of the `2026-07-28` transport, as `tools/list` does today.
- `McpCatalogReader.listIfServed(method, field)` returns an empty `Optional` when the server answers the JSON-RPC error `-32601` (method not found); any other error still fails.
- `read()` keeps its behavior and messages; it is rewritten on top of `list`.

### 2. New module `contract` (`mcp-tool-choice-test-contract`, package `io.github.mekkiamiri.toolchoice.contract`)

Depends on core, mcp and AssertJ. No Spring, no JUnit engine at runtime.

- `McpContract.read(URI)` reads the four lists. A list the server does not serve (`-32601`) is left out of the contract.
- **Canonical JSON**: an object with the keys `prompts`, `resourceTemplates`, `resources`, `tools` (only those served), each holding the items **exactly as the server lists them** (same field names as the MCP result), keys sorted recursively, tools and prompts sorted by `name`, resources by `uri`, resource templates by `uriTemplate`. Pretty-printed, `\n` line endings, trailing newline: the same server always gives the same bytes. Result-level fields (`nextCursor`, `ttlMs`, `cacheScope`, `resultType`, `_meta` of the result) are not part of the contract.
- `McpContract.parse(String)` reads a contract file back; `toJson()` writes it.
- `McpContract.catalog()` and `fingerprint()` give the V1 `Catalog` and `CatalogFingerprint` of its tools, so the failure message can show the catalog fingerprint stored in tool-choice cassettes.
- `McpContract.differencesFrom(approved)` returns one line group per change, in a stable order (section, then key):
  - `tool 'x' added` / `tool 'x' removed` (same for `prompt`, `resource`, `resource template`);
  - `tool 'x': description changed` followed by `  - old` and `  + new`;
  - `tool 'x': input schema changed` / `output schema changed` followed by the old and new canonical JSON;
  - `tool 'x': annotation destructiveHint changed: false -> true` (one line per annotation key, `(absent)` when missing);
  - any other field (`title`, `arguments`, `mimeType`, `_meta`, …): `tool 'x': <field> changed` with old and new JSON;
  - a section that appears or disappears with no item: `section 'prompts' added|removed`.
- `McpContractAssertions.assertThat(URI server)` / `assertThat(McpContract)` → `McpContractAssert.matchesApprovedContract(String|Path approved)`:
  - a relative path resolves against `-Dmcpcontract.dir` (default `src/test/resources`); an absolute path is used as is;
  - received file: same directory, `<name>.received.json` (git-ignored by the existing `*.received.json` rule);
  - **match**: passes and deletes a leftover received file;
  - **difference**: writes the received file and fails with `MCP contract differs from <approved> (<n> changes)`, the diff, the received path, the current and approved catalog fingerprints, and how to approve;
  - **no approved file**: writes the received file and fails with `no approved MCP contract at <path>`, and how to approve;
  - **approve**: with `-Dmcpcontract.approve=true` and not under CI, writes the approved file, deletes the received one and passes;
  - **CI never writes the approved file**: CI is `-Dmcpcontract.ci=true|false` if set, else `CI=true` or `GITHUB_ACTIONS=true`; under CI an approval request is ignored and the failure message says so.
- `McpContractMarkdown.render(McpContract)` renders a Markdown page: catalog fingerprint, then one section per served list; each tool with its title, description, annotations, a parameter table read from the input schema (`name`, `type`, `required`, `description`) and the output schema as a JSON block; prompts with their argument table; resources and templates with URI, name, MIME type and description. `write(contract, path)` writes it.

### 3. Integration and documentation

- An integration test in the spring-ai module reads the real Spring AI MCP server of the V1 example (`protocol=MODERN`) and matches a committed `mcp-contract.json`; a second test against the same server with the V1 "FAQ" description fails with a one-tool description diff and writes the received file.
- README section **"Approved MCP contract"** (English) with the example and the contract / cassette link; the module table lists the new artifact.

## Success Criteria

1. `./mvnw verify` green without a model and without a key; tests per module reported.
2. `./mvnw verify -Ppit` (or `-pl contract -am -Ppit`): `contract` ≥ 80 % mutation score, no excluded class; mcp keeps ≥ 80 %.
3. The same server read twice gives byte-identical JSON; tool order and schema key order do not change it.
4. A real description change on the Spring AI MODERN server produces a diff naming only `refund_ticket` and the description, with old and new text, and a `.received.json` next to the approved file.
5. With `CI=true`, `-Dmcpcontract.approve=true` writes nothing approved.
6. `McpCatalogReader.read()` and the V1 tests are unchanged in behavior; V1 cassettes stay valid (same tool fingerprints).
7. No comment or Javadoc, forbidden-pattern grep empty, no commit message naming an assistant.

## Boundaries

Inherited from `SPEC.md`, plus:

- Always: read through the protocol (what a client sees), never through server beans.
- Ask first: storing anything that is not a server answer in the approved file (format version, fingerprints, dates).
- Never: write the approved file under CI; execute a tool, get a prompt or read a resource content while building the contract.

## Out of Scope (Deferred)

- Export endpoint inside the application (`/mcp-contract`, Markdown or HTML page) and any UI: springdoc's `/mcp-ui` and `spring-ai-mcp-inspector` cover the UI; the study recommends contributing there instead.
- `initialize` / `server/discover` capabilities and server info in the contract (server info carries a version that changes every release).
- In-process export from the `McpSync*Repository` beans, without a port.
- Authenticated reads (headers per role) and a contract per role.
- A Maven plugin or a CLI that writes the contract outside tests.
- A separate `spring-ai-mcp-contract` repository: only if the module finds users.

## Open Questions

1. Should the approved file carry a `format` field or the MCP protocol version? V1 answer: no, pure server answers (see Ask first).
2. Should a server that stops serving `prompts/list` read as "section removed" (today) or fail the read?
3. Bare file names resolve against `src/test/resources`; is that the default the author wants, or the module directory?
