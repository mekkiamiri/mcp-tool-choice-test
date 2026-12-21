# Product video script

The full video, 2 to 3 minutes, no face on screen: IntelliJ shots filmed by hand, plus the terminal captures already in this folder. Voice-over or subtitles in English, one line per shot.

What is already filmed (real runs, replayed from this repository, terminal only):

| File | What it shows |
|---|---|
| `replay-green.gif` | `ClubToolChoiceTest` in replay, no model variables, 3 tests green |
| `replay-red.gif` | one sentence of `refund_ticket` rewritten, the same suite fails three times with `tool 'refund_ticket': description or input schema changed`, then `git checkout` |
| `record.gif` | `ClubToolChoiceModelTest` in record against the real model: refunds with the original description, then `actual : 0 out of 5` with the rewritten sentence |
| `demo.mp4` | the three captures with title cards, no voice |

What is left to film in IntelliJ: shots 2, 3, 5, 7 and 9 below. Shots 2 and 3 use the club server of the blog post; the others use the club example of this repository. Use a light theme, editor font at 18 or more, the Project tool window closed, and no path or user name in the title bar (open the project from a short folder such as `~/demo`).

## Plan, about 2 min 40 s

| # | Time | Shot | Voice-over / subtitle |
|---|---|---|---|
| 1 | 0:00 – 0:10 | Title card from `demo.mp4` (0:00 – 0:04) | Your MCP server has green tests. Does the model still call the right tool? |
| 2 | 0:10 – 0:30 | **IntelliJ, the club server of the blog post** (the one with unit, protocol, acceptance and mutation tests). Scroll to the `refund_ticket` description, run its test suite: the green bar. | This is a ticket office MCP server for a football club. Unit tests, protocol tests, mutation tests: all green. |
| 3 | 0:30 – 0:45 | **IntelliJ, same server.** Replace the second line of the description with `Reserved for matches cancelled by the club.` Run the same suite: still green. (In this repository the replay tests would already catch it, so film shots 2 and 3 on the blog's server.) | Now a teammate rewrites one sentence of the refund description. Not a line of Java changes. The tests stay green. |
| 4 | 0:45 – 1:05 | `record.gif`, second half: `actual : 0 out of 5` | But the model reads the description, not the code. Same request, same model: zero refunds out of five. It looks the ticket up, or it refuses. |
| 5 | 1:05 – 1:30 | **IntelliJ.** Open `ClubToolChoiceTest.java`. Put the cursor on `@McpToolChoiceTest`, then on `assertThat(...).calls("refund_ticket").atLeast(4)`. Side by side, a `@WebMvcTest` from any Spring project if you have one. | So test what the model picks. `@McpToolChoiceTest` is a Spring Test slice, like `@WebMvcTest`. It loads your tools from the context, sends the prompt to a model five times, and checks which tool it calls. The tool is never executed. |
| 6 | 1:30 – 1:50 | `record.gif`, first half | In record mode, on your machine and on purpose, it calls the real model and writes an approved file next to the test. |
| 7 | 1:50 – 2:05 | **IntelliJ.** Open `spring/src/test/resources/tool-choice/ClubToolChoiceTest.a_sick_supporter_is_refunded.approved.json`: the choices, the model id, the fingerprints. Then the Git tool window, the diff of that file. | The choices, the model and a fingerprint of every tool go to git. The pull request diff is the review. |
| 8 | 2:05 – 2:25 | `replay-red.gif` | In replay, the default and the only mode allowed in CI, there is no model, no key, no network. When a description changes, the test fails and names the tool. |
| 9 | 2:25 – 2:35 | **IntelliJ.** `ClubContractTest.java`, run it; then show the diff printed by `ClubContractDriftTest` in the Run window. | `McpContractTester` freezes the whole contract of your server and shows the sentence that changed. |
| 10 | 2:35 – 2:45 | End card from `demo.mp4` | It is a snapshot, built from source for now, and a proposal to Spring AI. Try it, break it, tell me. |

## Subtitles (SRT)

```
1
00:00:00,000 --> 00:00:10,000
Your MCP server has green tests. Does the model still call the right tool?

2
00:00:10,000 --> 00:00:30,000
A ticket office MCP server for a football club. Unit, protocol and mutation tests: all green.

3
00:00:30,000 --> 00:00:45,000
A teammate rewrites one sentence of the refund description. No Java changes. Still green.

4
00:00:45,000 --> 00:01:05,000
The model reads the description, not the code. Same request, same model: 0 refunds out of 5.

5
00:01:05,000 --> 00:01:30,000
@McpToolChoiceTest is a Spring Test slice, like @WebMvcTest. It checks which tool the model calls, and never runs it.

6
00:01:30,000 --> 00:01:50,000
Record, on your machine and on purpose: the real model, N times, into an approved file.

7
00:01:50,000 --> 00:02:05,000
Choices, model and tool fingerprints go to git. The pull request diff is the review.

8
00:02:05,000 --> 00:02:25,000
Replay, the default and the only mode in CI: no model, no key. It fails and names the tool that changed.

9
00:02:25,000 --> 00:02:35,000
McpContractTester freezes the contract of your server and shows the sentence that changed.

10
00:02:35,000 --> 00:02:45,000
A snapshot built from source, and a proposal to Spring AI (#7678). Try it, break it, tell me.
```

## Checks before publishing

- No path with a user name, no token, no internal address in any frame: pause on each IntelliJ shot, check the title bar, the Run window and the Git log.
- The figures said aloud are the ones on screen: 0 out of 5 comes from `record.gif`; any new recording replaces it.
- Upload as an unlisted video first, watch it once at 1x, then make it public and link it from the README.
