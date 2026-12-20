# Spec Delta: spring-first-8822 — a Spring Test tool, phase 1

Status: **implemented** (2026-12-20), folded into [`SPEC.md`](SPEC.md); open questions answered with the proposed options (see ADR, "Decisions taken during the build").
Original specs: [`SPEC.md`](SPEC.md) (V1, shipped) and [`SPEC-contract.md`](SPEC-contract.md) (contract, shipped).
Decision record: [`decisions/ADR-spring-first-8822-sdk-et-spring-test.md`](decisions/ADR-spring-first-8822-sdk-et-spring-test.md).
Plan: [`plans/spring-first-8822-plan.md`](plans/spring-first-8822-plan.md), tasks [`plans/spring-first-8822-todo.md`](plans/spring-first-8822-todo.md).

## Objective

The author reviewed V1 and rejects its design:

1. The `mcp` module rewrites MCP by hand (`McpCatalogReader`: JDK `HttpClient` and JSON-RPC; `WitnessServer`: `com.sun.net.httpserver`). The only use of the MODERN SDK client is to talk to that fake server.
2. The design is not "Java": the `REPLAY` / `AUTO` / `RECORD` / `LIVE` modes come from VCR and vcrpy.

Phase 1 turns the tool into a **Spring Test tool first**, as close as possible to `MockMvc`:

- `@AutoConfigureToolChoice` adds a `ToolChoiceTester` bean, modelled on `MockMvcTester` (Spring Framework 6.2): a fluent request object that is itself an AssertJ `AssertProvider`.
- `@McpToolChoiceTest` is a test slice modelled on `@WebMvcTest`: it loads the MCP tools and the `ChatModel`, nothing else (no web server, no transport).
- The catalog comes **from the tool beans of the application context**, not from a URL.
- Settings are Spring properties; the approved file follows **approval testing** (two states), not VCR.

Target usage:

```java
@McpToolChoiceTest(properties = "toolchoice.system=You are the ticket office assistant.")
class ClubToolChoiceTest {

    @Autowired
    ToolChoiceTester toolChoice;

    @Test
    void a_sick_supporter_is_refunded() {
        assertThat(toolChoice.prompt("I am sick and cannot come on Saturday. My ticket is B-2026-0042.").trials(5))
                .calls("refund_ticket").withArgument("ticket", "B-2026-0042").atLeast(4);
    }
}
```

User: unchanged (a Java developer who maintains a Spring AI MCP server and edits tool descriptions).

## Current Behavior

See `SPEC.md` §2–§4 and `SPEC-contract.md` §1–§2: the catalog and the contract are read over Streamable HTTP from a running server (`@SpringBootTest(webEnvironment = DEFINED_PORT)`), the model sees tools served back by `WitnessServer` through the Spring AI MCP client, the JUnit 5 extension `@ToolChoiceTest` resolves one of four cassette modes.

## New Behavior

### 1. Catalog source: the application context (`ToolSource` SPI)

- Core SPI `ToolSource { Catalog catalog(); }`. The Spring implementation `ContextToolSource` reads, in this order:
  1. every `McpSyncToolRepository` and `McpAsyncToolRepository` bean (MODERN server, filled by Spring AI from `@McpTool` methods, `ToolCallback` / `ToolCallbackProvider` beans and `List<McpSyncTool>` beans), following `ToolsPage.nextCursor()`;
  2. if there is no repository bean (no MCP server starter), the `ToolCallback` and `ToolCallbackProvider` beans, converted with Spring AI's own `McpModernToolUtils.toSyncTool` so that the fingerprint is the one an MCP client would see.
- The catalog keeps name, description and input schema of each `McpSchema.Tool`; per-tool and global fingerprints are unchanged (`CatalogFingerprint`), so existing approved files stay comparable.
- Two tools with the same name, or an empty catalog, fail fast with a readable message.
- No URL, no HTTP server, no hand-written MCP client, no `WitnessServer`.

### 2. Choice without execution (`ChoiceModel` SPI)

- Core SPI `ChoiceModel { Choice choose(Catalog, String system, String user); String modelId(); default Usage lastUsage(); }` (replaces `ChoiceEngine`; `executionAttempts()` moves to the guard).
- The Spring implementation `ChatModelChoiceModel` uses the context's `ChatModel`, gives it one `GuardedToolCallback` per catalog tool (a `ToolCallback` whose `ToolDefinition` is built from the MCP tool definition and whose `call` records the attempt and throws), and **disables tool execution** with `ToolCallingAdvisor.builder().toolExecutionEligibilityChecker(response -> false)`. Only the first tool call of the answer is read; tool names are the MCP names (no client prefix any more).
- Any execution attempt fails the test, even if the choice was right, and the message says which tool was executed.
- `toolchoice.model` overrides the model of the `ChatModel` options for the call and is the model id stored in the approved file.

### 3. `ToolChoiceTester`, `@AutoConfigureToolChoice`, `@McpToolChoiceTest`

- `ToolChoiceTester` (bean, thread-safe, one per context): `prompt(String)` returns a `ToolChoiceRequest`; `ToolChoiceRequest.system(String)`, `.trials(int)` (default `toolchoice.trials`, 5), and `ToolChoiceRequest implements AssertProvider<ToolChoiceAssert>`, so plain AssertJ `assertThat(...)` works, as with `MvcTestResult`.
- `ToolChoiceAssert`: `calls(name)`, `callsOneOf(names...)`, `callsNoTool()`, `withArgument(key, value)`, `atLeast(k)` (n is the number of trials). The failure message keeps V1's content: k/n, Wilson 95 % interval, distribution, numbered choices, mode, model, catalog fingerprint, tokens, approved file path.
- Case identity: a `TestExecutionListener` (`ToolChoiceTestExecutionListener`, registered in `META-INF/spring.factories`) tells the tester the current test class and method. Approved file per test method, ApprovalTests naming: `<dir>/<TestClass>.<method>.approved.json`, several prompts in one method get entries `1`, `2`, … in that file.
- `@AutoConfigureToolChoice` imports `ToolChoiceAutoConfiguration` (listed in `META-INF/spring/<annotation>.imports`): `ToolChoiceProperties`, `ContextToolSource`, `ChatModelChoiceModel` (only if a `ChatModel` bean exists), `ToolChoiceTester`. Usable on any `@SpringBootTest`.
- `@McpToolChoiceTest` = `@BootstrapWith`, `@ExtendWith(SpringExtension.class)`, `@OverrideAutoConfiguration(enabled = false)`, `@TypeExcludeFilters(McpToolChoiceTypeExcludeFilter.class)`, `@AutoConfigureToolChoice`, `@ImportAutoConfiguration`. Attributes: `tools` (classes to include, like `controllers` of `@WebMvcTest`), `properties`, `useDefaultFilters`, `includeFilters`, `excludeFilters`.
  - Included beans: components that declare `@McpTool` methods, Spring AI `@Tool` methods, `ToolCallback` / `ToolCallbackProvider` beans, the `@SpringBootConfiguration` class (and its `@Bean` methods, as in every Boot slice).
  - Imported auto-configurations: the MCP server common ones that build the tool repositories (`McpServerAutoConfiguration`, `McpServerModernAutoConfiguration`, `ModernToolCallbackConverterAutoConfiguration`, `McpServerAnnotationScannerAutoConfiguration`, `ModernServerSpecificationFactoryAutoConfiguration`), Jackson, and the tool auto-configuration of Spring AI; **not** the web MVC transport. The `ChatModel` comes from the test (`@Import`, `@TestConfiguration`) or from the model auto-configuration listed in the imports file (see Open Questions).
- In replay, no `ChatModel` is needed: a slice without a model replays and fails only if a recording is needed.

### 4. Approved file, two states (approval testing)

- Properties (`ToolChoiceProperties`, prefix `toolchoice`): `mode` (`replay` | `record`), `model`, `system`, `trials`, `dir` (default `src/test/resources/tool-choice`), `ci` (default: `CI=true` or `GITHUB_ACTIONS=true`). Any Spring property source works (`-Dtoolchoice.mode=record`, `TOOLCHOICE_MODE`, `@McpToolChoiceTest(properties = …)`, `application-test.properties`).
- **Default `replay`**, workstation and CI alike. Replay never calls the model.
  - approved entry present and fingerprints equal (each tool, system prompt, model id, prompt text): choices replayed, assertion evaluated;
  - anything else: **failure** that names what changed (`tool 'refund_ticket': description or input schema changed`, `tool 'x' added|removed`, `system prompt changed`, `model changed: a -> b`, `prompt changed`, `no approved entry`) and `<TestClass>.<method>.received.json` written next to the approved file with the current catalog fingerprints (choices empty, since the model was not called). The message ends with `run with toolchoice.mode=record, review the diff, commit`.
- `record`: calls the model `trials` times, writes the approved file (the git diff is the review), then evaluates the assertion. Threshold failure in `record` still writes the file (the measure is the point) and fails.
- **CI never writes**: `toolchoice.mode=record` with `ci=true` fails at context start with `record is refused under CI`. The received file is still written under CI (diagnostic, git-ignored).
- File format: JSON, `"format": 2`, one object per approved file: `model`, `system` fingerprint, `tools` map name → fingerprint, `catalog` fingerprint, `entries` keyed `1`, `2`, … each with `prompt`, `choices` (tool + arguments, or text), `usage`. Format 1 cassettes are converted once by a task in the plan, not read at runtime.
- No hand-written text diff: the failure names tools from fingerprints (semantic), the file diff is left to git and to the IDE. See ADR for the ApprovalTests.Java / JSONAssert evaluation.

### 5. Contract, re-sourced from the context

- Core of the contract (`McpContract`, canonical JSON, `McpContractMarkdown`) stays framework-free.
- Source: the MODERN repositories of the context (`McpSyncToolRepository`, `McpSyncPromptRepository`, `McpSyncResourceRepository` and async variants), each listed with pagination; a section with no repository bean is absent.
- `ToolChoiceAutoConfiguration` also exposes `McpContractTester`: `assertThat(contract).matchesApproved("mcp-contract")` with the same two states (`mcp-contract.approved.json` / `.received.json`) and the same properties (`toolchoice.mode=record` approves, refused under CI).
- The element diff is produced by **JSONAssert** (already on the classpath through `spring-boot-starter-test`) if its messages name the element (`tools[name=refund_ticket].description`); otherwise `McpContractDiff` is kept. Decided by spike T0 (see plan), recorded in the ADR.

### 6. Modules and artifacts

| Artifact | What | Depends on |
|---|---|---|
| `mcp-tool-choice-test-core` | catalog, fingerprints, choice, expectation, threshold, Wilson, verdict, approved file, `ToolSource`, `ChoiceModel` | Jackson |
| `mcp-tool-choice-test-contract` | canonical contract, Markdown, diff | core |
| `mcp-tool-choice-test-spring` | `@AutoConfigureToolChoice`, `@McpToolChoiceTest`, `ToolChoiceTester`, `McpContractTester`, `ContextToolSource`, `ChatModelChoiceModel`, `GuardedToolCallback`, AssertJ assertions | core, contract, Spring AI 2.1 (`spring-ai-mcp`, `spring-ai-client-chat`), Spring Boot test autoconfigure, AssertJ |

Removed: `mcp` (reader and witness), `junit5` (`@ToolChoiceTest` extension), `spring-ai` (folded into `spring`), `CassetteMode`, `EffectiveMode`, `ModeSources`, `ChoiceEngineProvider` and its `ServiceLoader` file. No artifact name contains `springai`. Packages: `io.github.mekkiamiri.toolchoice.{core,contract,spring}`.

## Success Criteria

- `grep -rE "HttpClient|com.sun.net.httpserver|WitnessServer|McpCatalogReader|REPLAY|AUTO|LIVE" --include=*.java .` finds nothing in main code.
- The club example is an `@McpToolChoiceTest` with no `webEnvironment`, no port and no URL; its approved file replays with no model, no key and no network.
- Changing the `refund_ticket` description in a test property makes the replay fail with a message that contains `tool 'refund_ticket'` and writes the received file; no other tool is named.
- A `ToolCallback` whose `call` is reached fails the test with `tool 'x' was executed`, proven by a test that forces execution.
- `toolchoice.mode=record` with `toolchoice.ci=true` fails at startup; no file is written.
- The threshold message still shows k/n and the Wilson interval (`4/5`, lower bound `0.38`).
- The contract of the club server is produced from the context with the same canonical JSON as today's committed `mcp-contract.json` (byte-identical after renaming).
- `./mvnw verify` green without model or key; `./mvnw verify -Ppit` ≥ 80 % per module, no class excluded.
- What must NOT change: per-tool fingerprint algorithm, Wilson computation, k-out-of-N semantics, "never execute", "CI never writes", no comments in code, no employer trace.

## Boundaries (deltas)

- Always: read the real Spring AI 2.1.1 / SDK 2.2.1 classes (jar or sources) before using one; record each verified class name in the ADR "Verified API" table.
- Ask first: adding ApprovalTests.Java or any non-test-scope dependency; publishing; keeping any part of the removed modules.
- Never: a URL, socket, HTTP client or server in the tool; hand-written JSON-RPC; mode names copied from VCR; tool execution; writing approved files under CI.

## Out of Scope (Deferred)

- Phase 2 (not specified here): `@TestTemplate` over several models, cases in files, budget.
- Phase 3: extract a framework-free core with Spring and Quarkus adapters behind `ToolSource` and `ChoiceModel` (the SPIs exist now; the Quarkus adapter does not).
- Reading a remote MCP server (third-party server, not in the context): would need the SDK MODERN client, deferred.
- LangChain4j adapter; Maven Central; BOM.

## Open Questions

1. Default mode on a workstation: `replay` everywhere (proposed, pure approval testing: a missing entry fails and asks for `record`) or `record` when the entry is missing (convenient, but that is VCR's `AUTO`)?
2. `record` writes the approved file directly (proposed, git diff = approval) or writes `.received.json` that the author renames (strict ApprovalTests)?
3. Approved file per test method (proposed, ApprovalTests naming) or one file per test class keyed by method?
4. Which `ChatModel` does `@McpToolChoiceTest` load: only a user-provided bean (proposed, with an error that explains how to add one in `record`), or the Spring AI model auto-configurations found on the classpath?
5. Keep `McpContractMarkdown` in phase 1 (proposed: yes, it is a pure function of the contract) or defer it?
6. Artifact name `mcp-tool-choice-test-spring` (proposed) or `mcp-tool-choice-test-spring-boot`?
