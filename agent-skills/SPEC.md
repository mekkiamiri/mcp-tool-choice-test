# Spec: mcp-tool-choice-test — V1

Status: validated by delegation while the author was away (19/12/2026), **to be re-read by the author**.
Source design: the author's design study `tool-choice-test-conception.md` (19/12/2026) and the prior-art study `choix-outil-existant-et-nom.md`. Starting code: the `choix-outil` module of the author's talk repository (not modified, ported).

## Objective

`mcp-tool-choice-test` is a JUnit 5 test that shows the `tools/list` catalog of an MCP server to a real model, counts how many times out of N it picks the right tool (without ever executing it), and replays those choices for free in CI as long as the catalog has not changed.

User: a Java developer who maintains an MCP server (or an agent on top of one) and changes tool descriptions. The question they ask: "if I edit this description, does the model still pick `refund_ticket` for this request?".

Success looks like:

- a 15-line test, written once, which records real choices locally and replays them in CI at 0 $ and without any key;
- a description change makes the replayed test fail with a stable code (`STALE_CASSETTE`) that **names the changed tool**, instead of silently calling the model again (promptfoo, inspect_ai) or silently replaying the old choice (vcrpy);
- the model never receives an executable tool, and the test proves it (witness counter = 0).

### Acceptance criteria (V1)

1. **Core without framework** (`mcp-tool-choice-test-core`, Jackson only):
   - `ToolDescriptor`, `Catalog`, `CatalogFingerprint` (SHA-256 over name, description, canonical schema, sorted; **one fingerprint per tool** plus the global one), `CatalogFingerprint.changesSince(previous)` lists `description of 'x' changed`, `tool 'y' appeared`, `tool 'z' disappeared`.
   - `Choice` (a tool call with arguments, or no tool with the answer text), `Expectation` (`calls`, `callsOneOf`, `callsNoTool`, partial `withArgument`), `Threshold` (`atLeast(k).outOf(n)`), `Verdict` (k/n, pass/fail, distribution of choices, Wilson 95 % interval, numbered choices in the message), `Wilson`.
   - SPI `ChoiceEngine { Choice choose(Catalog, String systemPrompt, String userPrompt); String modelId(); default Usage lastUsage(); default long executionAttempts(); }` and `ChoiceEngineProvider` found by `ServiceLoader` (adapts a framework object, e.g. a Spring AI `ChatModel`, into a `ChoiceEngine`).
   - Cassette: modes `REPLAY`, `AUTO`, `RECORD`, `LIVE`; resolution `-Dtoolchoice.mode` > `TOOLCHOICE_MODE` > mode declared on the annotation > `REPLAY` when CI (`CI=true` or `GITHUB_ACTIONS=true`) > `AUTO`; an unknown mode fails. **CI never writes**: `AUTO` or `RECORD` under CI is downgraded to `REPLAY` and the downgrade is reported (`LIVE` stays, it writes nothing).
   - A recording is stale when the catalog fingerprint or the system-prompt fingerprint changed; in `REPLAY` and `AUTO` a stale case **always fails** with `STALE_CASSETTE` and the list of changed tools; `AUTO` never refreshes a stale case. Same `id`, different prompt text: `PROMPT_CHANGED`. Absent case in `REPLAY`: `MISSING_RECORDING`. Fewer recorded choices than trials: `NOT_ENOUGH_TRIALS`. One exception type `ToolChoiceCassetteException` with a machine code.
   - On a stale case, a `<cassette>.received.json` file is written next to the cassette with the current catalog and its fingerprints (ApprovalTests mechanics). It is git-ignored.
   - Cassette format: JSON, `"format": 1`, one entry per case `id`, N choices stored in order, decisions only (no header, no key, no raw provider payload), token usage when known.
2. **MCP module** (`mcp-tool-choice-test-mcp`, JDK HTTP client and server only):
   - `McpCatalogReader` reads `tools/list` over the Streamable HTTP transport of the MCP spec `2026-07-28` (JSON or SSE answers, `Mcp-Method` and `MCP-Protocol-Version` headers, `nextCursor` pagination) and returns a `Catalog`.
   - `WitnessServer` serves a `Catalog` over the same transport, **refuses every `tools/call`** (`isError: true`) and counts attempts.
3. **JUnit 5 module** (`mcp-tool-choice-test-junit5`):
   - `@ToolChoiceTest(server, system, cassettes, mode)` on the class; `server` can come from `-Dtoolchoice.server`.
   - one field marked `@ToolChoiceEngine` (optional label used in the cassette file name), whose value is a `ChoiceEngine` or any object a `ChoiceEngineProvider` supports; read at parameter-resolution time, i.e. **after** Spring's field injection.
   - parameter `ToolChoice` with `forPrompt(prompt)` (case id = test method name, `#2`, `#3` when reused) and `forCase(id, prompt)`.
   - AssertJ entry point `ToolChoiceAssertions.assertThat(...)`: `calls`, `callsOneOf`, `callsNoTool`, `withArgument`, `atLeast(k).outOf(n)`.
   - the verdict (k/n, Wilson interval, mode, model, catalog fingerprint, execution attempts) is in the failure message and published as a JUnit report entry; any execution attempt fails the test.
   - cassette file: `<cassettes>/<TestClass>.<label-or-model>.json`, default directory `src/test/resources/tool-choice`.
4. **Spring AI adapter** (`mcp-tool-choice-test-spring-ai`, Spring AI 2.1.x, Spring Boot 4.2.1 for tests):
   - `SpringAiChoiceEngine` adapts a `ChatModel`: it serves the catalog through a `WitnessServer`, gets tool callbacks from it with the Spring AI MCP client (spec `2026-07-28`), disables tool execution, reads the first tool call, maps a prefixed name back to the MCP name, and reports token usage and the witness counter.
   - `SpringAiChoiceEngineProvider` registered for `ServiceLoader`.
   - integration test: a real minimal Spring AI MCP server (`spring.ai.mcp.server.protocol=MODERN`) started by `@SpringBootTest`, a committed cassette replayed **without any model**, and the stale path checked against the same server with a changed description.
   - `@Tag("model")` test that calls the real model through `ANTHROPIC_BASE_URL` / `ANTHROPIC_AUTH_TOKEN` from the environment (never written to a file), in `LIVE` mode, few trials; excluded from `./mvnw verify`.

## Tech Stack

- Java 25, Maven 3.9.12 through the wrapper (`./mvnw`).
- Jackson 3 (`tools.jackson`), JUnit Jupiter 6.1, AssertJ 3.27: versions managed by importing `spring-boot-dependencies` 4.2.1 as a BOM (versions only, the core does not depend on Spring).
- Spring AI 2.1.1 (`spring-ai-bom`), MCP Java SDK `mcp-core` as brought by Spring AI (adapter and tests only).
- PIT 1.30.0 with `pitest-junit5-plugin` 1.2.3.
- License Apache-2.0. Group id `io.github.mekkiamiri`, artifact ids `mcp-tool-choice-test-*`, packages `io.github.mekkiamiri.toolchoice.*`.

## Commands

```
Build + tests (no model):        ./mvnw verify
Mutation tests (threshold 80):    ./mvnw verify -Ppit
Real-model tests (manual):        ./mvnw verify -pl spring-ai -am -Dgroups=model -Dexcluded=none -Dtoolchoice.mode=live
Dependencies offline (container): ./mvnw -q -DskipTests dependency:go-offline
```

## Project Structure

```
pom.xml                      parent (BOM imports, plugins, pit profile)
core/                        mcp-tool-choice-test-core      io.github.mekkiamiri.toolchoice.core
mcp/                         mcp-tool-choice-test-mcp       io.github.mekkiamiri.toolchoice.mcp
junit5/                      mcp-tool-choice-test-junit5    io.github.mekkiamiri.toolchoice.junit
spring-ai/                   mcp-tool-choice-test-spring-ai io.github.mekkiamiri.toolchoice.springai
agent-skills/                SPEC.md, plans/v1-plan.md, plans/v1-todo.md
docs/devcontainer.md         devcontainer explained (French, for the author)
.devcontainer/               devcontainer.json
.github/workflows/ci.yml     verify + PIT, manual model job
```

## Code Style

No comments, no Javadoc (a hook rejects them). Records and small final classes, English names, fail fast with a readable message.

```java
public record Threshold(int atLeast, int trials) {
    public Threshold {
        if (trials < 1 || atLeast < 1 || atLeast > trials) {
            throw new IllegalArgumentException("impossible threshold: at least " + atLeast + " out of " + trials);
        }
    }

    public boolean isMetBy(long conforming) {
        return conforming >= atLeast;
    }
}
```

Commits: `type(scope): description`, `git add` separate from `git commit`, no tool or co-author mention.

## Testing Strategy

- TDD per task: a red `test:` commit, then a green `feat:` commit.
- Unit tests in each module next to the code package (`src/test/java`, same package). JUnit module tested through `junit-platform-testkit` (`EngineTestKit`) on fixture test classes.
- MCP reader and witness tested against each other and against a real Spring AI MCP server (spring-ai module tests).
- Mutation testing: PIT on every module, `mutationThreshold` 80, no excluded class, no weakened test.
- Real model: `@Tag("model")`, excluded by default (`excludedGroups`), run manually or by the manual CI job with a secret.

## Boundaries

- Always: `./mvnw verify` green before a commit; check `memory_pressure -Q` (≥ 30 % free) and that no `k6` runs before `./mvnw`; secrets from the environment only.
- Ask first: new runtime dependency in `core`; change of cassette format; publishing to Maven Central; creating the GitHub repository (the coordinator does it).
- Never: execute a tool; write a cassette from CI; store headers, keys or gateway spending/budget headers in a cassette; native image on the workstation; comments in code; any employer trace in the repository.

## Success Criteria

- `./mvnw verify` green without network to a model and without any key.
- `./mvnw verify -Ppit`: every module ≥ 80 % mutation score, no class excluded.
- The integration test replays a committed cassette against a real Spring AI MCP server with no model, and a changed description yields `STALE_CASSETTE` naming the tool and writes `.received.json`.
- One real-model run reported with its cost.
- `.devcontainer/devcontainer.json` is valid JSON with known keys; `docs/devcontainer.md` explains every line.
- CI workflow uses actions pinned by commit hash, no comment.

## Deviations from the design study (decided while the author was away)

- **Recording fingerprints are stored per case**, not once per file: `RECORD` on a subset of cases keeps every case honest about the catalog it was recorded against. The file stays readable (one small `tools` map per case).
- **The MCP module uses the JDK HTTP client and server**, not the MCP Java SDK: zero runtime dependency, and the code already proven against the `2026-07-28` transport in the starting code. The Spring AI adapter does use the SDK (through Spring AI) to talk to the witness.
- **`ChoiceEngine.executionAttempts()`** added to the SPI so the report can show the witness counter without the JUnit module knowing the adapter.
- Cost ceiling (`Budget`) not in V1: the author removed the cost ceiling for real-model tests; usage tokens are still recorded.

## Out of Scope (Deferred to V2)

- `mcp-tool-choice-test-langchain4j` and `mcp-tool-choice-test-quarkus` adapters (`@ToolChoiceCatalog` on an injected `McpClient`).
- Several `@ToolChoiceEngine` fields played as a `@TestTemplate` (one cassette per model).
- Cases in YAML/JSON files (`@ToolChoiceSource`, `ToolChoiceCase`, `meetsExpectation()`), `CaseLoader` SPI.
- `passRate(p).withConfidence(c).outOf(n)` with the infeasibility refusal, early stop in `LIVE`.
- `withExactArguments`, `withValidArguments` (JSON-schema validation), `asCapability()` / `asRegression()` tags.
- JSON report files in `target/tool-choice-reports/`, suite-level score; cost announcement before running; `-Dtoolchoice.budget` ceiling; provider prompt caching.
- BOM module; Maven Central publication.
- Everything listed as "not done" in the design study §2.7 (LLM judge, multi-turn trajectories, tool execution, HTTP proxy recording, baseline regression gate, hosted platform).

## Open Questions

1. Final name: `mcp-tool-choice-test` confirmed by the author for this repository; `spring-ai-tool-choice-test` only if it joins spring-ai-community.
2. Should `forPrompt` derive the case id from the method name (V1) or require an explicit id (MCPJam lesson)? V1 offers both, the author decides the default.
3. Should the `.received.json` file also be written under CI (today: yes, it is diagnostic and git-ignored, never the cassette)?
