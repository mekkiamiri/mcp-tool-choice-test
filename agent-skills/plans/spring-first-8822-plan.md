# Implementation Plan: spring-first-8822, phase 1

Source spec: `agent-skills/SPEC-spring-first-8822.md` (delta of `SPEC.md` and `SPEC-contract.md`). Decisions: `agent-skills/decisions/ADR-spring-first-8822-sdk-et-spring-test.md`.
Task list: `agent-skills/plans/spring-first-8822-todo.md`.
Status: proposed, **no build before the author validates the spec, the ADR and this plan.**

## Overview

Replace the protocol-level design (hand-written MCP reader, witness server, JUnit extension, VCR modes) with a Spring Test design: a `ToolChoiceTester` bean added by `@AutoConfigureToolChoice`, a `@McpToolChoiceTest` slice, a catalog read from the MODERN tool repositories of the context, a `ChatModel` called with execution disabled and guarded callbacks, and an approved file with two states. The contract is re-sourced from the same repositories. Old modules are removed only once the new path covers the club example.

## Architecture Decisions

- **Risk first**: three spikes (T0) answer the unknowns of the ADR "Verified API" table before any production code: MODERN server auto-configuration without web transport, model-level tool execution, JSONAssert messages. Each spike is a kept test, not throwaway code.
- **Core keeps the domain** (catalog, fingerprints, expectation, threshold, Wilson, verdict) and gains the two SPIs `ToolSource` and `ChoiceModel` plus the approved file (format 2). Mode resolution leaves core: it becomes a Spring property.
- **One Spring module** `spring` (artifact `mcp-tool-choice-test-spring`), built next to the old modules, which stay green until T10 deletes them. No artifact name with `springai`.
- **Vertical slices**: each task after T3 ends with something a test class can use (source → choice → tester → replay/record → slice → example).
- **No hand-written diff for tool choice**: fingerprint changes name the tool; JSONAssert replaces `McpContractDiff` only if T0c passes.

## Dependency graph

```
T0 spikes (server without web, model execution, JSONAssert)
  └── T1 core: ToolSource, ChoiceModel, ApprovedChoices format 2, ChangeReport
        ├── T2 spring: ContextToolSource ──┐
        └── T3 spring: GuardedToolCallback + ChatModelChoiceModel
                                            └── T4 ToolChoiceProperties + auto-configuration + @AutoConfigureToolChoice
                                                  └── T5 ToolChoiceTester + ToolChoiceAssert + TestExecutionListener
                                                        └── T6 replay / record with approved and received files
                                                              └── T7 @McpToolChoiceTest slice
                                                                    └── T8 club example migrated
        T2 ── T9 contract from context + McpContractTester (after T0c)
T8 + T9 ── T10 remove mcp, junit5, spring-ai, modes ── T11 docs and CI
```

## Task List

### Phase A: unknowns and core
- [x] T0a Spike: MODERN tool repository in a context with no web transport.
- [x] T0b Spike: does `ChatModel.call` execute tools without `ToolCallingAdvisor`?
- [x] T0c Spike: JSONAssert messages on the club contract.
- [x] T1 Core SPIs and approved file format 2.

### Checkpoint A
- [x] `./mvnw verify` green; ADR "Verified API" table updated with T0 results; author told if a spike contradicts the spec.

### Phase B: Spring path
- [x] T2 `ContextToolSource`.
- [x] T3 `GuardedToolCallback` and `ChatModelChoiceModel`.
- [x] T4 Properties, auto-configuration, `@AutoConfigureToolChoice`.
- [x] T5 `ToolChoiceTester`, `ToolChoiceAssert`, test listener.
- [x] T6 Replay and record.

### Checkpoint B
- [x] `./mvnw verify -Ppit -pl core,spring -am` ≥ 80 %; a `@SpringBootTest` with `@AutoConfigureToolChoice` replays without model.

### Phase C: slice, example, contract
- [x] T7 `@McpToolChoiceTest`.
- [x] T8 Club example migrated (format 1 cassette converted once).
- [x] T9 Contract from the context.

### Checkpoint C
- [x] Spec success criteria 2–7 pass; one real-model `record` run reported with its cost (manual, `@Tag("model")`).

### Phase D: removal and docs
- [x] T10 Remove `mcp`, `junit5`, `spring-ai`, modes, `ChoiceEngine*`.
- [x] T11 README, `SPEC.md` folded, CI workflow, LEARNINGS (no correction to record).

### Checkpoint D: complete
- [ ] All spec success criteria (met), `./mvnw verify -Ppit` ≥ 80 % per module (core 99.4 %, contract 100 %, spring 100 %), `git grep` of forbidden patterns empty (done), author review (waiting).

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| `McpServerModernAutoConfiguration` needs a web transport or opens stdio in a slice | High: slice impossible as designed | T0a first; fallback: slice imports only the converter and scanner auto-configurations and `ContextToolSource` reads the `List<McpSyncTool>` beans |
| Custom `McpSyncToolRepository` uses the request context (`null` passed) | Medium | Read the in-memory repository first; for others, catch and fail with a message that names the bean; documented limit |
| `ChatModel` executes tools without the advisor | Medium | Guard fails the test; T0b decides whether to call through `ChatClient` + advisor (V1 path) |
| JSONAssert does not key arrays by `uri` / `uriTemplate` or is unstable | Low | Keep `McpContractDiff` (ADR fallback) |
| Fingerprints drift between HTTP read and context read (schema serialization) | Medium: existing approved files all stale | T2 test compares the new catalog fingerprint with the one in the committed club cassette (`c32cae01c28a` family) |
| Model auto-configuration missing in the slice for `record` | Low | Open question 4; clear error message telling how to provide a `ChatModel` |

## Open Questions

See spec "Open Questions" 1–6; T6 and T7 depend on answers 1–4.
