# mcp-tool-choice-test

**Know when a tool description change makes the model pick another tool, before your users do.**

![One sentence of the refund_ticket description changes: the replay fails and names the tool, with no model and no key](docs/media/replay-red.gif)

[Product slides](docs/pitch/index.html) ([online](https://mekkiamiri.github.io/mcp-tool-choice-test/docs/pitch/)) · [78-second demo video](docs/media/demo.mp4) · [record with the real model: 5 refunds, then 0 out of 5](docs/media/record.gif)

## What it is

`mcp-tool-choice-test` is a Spring Test slice for MCP servers: as `@WebMvcTest` gives you `MockMvcTester` to check which controller answers a request, `@McpToolChoiceTest` gives you `ToolChoiceTester` to check which `@McpTool` a real model picks for a prompt. The tool is never executed.

Status: phase 1 "Spring first", `0.1.1`, for Spring AI. The `core` and `contract` modules do not depend on Spring. Java 25, Spring Boot 4.2, Spring AI 2.1 (MCP MODERN, spec `2026-07-28`). Apache-2.0.

## Three tests: which one calls a real LLM?

As with any backend, separate the tests that isolate the external system, here the LLM, from the integration test that calls it. **Only `record` calls a real LLM.**

| | 1. Contract | 2. Record | 3. Replay |
|---|---|---|---|
| Level | Isolated, no LLM | **Integration, real LLM** | Isolated, the LLM is replaced by its approved answers |
| The question | What changed in what the model reads? | Does the model pick the right tool today? | Are the approved choices still valid? |
| You write | A test with `McpContractTester` | A test with `ToolChoiceTester` | Nothing more: the same test as record |
| Command | `./mvnw test` | `./mvnw test -Dtoolchoice.mode=record` | `./mvnw test` |
| Key and cost | None | Those of your model | None |
| In CI | Every pull request | Before each deployment | Every pull request |

**The contract alone is not enough.** It shows that a sentence changed, not whether the model still picks the right tool. Replay does not know either: it says that the approved choices are out of date. Only record asks the model. Run the three in CI.

**Is it a unit test?** Not strictly: contract and replay start a small Spring context, as `@WebMvcTest` does. But they use no network, no key and no model.

**Start by recording.** Contract and replay compare with an approved file that `record` writes. For the contract, recording copies your tool list and needs no model. For the tool choice, it calls the model once per trial. Review the files and commit them: they are your expected values. The MCP tools are never executed.

**When replay fails**, something changed: a tool, the prompt or the model name. It does not mean that the model now chooses worse. Record again to find out.

**Why not let CI create a missing approved file?** Because nobody would have reviewed it: a wrong choice, or a file deleted by mistake, would pass unnoticed.

### Call the real model before each deployment

Contract and replay cannot tell that the real model has started to choose differently. Add record as an integration test step before each deployment:

```yaml
- name: tool choice, real model
  env:
    ANTHROPIC_API_KEY: ${{ secrets.ANTHROPIC_API_KEY }}
  run: >
    ./mvnw -B test -Dtest='*ToolChoiceTest'
    -Dtoolchoice.mode=record
    -Dtoolchoice.ci=false
    -Dtoolchoice.dir=target/tool-choice
```

- `toolchoice.ci=false` allows `record` in CI, where it is refused by default.
- `toolchoice.dir=target/tool-choice` writes the answers to a temporary folder: the approved files in Git do not change.
- The step fails when the model picks the right tool less often than the test requires, for example `atLeast(4)` out of 5 trials. Put it before the deployment step, so that a failure stops the deployment.

Adapt the test name and the key to your project. Each test calls the model once per trial.

## Install with Maven

The modules are on Maven Central: no extra repository to declare. Add **one** dependency to your `pom.xml`, the one for your project:

| Your project | Module |
|---|---|
| Spring AI | [`mcp-tool-choice-test-spring`](#spring-ai-project) |
| Java without Spring | [`mcp-tool-choice-test-contract`](#java-project-without-spring) |
| An adapter for another framework | [`mcp-tool-choice-test-core`](#adapter-for-another-framework) |

### Spring AI project

Tool-choice tests and the approved MCP contract. It brings the two other modules with it.

```xml
<dependency>
  <groupId>io.github.mekkiamiri</groupId>
  <artifactId>mcp-tool-choice-test-spring</artifactId>
  <version>0.1.1</version>
  <scope>test</scope>
</dependency>
```

Then write a test as in the [example](#example), record the choices once with a real model, and replay them for free:

```
./mvnw test -Dtoolchoice.mode=record   # calls the model, writes the approved files: review and commit them
./mvnw test                            # replays them, without a model, a key or a network
```

### Java project without Spring

Compares two versions of an MCP contract. You provide the JSON.

```xml
<dependency>
  <groupId>io.github.mekkiamiri</groupId>
  <artifactId>mcp-tool-choice-test-contract</artifactId>
  <version>0.1.1</version>
  <scope>test</scope>
</dependency>
```

```java
McpContract approved = McpContract.parse(approvedJson);
McpContract current = McpContract.parse(currentJson);
assertThat(current.differencesFrom(approved)).isEmpty();
```

### Adapter for another framework

The counting, the thresholds and the approved choices. You implement `ToolSource` (where the tools come from) and `ChoiceModel` (how the model is called).

```xml
<dependency>
  <groupId>io.github.mekkiamiri</groupId>
  <artifactId>mcp-tool-choice-test-core</artifactId>
  <version>0.1.1</version>
  <scope>test</scope>
</dependency>
```

## Goal

A test, written once, that:

- shows the tools of your MCP server, **read from the Spring context**, to a real model, N times, and counts how often it picks the tool you expect;
- stores those choices in an **approved file** next to the test, reviewed in the pull request like any other file;
- replays them in CI for free, without a model, a key or a network, and **fails naming the tool** whose description or schema changed.

## Why

A tool description is a prompt. Adding "Before any refund, the supporter must read the FAQ" to `refund_ticket` can send the model to `ticket_info` instead, and no unit test notices: the tool still works, it is just no longer chosen. Evaluation frameworks answer "is the answer good?"; this answers the narrower question you ask when you edit a description: "does the model still pick this tool for this request?".

## Example

Your MCP server, unchanged (any `@McpTool` method, `@Tool` method, `ToolCallback` or `List<McpSyncTool>` bean):

```java
@Component
class TicketTools {

    @McpTool(name = "refund_ticket", description = "Refunds a ticket when the supporter cannot attend the match.")
    String refund(@McpToolParam(description = "Ticket number, for example B-2026-0042") String ticket) {
        return "refunded " + ticket;
    }
}
```

The test, in `src/test/java`, as you would write a `@WebMvcTest`:

```java
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import io.github.mekkiamiri.toolchoice.spring.McpToolChoiceTest;
import io.github.mekkiamiri.toolchoice.spring.ToolChoiceTester;

@McpToolChoiceTest(properties = "toolchoice.system=You are the ticket office assistant of a football club.")
class ClubToolChoiceTest {

    @Autowired
    ToolChoiceTester toolChoice;

    @Test
    void a_sick_supporter_is_refunded() {
        assertThat(toolChoice.prompt("I am sick and cannot come on Saturday. My ticket is B-2026-0042.").trials(5))
                .calls("refund_ticket").withArgument("ticket", "B-2026-0042").atLeast(4);
    }

    @Test
    void a_greeting_calls_no_tool() {
        assertThat(toolChoice.prompt("Hello!").trials(3)).callsNoTool().atLeast(3);
    }

    @Test
    void a_kick_off_question_asks_the_schedule_or_the_ticket() {
        assertThat(toolChoice.prompt("What time does Saturday's home match start?").trials(3))
                .callsOneOf("match_schedule", "ticket_info").atLeast(2);
    }
}
```

The first run has no approved file, so it fails and asks for a recording. Record once on your workstation, with a model the test provides:

```java
@TestConfiguration
class TestModel {

    @Bean
    ChatModel chatModel() {
        return AnthropicChatModel.builder()
                .options(AnthropicChatOptions.builder().model("claude-haiku-5-5").maxTokens(1024).build())
                .build();
    }
}
```

```
./mvnw test -Dtest=ClubToolChoiceTest -Dtoolchoice.mode=record   # with @Import(TestModel.class) on the test
git diff src/test/resources/tool-choice                          # review the choices, commit them
```

From then on, `./mvnw test` replays the approved files: no model, no key, no network.

`assertThat` is plain AssertJ: the request is an `AssertProvider`, as `MvcTestResult` is for `MockMvcTester`. The running version is [`ClubToolChoiceTest`](spring/src/test/java/io/github/mekkiamiri/toolchoice/spring/club/ClubToolChoiceTest.java); its approved files are in [`spring/src/test/resources/tool-choice`](spring/src/test/resources/tool-choice).

What the slice loads, as `@WebMvcTest` does for controllers:

- the components that declare `@McpTool` or Spring AI `@Tool` methods, `ToolCallback` and `ToolCallbackProvider` components, and the beans of your `@SpringBootConfiguration` (here the club's `List<McpSyncTool>`);
- the MCP server auto-configurations that fill the MODERN tool, prompt and resource repositories (`spring.ai.mcp.server.protocol=MODERN`, as for the real server);
- **not** the web transport: no port, no URL, no other `@Service` or `@Repository`.

`tools = RefundTools.class` limits the components as `controllers` does; `properties`, `useDefaultFilters`, `includeFilters` and `excludeFilters` work as on any Boot slice. `@AutoConfigureToolChoice` adds the same beans to any `@SpringBootTest`.

The `ChatModel` comes from your test, and only `record` needs it. Spring still creates the bean in `replay`, so a model whose builder refuses to start without a key needs a placeholder key when the environment has none (see [`ClubChatModel`](spring/src/test/java/io/github/mekkiamiri/toolchoice/spring/club/ClubChatModel.java)): `@Import` a configuration that declares it, or add a `@TestConfiguration`. A `ChoiceModel` bean, if you declare one, wins over the `ChatModel`. A recorded result can be asserted once: `ToolChoiceResult result = toolChoice.prompt(..).result(); assertThat(result)...`.

## How it works

1. **Catalog from the context.** `ContextToolSource` reads every `McpSyncToolRepository` and `McpAsyncToolRepository` bean, page after page: they are the objects that answer `tools/list`, so `@McpTool` methods, `ToolCallback` beans and `List<McpSyncTool>` beans all end up there. Without the MCP server starter it converts the `ToolCallback` beans with Spring AI's own `McpModernToolUtils`. Each tool gets a SHA-256 fingerprint (name, description, canonical input schema).
2. **Never execute.** `ChatModelChoiceModel` calls your `ChatModel` through a `ChatClient` whose `ToolCallingAdvisor` never executes (`toolExecutionEligibilityChecker(response -> false)`), with one `GuardedToolCallback` per tool whose `call` records the attempt and throws. Only the first tool call of the answer is read. An execution attempt fails the test with `tool 'refund_ticket' was executed`, even if the choice was right.
3. **Count.** `atLeast(k)` out of the `trials(n)` choices. The message also shows the 95 % Wilson interval: 4 out of 5 has a lower bound of 0.38, an alarm, not a proof.
4. **Approve.** The choices go to `<TestClass>.<method>.approved.json` (ApprovalTests naming), with the model id and the fingerprints of the system prompt and of each tool. A `TestExecutionListener` names the file; several prompts in one method are entries `1`, `2`, ….

### Two states, approval testing

| `toolchoice.mode` | Calls the model | Writes | On a change |
|---|---|---|---|
| `replay` (default, everywhere) | never | `<TestClass>.<method>.received.json` when something changed | fails and names it |
| `record` (on purpose) | `trials` times | `<TestClass>.<method>.approved.json` (the git diff is the review) | records it, then checks the threshold |

**By default, CI never writes the approved file**: `toolchoice.mode=record` with `CI=true` or `GITHUB_ACTIONS=true` (or `toolchoice.ci=true`) fails at context start with `record is refused under CI`. `toolchoice.ci=false` lifts this refusal, to [call the real model before a deployment](#call-the-real-model-before-each-deployment). In replay, the received file is still written (it is git-ignored, and the CI workflow keeps it as an artifact).

Replay compares, entry by entry, the model, the system prompt, each tool, the prompt and the number of trials, and names every difference: `tool 'refund_ticket': description or input schema changed`, `tool 'faq' added`, `tool 'x' removed`, `system prompt changed`, `model changed: a -> b`, `prompt changed`, `trials changed: 3 -> 5`, `no approved entry`. A threshold failure in `record` still writes the file: the measure is the point.

### Real failure messages

Someone adds the FAQ sentence to `refund_ticket` ([`StaleApprovalTest`](spring/src/test/java/io/github/mekkiamiri/toolchoice/spring/club/StaleApprovalTest.java)):

```
approved choices do not match for case 'StaleApprovalTest.a_sick_supporter_is_refunded #1': tool 'refund_ticket': description or input schema changed
approved file: target/stale-approval/StaleApprovalTest.a_sick_supporter_is_refunded.approved.json
received file: target/stale-approval/StaleApprovalTest.a_sick_supporter_is_refunded.received.json
run with toolchoice.mode=record, review the diff, commit
```

The new description pushes the model elsewhere when you record (message format from [`ToolChoiceAssertTest`](spring/src/test/java/io/github/mekkiamiri/toolchoice/spring/ToolChoiceAssertTest.java)):

```
tool choice below threshold for case 'ClubTest.sick #1': "I am sick."
expected: refund_ticket(ticket=B-2026-0042), at least 4 out of 5
actual  : 2 out of 5 (Wilson 95%: 0.12 – 0.77)
choices : refund_ticket ×3, no tool ×1, ticket_info ×1
  1. refund_ticket(ticket=B-2026-0042)
  2. refund_ticket(ticket=B-1)
  3. no tool: "Please read the FAQ."
  4. refund_ticket(ticket=B-2026-0042)
  5. ticket_info(ticket=B-2026-0042)
mode record, model claude-haiku-5-5, catalog 026ff31c5ed8, tokens 5120 in / 41 out, approved file tool-choice/ClubTest.sick.approved.json
```

### Properties

| Property | Default | Meaning |
|---|---|---|
| `toolchoice.mode` | `replay` | `replay` or `record`; anything else fails at startup |
| `toolchoice.system` | empty | system prompt; `prompt(..).system(..)` overrides it per request |
| `toolchoice.trials` | `5` | trials per prompt; `prompt(..).trials(n)` overrides it |
| `toolchoice.model` | the `ChatModel` default | model id sent in the options and stored in the approved file |
| `toolchoice.dir` | `src/test/resources/tool-choice` | approved and received files |
| `toolchoice.ci` | `true` when `CI` or `GITHUB_ACTIONS` is `true` | refuses `record` |

Any Spring property source works: `@McpToolChoiceTest(properties = …)`, `application.properties`, `-Dtoolchoice.mode=record` (unless the test sets the same property inline, which wins), `TOOLCHOICE_MODE=record`.

## Approved MCP contract

There is no OpenAPI file for an MCP server. `McpContractTester` reads the MODERN tool, prompt and resource repositories of the context and writes what they list as one canonical JSON file (the fields of the MCP answers, keys sorted, elements sorted by name or URI), with the same two states:

```java
@McpToolChoiceTest
class ClubContractTest {

    @Autowired
    McpContractTester contract;

    @Test
    void the_club_server_matches_its_approved_contract() {
        assertThat(contract).matchesApproved("mcp-contract");
    }
}
```

The club's [`mcp-contract.approved.json`](spring/src/test/resources/tool-choice/mcp-contract.approved.json), read from the context, is byte-identical to the file the previous version read over HTTP. The FAQ sentence gives ([`ClubContractDriftTest`](spring/src/test/java/io/github/mekkiamiri/toolchoice/spring/club/ClubContractDriftTest.java)):

```
MCP contract differs from target/contract-drift/mcp-contract.approved.json (1 change)
tool 'refund_ticket': description changed
  - Refunds a ticket when the supporter cannot attend the match. Takes the ticket number as written by the supporter; no need to look the ticket up first.
  + Refunds a ticket when the supporter cannot attend the match. Takes the ticket number as written by the supporter; no need to look the ticket up first. Before any refund, the supporter must read the FAQ: most requests are answered there.
received file: target/contract-drift/mcp-contract.received.json
catalog fingerprint: approved 063bcdc292ba, now dac5e8241ac3: approved tool choices recorded against 063bcdc292ba are stale
run with toolchoice.mode=record, review the diff, commit
```

**Contract and approved choices answer two questions.** The contract says **what** changed: the reviewer reads the new sentence. The approved choices say **whether the model now chooses differently**: the same change fails the replay, and `record` measures the effect. Both print the same catalog fingerprint. The contract is wider: an annotation, prompt or resource change touches the contract, not the tool choice. `McpContractMarkdown.render(contract)` turns the contract into a Markdown page.

## Architecture

```mermaid
flowchart LR
    subgraph test["Your test, Spring TestContext"]
        T["@McpToolChoiceTest<br/>ToolChoiceTester, McpContractTester"]
    end
    subgraph spring["mcp-tool-choice-test-spring"]
        L["ToolChoiceTestExecutionListener"]
        S["ContextToolSource<br/>ContextContractSource"]
        M["ChatModelChoiceModel<br/>GuardedToolCallback"]
    end
    subgraph core["mcp-tool-choice-test-core, no framework"]
        C["Catalog, fingerprints, Expectation, Threshold,<br/>Wilson, Verdict, ApprovedChoices<br/>SPI ToolSource, ChoiceModel"]
    end
    subgraph contract["mcp-tool-choice-test-contract"]
        K["McpContract, McpContractDiff,<br/>McpContractMarkdown"]
    end
    R["MODERN repositories of the context<br/>@McpTool, ToolCallback, List of McpSyncTool"]
    CM["Your ChatModel"]
    L --> T
    T --> S
    T --> M
    S --> R
    M --> CM
    S --> C
    M --> C
    S --> K
    K --> C
```

```mermaid
sequenceDiagram
    participant Test as Test method
    participant L as TestExecutionListener
    participant T as ToolChoiceTester
    participant S as ContextToolSource
    participant F as Approved file
    participant M as ChatModelChoiceModel
    L->>T: start(test class, method)
    Test->>T: assertThat(prompt(..).trials(5))
    T->>S: catalog()
    alt toolchoice.mode=replay
        T->>F: read entry, compare fingerprints
        alt nothing changed
            F-->>T: approved choices
        else something changed
            T->>F: write received file
            T-->>Test: fail, name the change
        end
    else toolchoice.mode=record
        loop trials
            T->>M: choose(catalog, system, prompt)
            M-->>T: first tool call, never executed
        end
        T->>F: write approved file
    end
    T-->>Test: ToolChoiceAssert, atLeast(4), Wilson interval
    L->>T: finish()
```

| Artifact | What | Depends on |
|---|---|---|
| `mcp-tool-choice-test-core` | catalog, fingerprints, choice, expectation, threshold, Wilson, verdict, approved file, `ToolSource` and `ChoiceModel` SPIs | Jackson |
| `mcp-tool-choice-test-contract` | canonical MCP contract, element diff, Markdown page | core |
| `mcp-tool-choice-test-spring` | `@McpToolChoiceTest`, `@AutoConfigureToolChoice`, `ToolChoiceTester`, `McpContractTester`, `ContextToolSource`, `ChatModelChoiceModel` | core, contract, Spring AI 2.1 MCP and chat client, Spring Boot test autoconfigure, AssertJ |

## Next: Quarkus, then a shared core

Phases 2 and 3 are not built; the seams they need are. `ToolSource` (`Catalog catalog()`) and `ChoiceModel` (`choose(catalog, system, user)`, `modelId()`) live in `core`, which depends on Jackson only, and so do `ApprovedChoices`, `Verdict` and the fingerprints; the contract module depends on core only. A Quarkus adapter would be one more module: a `ToolSource` over the tools Quarkus MCP Server registers, a `ChoiceModel` over a LangChain4j chat model with tools sent but never executed, and a tester bean for `@QuarkusTest` with a JUnit callback that gives the test name. The Quarkus APIs are not verified yet: the change is to be checked before it is specified ([`agent-skills/SPEC-spring-first-8822.md`](agent-skills/SPEC-spring-first-8822.md), "Out of Scope").

## How it compares

Read in their code, not only in their READMEs. Each of these does something better than this project.

| | Choice without execution | N trials and a threshold | Replay | Fails and names the changed tool | Spring Test |
|---|---|---|---|---|---|
| **Dokimos** (Java, MIT) | you write the call | yes, `runs(N)`, plus a statistical regression gate | committed baseline, "a CI run never writes a baseline" | no | JUnit 5 |
| **PUnit** (Java, Apache-2.0) | n/a | yes, and much better statistics: Wilson, Clopper-Pearson, refuses an infeasible configuration | no | no | JUnit 5 |
| **MCPJam SDK** (TypeScript, MIT) | no, its loop executes the tools | yes, `iterations`, accuracy, recall | traces on their platform | no | no |
| **cassette4j** (Java, Apache-2.0) | n/a | no | yes, HTTP-level | the replay fails when the request changes, but says "no match" | JUnit 5 |
| **mcp-tool-choice-test** | yes, an advisor that never executes plus guarded callbacks | `atLeast(k)` + Wilson in the message | approved file per test method | yes | yes, a test slice |

## Inspirations

- **Record and replay**: [VCR](https://github.com/vcr/vcr) (Ruby) and [vcrpy](https://github.com/kevin1024/vcrpy) (Python) record HTTP calls. Here, the choices of the model are recorded, not the HTTP traffic.
- **Approved files**: [ApprovalTests](https://github.com/approvals/ApprovalTests.Java), including the `.approved` and `.received` names.
- **The test slice**: `@WebMvcTest`, from Spring Boot.

Pinning MCP tool definitions also exists in other languages, for example [mcp-lock](https://github.com/dragoscv/mcp-lock) (TypeScript).

## What it is not

- Not an evaluation framework: no LLM judge, no answer-quality score, no datasets of conversations.
- Not a multi-turn or trajectory test: it checks the **first** tool chosen for **one** prompt.
- Not made for `@ParameterizedTest` or `@RepeatedTest`: one approved file holds one test method, so each invocation rewrites the file in `record` and the next one fails in `replay` with `prompt changed`. Write one method per prompt.
- Not a tool tester: tools are never executed. Test their behavior with ordinary tests.
- Not a remote-server tester: the tools come from your application context, not from a URL.
- Not a proof of reliability: 5 trials is an alarm. Use more trials and read the Wilson interval before claiming a rate.

## Build

```
./mvnw verify                 # no model, no key
./mvnw verify -Ppit           # mutation tests, threshold 80 % per module
./mvnw verify -pl spring -am -Dexcluded=none -Dgroups=model   # real model, ANTHROPIC_* variables, records to target/model-run
```

A devcontainer is provided ([`docs/devcontainer.md`](docs/devcontainer.md), in French).

## License

Apache-2.0, see [LICENSE](LICENSE).
