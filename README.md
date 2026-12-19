# mcp-tool-choice-test

**Know when a tool description change makes the model pick another tool, before your users do.**

`mcp-tool-choice-test` is a JUnit 5 extension. It shows the `tools/list` catalog of your MCP server to a real model, counts how many times out of N the model picks the tool you expect (the tool is never executed), records those choices in a small JSON cassette, and replays them in CI for free. When a tool description changes, the replay fails and names the tool that changed.

Status: V1, `0.1.0-SNAPSHOT`, not published to Maven Central yet. Java 25. Apache-2.0.

## Example

```java
@SpringBootTest(classes = ClubMcpServer.class, webEnvironment = WebEnvironment.DEFINED_PORT,
        properties = "server.port=47421")
@ToolChoiceTest(server = "http://localhost:47421/mcp", system = "You are the ticket office assistant.")
class ClubToolChoiceTest {

    @Autowired
    @ToolChoiceEngine("haiku")
    ChatModel chatModel;

    @Test
    void a_sick_supporter_is_refunded(ToolChoice choice) {
        assertThat(choice.forPrompt("I am sick and cannot come on Saturday. My ticket is B-2026-0042."))
                .calls("refund_ticket")
                .withArgument("ticket", "B-2026-0042")
                .atLeast(4).outOf(5);
    }
}
```

The full, running version is [`ClubToolChoiceTest`](spring-ai/src/test/java/io/github/mekkiamiri/toolchoice/springai/ClubToolChoiceTest.java), with its cassette [`ClubToolChoiceTest.haiku.json`](spring-ai/src/test/resources/tool-choice/ClubToolChoiceTest.haiku.json).

- **First run on your machine** (mode `AUTO`): the model is called 5 times, the choices are written to `src/test/resources/tool-choice/ClubToolChoiceTest.haiku.json`. Commit it.
- **In CI** (`CI=true`, mode `REPLAY`): 0 model call, 0 $, no key. The catalog is still read from your real server.
- **Someone adds a sentence to the `refund_ticket` description**: the replay fails with

  ```
  [STALE_CASSETTE] stale cassette for case 'a_sick_supporter_is_refunded': definition of 'refund_ticket'
  changed (description or input schema). Run with -Dtoolchoice.mode=record, review the diff and commit it.
  ```

  and `ClubToolChoiceTest.haiku.received.json` shows the current catalog next to the cassette.
- **You re-record** (`-Dtoolchoice.mode=record`): if the new description pushes the model elsewhere, the test fails for the right reason:

  ```
  tool choice below threshold for case 'a_sick_supporter_is_refunded': "I am sick and cannot come on Saturday. ..."
  expected: refund_ticket(ticket=B-2026-0042), at least 4 out of 5
  actual  : 0 out of 5 (Wilson 95%: 0.00 – 0.43)
  choices : ticket_info ×5
    1. ticket_info(ticket=B-2026-0042)
    ...
  mode RECORD, choices recorded to src/test/resources/tool-choice/ClubToolChoiceTest.haiku.json,
  model claude-haiku-5-5, catalog c32cae01c28a, execution attempts 0, tokens 3265 in / 1040 out
  ```

  This is a real message: the first recording of this repository's own example scored 0 out of 5 because Haiku looked the ticket up before refunding it. A clearer `refund_ticket` description fixed it (5 out of 5), and the stale cassette forced a deliberate re-recording. The whole loop cost about a third of a cent.

## How it works

1. **Read the catalog.** `McpCatalogReader` calls `tools/list` on your server (Streamable HTTP, MCP spec `2026-07-28`, JSON or SSE, pagination) and computes a SHA-256 fingerprint of each tool (name, description, canonical input schema) and of the whole catalog.
2. **Never execute.** The Spring AI adapter serves the catalog through a `WitnessServer`, an MCP server that refuses every `tools/call` and counts the attempts. Spring AI gets its tool callbacks from the witness, tool execution is disabled, and only the first tool call of the answer is read. Any execution attempt fails the test, even if the choice was right.
3. **Count.** `atLeast(k).outOf(n)` is the threshold everyone reads. The verdict also shows the 95 % Wilson interval of k/n, so that "4 out of 5" is read as what it is: an alarm, not a proof (4/5 has a lower bound of 0.38).
4. **Record and replay.** The cassette stores decisions only (tool, arguments or answer text, token usage), one entry per case id, with the fingerprints of the catalog and of the system prompt and the model id. No header, no key, no raw provider payload: it reads well in code review.

| Mode | Calls the model | Writes the cassette | Default when |
|---|---|---|---|
| `REPLAY` | never | never | `CI=true` or `GITHUB_ACTIONS=true` |
| `AUTO` | only for cases absent from the cassette | adds them | on a workstation |
| `RECORD` | always | rewrites the cases it plays | asked for |
| `LIVE` | always | never | asked for |

Resolution: `-Dtoolchoice.mode` > `TOOLCHOICE_MODE` > `@ToolChoiceTest(mode = …)` > CI detection > `AUTO`. A misspelled mode fails. **CI never writes**: `AUTO` or `RECORD` under CI is downgraded to `REPLAY`, and the failure message says so. A stale case always fails in `REPLAY` and `AUTO`; `AUTO` never refreshes it silently.

Failure codes (`ToolChoiceCassetteException.code()`): `MISSING_RECORDING`, `STALE_CASSETTE` (catalog, system prompt or model changed, with the list of changes), `PROMPT_CHANGED` (same case id, new text), `NOT_ENOUGH_TRIALS`.

Configuration: `-Dtoolchoice.server`, `-Dtoolchoice.mode`, `-Dtoolchoice.cassettes` (default `src/test/resources/tool-choice`), or the attributes of `@ToolChoiceTest`. Each verdict is also published as a JUnit report entry (`toolchoice.verdict`, `toolchoice.mode`, `toolchoice.catalog`, tokens…).

## Modules

| Artifact | What | Depends on |
|---|---|---|
| `mcp-tool-choice-test-core` | catalog, fingerprints, expectations, Wilson, verdicts, cassette, modes, `ChoiceEngine` SPI | Jackson |
| `mcp-tool-choice-test-mcp` | `tools/list` reader, witness server | core, JDK HTTP only |
| `mcp-tool-choice-test-junit5` | `@ToolChoiceTest`, `@ToolChoiceEngine`, `ToolChoice`, AssertJ assertions | core, mcp, JUnit Jupiter, AssertJ |
| `mcp-tool-choice-test-spring-ai` | `ChatModel` adapter, found by `ServiceLoader` | core, mcp, Spring AI 2.1 |

Any other framework plugs in by implementing `ChoiceEngine` (`choose(catalog, systemPrompt, userPrompt)`, `modelId()`), or a `ChoiceEngineProvider` registered in `META-INF/services`.

## How it compares

Read in their code (revisions in the design notes), not only in their READMEs. Each of these does something better than this project.

| | Choice without execution | N trials and a threshold | Replay | Fails and names the changed tool | JUnit 5 |
|---|---|---|---|---|---|
| **Dokimos** (Java, MIT) | you write the call | yes, `runs(N)`, plus a statistical regression gate | committed baseline, "a CI run never writes a baseline" | no | yes, `@DatasetSource` |
| **PUnit** (Java, Apache-2.0) | n/a | yes, and much better statistics: Wilson, Clopper-Pearson, refuses an infeasible configuration | no | no | yes |
| **MCPJam SDK** (TypeScript, MIT) | no, its loop executes the tools | yes, `iterations`, accuracy, recall | traces on their platform | no | no |
| **cassette4j** (Java, Apache-2.0) | n/a | no | yes, HTTP-level, `REPLAY` on CI | the replay fails when the request changes, but says "no match", not which tool | yes |
| **mcp-tool-choice-test** | yes, enforced by a witness | `atLeast(k).outOf(n)` + Wilson in the report | decisions, per case | yes | yes |

Honest summary: the pieces exist. Dokimos and PUnit are stronger evaluation and statistics frameworks; cassette4j is a general HTTP recorder. What this project adds is the assembly for one narrow question (does the model still pick this MCP tool?) and a replay that fails with the cause instead of silently re-calling the model or silently replaying an old choice.

## What it is not

- Not an evaluation framework: no LLM judge, no answer-quality score, no datasets of conversations.
- Not a multi-turn or trajectory test: V1 checks the **first** tool chosen for **one** prompt.
- Not a tool tester: tools are never executed. Test your tools' behavior with ordinary tests.
- Not an HTTP recorder: it records decisions, not bytes.
- Not a proof of reliability: 5 trials is an alarm. Use more trials and read the Wilson interval before claiming a rate.

## Not in V1

LangChain4j and Quarkus adapters, several models per class (`@TestTemplate`), cases in YAML/JSON files, `passRate(p).withConfidence(c)` with an infeasibility check, `withExactArguments` and schema validation of arguments, JSON report files, cost announcement and budget ceiling, provider prompt caching, BOM, Maven Central. See [`agent-skills/SPEC.md`](agent-skills/SPEC.md).

## Build

```
./mvnw verify                 # no model, no key
./mvnw verify -Ppit           # mutation tests, threshold 80 % per module
./mvnw verify -pl spring-ai -am -Dexcluded=none -Dgroups=model   # real model, needs ANTHROPIC_* variables
```

A devcontainer is provided ([`docs/devcontainer.md`](docs/devcontainer.md), in French).

## License

Apache-2.0, see [LICENSE](LICENSE).
