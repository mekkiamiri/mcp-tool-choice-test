# Implementation Plan: mcp-tool-choice-test V1

Source spec: `agent-skills/SPEC.md`. Approved by delegation while the author was away, to be re-read.
Task list: `agent-skills/plans/v1-todo.md` (path chosen by the brief instead of `tasks/todo.md`).

## Overview

Port the proven `choix-outil` code to an English, framework-free core with a `ChoiceEngine` SPI, then add the MCP reader and witness, the JUnit 5 extension with AssertJ assertions, and the Spring AI adapter. Build bottom-up, each module green and mutation-tested before the next.

## Architecture Decisions

- **Four modules**, dependency direction `core ← mcp ← junit5`, `core + mcp ← spring-ai`. The JUnit module does not know Spring AI; it finds adapters through `ServiceLoader<ChoiceEngineProvider>`.
- **Versions from BOMs**: the parent imports `spring-boot-dependencies` 4.2.0 and `spring-ai-bom` 2.1.1 in `dependencyManagement` only. The core depends on Jackson 3 only.
- **Recording orchestration lives in the core** (`ChoiceRecorder`): mode, cassette lookup, staleness, recording, CI downgrade. The JUnit module only wires configuration, files and reports. This keeps the tricky logic testable with a fake engine and makes it reusable by the V2 Quarkus/LangChain4j adapters.
- **Fingerprints per case** in the cassette (see spec "Deviations").
- **Witness in the adapter path**: the Spring AI adapter serves the catalog through `WitnessServer` and builds callbacks from it with the Spring AI MCP client; tool execution is disabled by the advisor, and the witness counter proves it.
- **Mode resolution input is explicit** (`ModeSources(systemProperty, environment, declared, ci)`), so tests never touch real environment variables.

## Dependency graph

```
core: ToolDescriptor, Catalog, CatalogFingerprint
  └── Choice, Expectation, Threshold, Wilson, Verdict
        └── CassetteMode, Cassette, CassetteFile, ToolChoiceCassetteException
              └── ChoiceEngine SPI, ChoiceRecorder
mcp: McpCatalogReader, WitnessServer            (core)
junit5: annotations, extension, ToolChoice, assertions  (core, mcp)
spring-ai: SpringAiChoiceEngine, provider, IT, model test (core, mcp)
```

## Task List

### Phase 1: Foundation
- [ ] T0 Build skeleton: parent pom, four modules, wrapper, `.gitignore`, empty `verify` green.
- [ ] T1 Catalog and per-tool fingerprints, `changesSince`.
- [ ] T2 Choice, Expectation (`calls`, `callsOneOf`, `callsNoTool`, partial arguments).
- [ ] T3 Threshold, Wilson interval, Verdict and its message.

### Checkpoint A
- [ ] `./mvnw verify` green; core PIT ≥ 80 %.

### Phase 2: Cassette
- [ ] T4 CassetteMode and its resolution, CI downgrade.
- [ ] T5 Cassette domain: replay, staleness codes, recording.
- [ ] T6 Cassette JSON file and `.received.json`.
- [ ] T7 ChoiceEngine SPI, ChoiceEngineProvider, ChoiceRecorder (mode orchestration).

### Checkpoint B
- [ ] core complete, PIT ≥ 80 %.

### Phase 3: MCP and JUnit
- [ ] T8 McpCatalogReader (JSON, SSE, errors, pagination).
- [ ] T9 WitnessServer (tools/list, refused tools/call, counter); reader ↔ witness round trip.
- [ ] T10 JUnit extension: `@ToolChoiceTest`, `@ToolChoiceEngine`, `ToolChoice` parameter, configuration.
- [ ] T11 Assertions `ToolChoiceAssertions`, report entry, execution-attempt guard.

### Checkpoint C
- [ ] mcp and junit5 PIT ≥ 80 %; an `EngineTestKit` run shows replay, stale and record paths.

### Phase 4: Spring AI
- [ ] T12 SpringAiChoiceEngine + provider (unit tests with a scripted `ChatModel`).
- [ ] T13 Integration test with a real Spring AI MCP server (MODERN), replayed cassette, stale path.
- [ ] T14 `@Tag("model")` real-model test, run once, cost reported.

### Phase 5: Repository
- [ ] T15 PIT profile on all modules, threshold 80, results recorded.
- [ ] T16 Devcontainer and `docs/devcontainer.md`.
- [ ] T17 CI workflow (verify + PIT, manual model job).
- [ ] T18 README, CONTRIBUTING, CLAUDE.md, LEARNINGS.md, IMPOSSIBLE.md, BRANCHES not needed (single branch).

### Checkpoint: Complete
- [ ] All spec success criteria checked; forbidden-pattern grep empty; no commit message mentions an assistant.

## Risks and Mitigations

| Risk | Impact | Mitigation |
|------|--------|------------|
| Spring AI 2.1.1 not compatible with Spring Boot 4.2.0 | High | Boot is only used by tests of the adapter; fall back to 4.1.3 and record it in the spec if the context fails to start. |
| JUnit 6 + pitest-junit5-plugin 1.2.3 | Medium | Same pair already ran in the starting code under Boot 4.1; check at Checkpoint A. |
| Spring AI's MCP tool-callback API changes between 2.1.0 and 2.1.1 | Medium | Port the exact calls of the starting code (proven on 2.1.1). |
| Real-model gateway answers differ (prefixed tool names) | Low | `mcpName` mapping kept from the starting code. |
| PIT survivors in I/O code (HTTP, files) | Medium | Test through real loopback servers and temp directories, no mocks. |

## Open Questions

- See spec. None blocks V1.
