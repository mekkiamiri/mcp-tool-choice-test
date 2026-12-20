# Spec: mcp-tool-choice-test, phase 1 "Spring first"

Status: implemented (2026-12-20), **to be reviewed by the author** (Checkpoint D of [`plans/spring-first-8822-todo.md`](plans/spring-first-8822-todo.md)).
History: this file folds the V1 spec (JUnit 5 extension, HTTP reader, cassette modes, shipped 19/12/2026, kept in git history), the contract delta [`SPEC-contract.md`](SPEC-contract.md) and the delta [`SPEC-spring-first-8822.md`](SPEC-spring-first-8822.md), which replaced the V1 design. Decisions: [`decisions/ADR-spring-first-8822-sdk-et-spring-test.md`](decisions/ADR-spring-first-8822-sdk-et-spring-test.md).

## Objective

`mcp-tool-choice-test` is a Spring Test slice for MCP servers. As `@WebMvcTest` gives `MockMvcTester`, `@McpToolChoiceTest` gives `ToolChoiceTester`: the tools of the application context are shown to a real model N times, the tool it picks is counted (never executed), the choices are stored in an approved file next to the test and replayed for free in CI. A description change fails the replay and names the tool.

User: a Java developer who maintains a Spring AI MCP server and edits tool descriptions. The question: "if I edit this description, does the model still pick `refund_ticket` for this request?".

## Acceptance criteria

1. **Core, no framework** (`mcp-tool-choice-test-core`, Jackson only):
   - `ToolDescriptor`, `Catalog`, `CatalogFingerprint` (SHA-256 over name, description and canonical input schema, one fingerprint per tool plus the global one).
   - `Choice` (tool call with arguments, or no tool with the answer text), `Expectation` (`calls`, `callsOneOf`, `callsNoTool`, partial `withArgument`), `Threshold`, `Verdict` (k/n, Wilson 95 % interval, distribution, numbered choices), `Wilson`, `Usage`.
   - SPIs `ToolSource { Catalog catalog(); }` and `ChoiceModel { Choice choose(Catalog, String system, String user); String modelId(); default Usage lastUsage(); }`.
   - `ApprovedChoices`, `"format": 2`: model, system fingerprint, tools map, catalog fingerprint, entries `1..n` with prompt, choices, usage; same bytes for the same content; `changesFor(...)` names each change (`tool 'x': description or input schema changed`, `tool 'x' added|removed`, `system prompt changed`, `model changed: a -> b`, `prompt changed`, `trials changed: a -> b`, `no approved entry`).
2. **Contract** (`mcp-tool-choice-test-contract`, core only): canonical `McpContract` of tools, prompts, resources and resource templates (keys sorted, elements sorted by name or URI), `McpContractDiff` naming each element, `McpContractMarkdown`.
3. **Spring** (`mcp-tool-choice-test-spring`, Spring AI 2.1.1, Spring Boot 4.2.1):
   - `ContextToolSource` reads every `McpSyncToolRepository` / `McpAsyncToolRepository` bean page after page (at most 1000 pages), or, without repository, the `ToolCallback` / `ToolCallbackProvider` beans through `McpModernToolUtils.toSyncTool`; duplicate names and an empty catalog fail with a readable message.
   - `ChatModelChoiceModel` calls the context's `ChatModel` through a `ChatClient` whose `ToolCallingAdvisor` never executes, with one `GuardedToolCallback` per tool; the first tool call is read; any `call` fails the test with `tool 'x' was executed`; `toolchoice.model` overrides the options model.
   - `ToolChoiceTester.prompt(..)` returns a `ToolChoiceRequest` (`system`, `trials`, `result()`) that is an AssertJ `AssertProvider<ToolChoiceAssert>`; `ToolChoiceResult` is one too. `ToolChoiceAssert`: `calls`, `callsOneOf`, `callsNoTool`, `withArgument`, `atLeast(k)`, with k/n, Wilson, distribution, numbered choices, mode, model, catalog, tokens and file in the message.
   - `ToolChoiceTestExecutionListener` names the case after the test class and method; one approved file per method, `<dir>/<TestClass>.<method>.approved.json`, entries numbered per method.
   - `@AutoConfigureToolChoice` imports `ToolChoiceAutoConfiguration` (`ToolChoiceProperties`, `ContextToolSource`, `ToolChoiceTester`, `McpContractTester`); the model is looked up lazily (`ChoiceModel` bean, then `ChatModel` bean), only when `record` needs it.
   - `@McpToolChoiceTest` slice: `@McpTool` / `@Tool` components, `ToolCallback(Provider)` beans and the `@SpringBootConfiguration` beans; the MODERN MCP server common auto-configurations; no web transport. Attributes `tools`, `properties`, `useDefaultFilters`, `includeFilters`, `excludeFilters`.
   - Properties `toolchoice.mode` (`replay` default | `record`), `model`, `system`, `trials` (5), `dir` (`src/test/resources/tool-choice`), `ci` (default `CI` / `GITHUB_ACTIONS`). Replay never calls the model; a change fails, names it and writes `<TestClass>.<method>.received.json`; `record` writes the approved file, even when the threshold fails; `record` under CI fails at startup with `record is refused under CI`.
   - `McpContractTester` (`ContextContractSource` over the tool, prompt and resource repositories, absent section without bean): `assertThat(contract).matchesApproved("mcp-contract")` with the same two states and CI refusal.

## Tech Stack

- Java 25, Maven wrapper (`./mvnw`), Spring Boot 4.2.1 (BOM), Spring AI 2.1.1 (BOM, MCP transport MODERN, spec `2026-07-28`), Jackson 3, JUnit Jupiter 6, AssertJ.
- PIT 1.30.0 with `pitest-junit5-plugin` 1.2.3.
- Apache-2.0. Group id `io.github.mekkiamiri`, artifacts `mcp-tool-choice-test-{core,contract,spring}`, packages `io.github.mekkiamiri.toolchoice.{core,contract,spring}`.

## Commands

```
Build + tests (no model):      ./mvnw verify
Mutation tests (threshold 80): ./mvnw verify -Ppit
Real-model tests (manual):     ./mvnw verify -pl spring -am -Dexcluded=none -Dgroups=model
```

## Project Structure

```
pom.xml                      parent (BOM imports, plugins, pit profile)
core/                        mcp-tool-choice-test-core       io.github.mekkiamiri.toolchoice.core
contract/                    mcp-tool-choice-test-contract   io.github.mekkiamiri.toolchoice.contract
spring/                      mcp-tool-choice-test-spring     io.github.mekkiamiri.toolchoice.spring
agent-skills/                specs, ADR, plans
docs/devcontainer.md         devcontainer explained (French, for the author)
.github/workflows/ci.yml     verify + PIT, manual model job
```

## Code Style and Commits

No comments, no Javadoc. Records and small final classes, English names, fail fast with a message that says what to do next. Commits `type(scope): description`, `git add` separate from `git commit`, no tool or co-author mention.

## Testing Strategy

- TDD: a red `test:` commit, then a green `feat:` commit.
- Spring beans tested with `ApplicationContextRunner` (fresh context per test) as well as through the slice, because PIT reuses the TestContext cache across mutants.
- Mutation testing: PIT on every module, `mutationThreshold` 80, no excluded class, no weakened test.
- Real model: `@Tag("model")`, excluded by default, run manually or by the manual CI job with a secret; the test prints its token usage and cost.

## Boundaries

- Always: `./mvnw verify` green before a commit; `memory_pressure -Q` ≥ 30 % free and no `k6` running before `./mvnw`; secrets from the environment only; read the real Spring AI classes before using one and record them in the ADR.
- Ask first: a non-test-scope dependency; a change of the approved file format; publishing to Maven Central.
- Never: a URL, socket, HTTP client or server in the tool; hand-written JSON-RPC; mode names copied from VCR; tool execution; writing approved files under CI; comments in code; any employer trace.

## Success Criteria (met on 2026-12-20)

- `grep -rE "HttpClient|com.sun.net.httpserver|WitnessServer|McpCatalogReader|REPLAY|AUTO|LIVE" --include='*.java' .` finds nothing.
- The club example is an `@McpToolChoiceTest` with no port or URL; its approved file replays with no model, no key and no network.
- A changed `refund_ticket` description fails the replay naming only that tool and writes the received file.
- A reached `ToolCallback.call` fails with `tool 'x' was executed`.
- `record` with `ci=true` fails at startup and writes nothing.
- The threshold message shows `4 out of 5` and the Wilson lower bound `0.38`.
- The club contract read from the context is byte-identical to the contract the V1 read over HTTP.
- `./mvnw verify` green without model or key; `./mvnw verify -Ppit` ≥ 80 % per module, no class excluded.
- One real-model run reported with its cost.

## Out of Scope (Deferred)

- Phase 2: `@TestTemplate` over several models, cases in files, `passRate(p).withConfidence(c)`, budget.
- Phase 3: Quarkus adapter behind `ToolSource` and `ChoiceModel` (a `ToolSource` over the tools Quarkus MCP Server registers, a `ChoiceModel` over a LangChain4j chat model with tools never executed, a tester bean for `@QuarkusTest`); Quarkus APIs not verified yet.
- Reading a remote MCP server (needs the SDK MODERN client); LangChain4j adapter; BOM; Maven Central.
- LLM judge, multi-turn trajectories, tool execution, HTTP recording, hosted platform.
