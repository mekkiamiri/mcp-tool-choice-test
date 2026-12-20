# ADR spring-first-8822: catalog from the Spring context, Spring Test API, approval testing

Status: proposed, to be validated by the author with [`SPEC-spring-first-8822.md`](../SPEC-spring-first-8822.md).
Date: 2026-12-19.

## Context

V1 reads the catalog of a running MCP server over HTTP with a hand-written client (`McpCatalogReader`) and serves it back to Spring AI through a hand-written server (`WitnessServer`), only to stop Spring AI from executing tools. Its cassette has four modes (`REPLAY`, `AUTO`, `RECORD`, `LIVE`) copied from VCR / vcrpy. The author rejects both: the tool must be designed for Spring first, close to Spring Test (`MockMvc`, `MockMvcTester`, `@WebMvcTest`), and use the real SDK and Spring AI types instead of re-implementing MCP.

## Decision 1: the catalog comes from the application context, not from the protocol

The tool runs inside the application's test context, where the MCP server's tools already exist as objects. In Spring AI 2.1.1 MODERN, every kind of tool ends up in one place:

- `@McpTool` methods → `ModernServerSpecificationFactoryAutoConfiguration.modernTools` → `List<McpSyncTool>`;
- `ToolCallback` / `ToolCallbackProvider` beans → `ModernToolCallbackConverterAutoConfiguration.modernSyncTools` → `List<McpSyncTool>`;
- `List<McpSyncTool>` beans declared by the user;
- all of them → `McpServerModernAutoConfiguration.mcpModernToolRepository` → `InMemorySyncToolRepository` (implements `McpSyncToolRepository`), the object that answers `tools/list`.

So `ContextToolSource` reads `McpSyncToolRepository` / `McpAsyncToolRepository` beans: what it reads is exactly what `tools/list` would answer, with no transport. Without an MCP server starter, it falls back to `ToolCallback` beans converted by `McpModernToolUtils.toSyncTool`, the same conversion Spring AI applies.

Consequences: the `mcp` module (JDK `HttpClient`, JSON-RPC, `com.sun.net.httpserver`) is deleted; tests no longer need `webEnvironment = DEFINED_PORT`; reading a third-party remote server is deferred (it would use the SDK MODERN client, never a hand-written one).

Rejected: keeping the HTTP reader with the SDK MODERN client instead of a hand-written one (still needs a running server and a port, still not Spring Test).

## Decision 2: no witness server; disable execution and guard each callback

`ChatModelChoiceModel` passes `GuardedToolCallback`s (definition from `McpSchema.Tool`, `call` records and throws) and disables execution with `ToolCallingAdvisor.builder().toolExecutionEligibilityChecker(response -> false)`, the mechanism V1 already proved. The guard replaces the witness counter: two independent barriers, and the failure names the executed tool.

Rejected: `internalToolExecutionEnabled(false)` — it no longer exists on `ToolCallingChatOptions` in 2.1.1 (checked with `javap`).

## Decision 3: Spring Test shape

- `ToolChoiceTester` bean modelled on `MockMvcTester`: fluent request object implementing AssertJ `AssertProvider`, so the user writes `assertThat(toolChoice.prompt(...).trials(5))`.
- `@AutoConfigureToolChoice` (imports file) and `@McpToolChoiceTest` slice modelled on `@WebMvcTest` in Boot 4.2.1: `@BootstrapWith`, `@OverrideAutoConfiguration(enabled = false)`, `@TypeExcludeFilters` with a `StandardAnnotationCustomizableTypeExcludeFilter` subclass, `@ImportAutoConfiguration`.
- Settings are Spring properties bound to `ToolChoiceProperties` (`toolchoice.*`); no system-property-only resolution chain, no JUnit extension.
- Current test method given by a `TestExecutionListener`, the Spring Test way of knowing the running test.

Rejected: keeping the JUnit 5 extension (`@ToolChoiceTest`, parameter resolution): it duplicates what the TestContext framework does and forces field-injection ordering tricks.

## Decision 4: approval testing, two states, instead of VCR modes

An approved file is either replayed (fingerprints equal) or rejected (anything changed → failure naming the change + `.received.json`). `record` is an explicit, local-only action; CI refuses it. `AUTO` and `LIVE` disappear: no silent model call, no run that measures without leaving a trace.

### Evaluation of libraries before keeping hand-written diff code

| Need | ApprovalTests.Java (`com.approvaltests:approvaltests`, Apache-2.0, active) | JSONAssert (`org.skyscreamer:jsonassert` 1.5.3, Apache-2.0, in `spring-boot-starter-test`) | Hand-written |
|---|---|---|---|
| Name the changed tool in the tool-choice failure | no: compares text, failure is a text mismatch | no: the decision is about fingerprints, not JSON | yes, already exists (`CatalogFingerprint.changesSince`), ~30 lines |
| `.approved` / `.received` file mechanics | yes, but static, stack-trace based naming (`StackTraceNamer`) and diff-tool reporters; a new runtime dependency | no | ~40 lines, names from the `TestExecutionListener` |
| Element diff of the contract (`tools[name=x].description`) | text diff only | yes in principle: JSON arrays of objects are matched by a unique key and reported as `tools[name=refund_ticket].description` | `McpContractDiff`, ~200 lines today |

Decision:
- **ApprovalTests.Java: not adopted.** Its comparison is textual and its naming is static; the tool's value is the semantic failure that names the tool. We adopt its **file naming convention** (`<Class>.<method>.approved.json` / `.received.json`) so users recognise the workflow.
- **JSONAssert: rejected after spike T0c.** In `STRICT` mode it names array positions (`tools[1].description`); in lenient modes it keys arrays by the first field whose values are unique, which for the club contract is `description`, so a description change reads as one element removed and one added (`tools[description=Refunds a ticket…]`). It never names `refund_ticket`. `McpContractDiff` is kept (it names `tool 'refund_ticket': description changed`).
- **Fingerprint comparison stays hand-written** (it is domain logic, not diffing).

## Decision 5: two SPIs now, adapters later

`ToolSource` and `ChoiceModel` are defined in `core` in phase 1, with one Spring implementation each, so phase 3 (Quarkus adapter, framework-free core) adds modules without changing the core API.

## Verified API (Spring AI 2.1.1, MCP Java SDK 2.2.1, Spring Boot 4.2.1), by `javap` on local jars

| Use | Class / member | Status |
|---|---|---|
| tools of the MODERN server | `io.modelcontextprotocol.modern.server.feature.McpSyncToolRepository#list(McpRequestContext, String cursor)` → `ToolsPage(tools, nextCursor, ttlMs, cacheScope)` | verified |
| default repository | `org.springframework.ai.mcp.modern.InMemorySyncToolRepository` (bean `mcpModernToolRepository`); `list` ignores the context (bytecode) | verified |
| request context | `io.modelcontextprotocol.modern.server.McpRequestContext`: constructor package-private | verified; pass `null`, works for the in-memory repository only — to test on custom repositories |
| tool definition | `McpSyncTool#definition()` → `io.modelcontextprotocol.modern.McpSchema.Tool` | verified |
| async variant | `McpAsyncToolRepository#list` → `Mono<ToolsPage>` | verified |
| `ToolCallback` → MCP tool | `org.springframework.ai.mcp.modern.McpModernToolUtils.toSyncTool(ToolCallback)` | verified |
| converters | `ModernToolCallbackConverterAutoConfiguration`, `ModernServerSpecificationFactoryAutoConfiguration`, `McpServerAnnotationScannerAutoConfiguration`, `McpServerModernAutoConfiguration` (package `org.springframework.ai.mcp.server.common.autoconfigure[.annotations]`) | verified |
| prompts, resources | `InMemorySyncPromptRepository`, `InMemorySyncResourceRepository` (interfaces `McpSyncPromptRepository`, `McpSyncResourceRepository`) | verified by `javap`: `McpSyncPromptRepository#list(ctx, cursor)` → `PromptsPage(prompts, nextCursor, …)`, `McpSyncResourceRepository#list` → `ResourcesPage(resources, nextCursor, …)` and default `listTemplates(ctx, cursor)` → `ResourceTemplatesPage(resourceTemplates, nextCursor, …)`; all pages are top-level records in `…modern.server.feature` |
| disable execution | `org.springframework.ai.chat.client.advisor.ToolCallingAdvisor.Builder#toolExecutionEligibilityChecker(ToolExecutionEligibilityChecker)` | verified; `ChatClient` adds a `ToolCallingAdvisor` by default (`DefaultChatClientBuilder`) |
| `internalToolExecutionEnabled` | absent from `ToolCallingChatOptions` 2.1.1 | verified absent |
| model-level execution | `AnthropicChatModel` 2.1.1 holds a `ToolCallingManager` only to resolve tool definitions (`resolveToolDefinitions`), never to execute | verified (T0b, `ExecutionDisabledSpikeTest`): `ChatModel.call` alone never executes; a `ToolCallingAdvisor` with the default checker executes; with `toolExecutionEligibilityChecker(r -> false)` the callback is not reached and the tool call is returned |
| slice | `org.springframework.boot.test.context.filter.annotation.TypeExcludeFilters`, `StandardAnnotationCustomizableTypeExcludeFilter` (spring-boot-test), `org.springframework.boot.test.autoconfigure.OverrideAutoConfiguration` (spring-boot-test-autoconfigure), model: `org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest` | verified |
| MODERN server without web transport | `McpServerJsonMapperAutoConfiguration` + `McpServerAutoConfiguration` + `McpServerModernAutoConfiguration` + `ModernToolCallbackConverterAutoConfiguration` + `McpServerAnnotationScannerAutoConfiguration` + `ModernServerSpecificationFactoryAutoConfiguration` | verified (T0a, `ModernRepositorySpikeTest`): the context starts, no stdio (needs `spring.ai.mcp.server.stdio=true`), `list(null, null)` returns `@McpTool`, `ToolCallback`, `ToolCallbackProvider` and `List<McpSyncTool>` tools; `ToolsPage` is the top-level class `io.modelcontextprotocol.modern.server.feature.ToolsPage`; `@McpTool` lives in `spring-ai-mcp-annotations` |
| JSONAssert element names | `JSONCompare.compareJSON` 1.5.3 | verified (T0c, `JsonAssertSpikeTest`): `STRICT` names positions (`tools[1].description`), lenient modes key arrays by the first unique field, which is `description` (`tools[description=…]`), never `name`/`uri`; rejected, `McpContractDiff` kept |

## Decisions taken during the build (2026-12-20)

- **Open questions of the spec: the proposed answers are kept.** `replay` everywhere by default (a missing entry fails and asks for `record`); `record` writes the approved file directly (the git diff is the approval); one approved file per test method; the slice loads only a `ChatModel` that the test provides; `McpContractMarkdown` kept; artifact `mcp-tool-choice-test-spring`.
- **The model is looked up lazily, not with `@ConditionalOnBean(ChatModel.class)`.** `ToolChoiceTester` asks an `ObjectProvider<ChoiceModel>`, then an `ObjectProvider<ChatModel>`, the first time a model is needed. A condition on an auto-configuration would depend on the order of the model auto-configurations; the lazy lookup works the same with `@Import`, `@TestConfiguration` or a model starter, and replay never needs a model. In replay without a model and without `toolchoice.model`, the model of the approved file is accepted.
- **One system prompt per test method in `record`.** The approved file holds one system fingerprint; a second system prompt in the same method fails with a message that asks for one method per system prompt.
- **`ToolChoiceResult` is also an `AssertProvider`**, so a recorded result (tokens read for the cost line) can be asserted without calling the model twice.
- **The contract assertion moves to the Spring module** (`McpContractTester`, `McpContractTesterAssert`), with the files in `toolchoice.dir` and the `toolchoice.mode` states; the contract module keeps the framework-free part (`McpContract.of`/`parse`, diff, Markdown).
- **No constant named after a VCR mode in main code**: the mode is a validated string (`replay`, `record`), so the success-criterion grep stays empty.
- **Mutation testing and Spring contexts**: PIT runs mutants inside one JVM where the Spring TestContext cache keeps contexts across mutants; bean factory methods are therefore also tested with `ApplicationContextRunner` (fresh context per test).
