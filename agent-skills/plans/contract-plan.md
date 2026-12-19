# Implementation Plan: approved MCP contract

Source spec: `agent-skills/SPEC-contract.md` (delta of `agent-skills/SPEC.md`). Approved by delegation while the author was away, to be re-read.
Task list: `agent-skills/plans/contract-todo.md`.

## Overview

Widen the existing reader to any paginated list method, then add a `contract` module that turns the four lists of a live server into one canonical JSON, diffs it against an approved file element by element, and wraps that in an AssertJ assertion with ApprovalTests mechanics. Prove it against the Spring AI MODERN server of the V1 example, then document it. A Markdown renderer comes last.

## Architecture Decisions

- **Reuse, not duplicate**: the list reader lives in `McpCatalogReader` (mcp module); `read()` becomes a client of `list("tools/list", "tools")`. The contract module never opens an HTTP connection itself.
- **Same fingerprint**: `McpContract.catalog()` builds the V1 `Catalog`, so the failure message shows the fingerprint stored in cassettes.
- **Items kept raw**: the contract keeps the server's JSON items untouched except key sorting; no model classes per primitive, so a new MCP field shows up in the diff without a code change.
- **Diff on parsed JSON**, not on text: keyed by `name` / `uri` / `uriTemplate`, field by field, with a fallback for anything else.
- **Settings explicit**: `ApprovalSettings(directory, approve, ci)` built from system properties and environment in one place, injectable in tests (same pattern as V1 `ModeSources`).
- **Integration test in the spring-ai module**, which already has the MODERN server; `contract` becomes a test dependency there.

## Dependency graph

```
mcp: McpCatalogReader.list / listIfServed
  └── contract: McpContract (read, canonical JSON, parse, catalog)
        ├── McpContractDiff (differencesFrom)
        │     └── ApprovalSettings + McpContractAssert / McpContractAssertions
        │           └── spring-ai: ClubContractTest (match + drift) ── README
        └── McpContractMarkdown
```

## Task List

### Phase 1: Reader
- [x] C1 `McpCatalogReader.list` and `listIfServed` (any method, pagination, `-32601` as absent).

### Phase 2: Contract module
- [x] C2 Module skeleton and `McpContract` canonical JSON (read, sort, parse, toJson, catalog, fingerprint).
- [x] C3 `McpContractDiff`: added, removed, description, schemas, annotations, other fields, sections.
- [x] C4 `ApprovalSettings` and `McpContractAssert.matchesApprovedContract` (match, diff, missing, approve, CI).

### Checkpoint A
- [x] `./mvnw verify` green; contract and mcp PIT ≥ 80 %.

### Phase 3: Proof and docs
- [x] C5 Spring AI MODERN integration test: committed contract matches; FAQ description gives a one-tool diff.
- [x] C6 README section "Approved MCP contract", module table, spec status.
- [x] C7 `McpContractMarkdown.render` / `write`.

### Checkpoint: Complete
- [x] Spec success criteria checked; PIT contract ≥ 80 % with no exclusion; forbidden-pattern grep empty; no commit names an assistant.

## Risks and Mitigations

| Risk | Impact | Mitigation |
|------|--------|------------|
| Spring AI MODERN answers `prompts/list` with something other than `-32601` when no prompt is registered | Medium | Observe in C5; if it lists an empty array, the section is present and empty, which is fine and honest. |
| Jackson 3 pretty printer output differs across versions | Low | The approved file is compared parsed, not as text; bytes only matter for the git diff. |
| Mutation score on message formatting code | Medium | Assert full messages in tests, not `contains`. |
| A relative default directory confuses multi-module builds | Low | Maven runs tests from the module directory; documented, configurable with `-Dmcpcontract.dir`. |

## Open Questions

See `SPEC-contract.md`.
