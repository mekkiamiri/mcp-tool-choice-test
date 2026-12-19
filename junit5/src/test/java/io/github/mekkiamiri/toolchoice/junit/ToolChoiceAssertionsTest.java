package io.github.mekkiamiri.toolchoice.junit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectMethod;
import static org.junit.platform.testkit.engine.EventConditions.event;
import static org.junit.platform.testkit.engine.EventConditions.finishedWithFailure;
import static org.junit.platform.testkit.engine.TestExecutionResultConditions.instanceOf;
import static org.junit.platform.testkit.engine.TestExecutionResultConditions.message;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.engine.reporting.ReportEntry;
import org.junit.platform.testkit.engine.EngineTestKit;
import org.junit.platform.testkit.engine.Events;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import io.github.mekkiamiri.toolchoice.core.Wilson;
import io.github.mekkiamiri.toolchoice.mcp.WitnessServer;

class ToolChoiceAssertionsTest {

    static final Catalog CATALOG = new Catalog(List.of(new ToolDescriptor("refund_ticket", "Refunds a ticket.", "{}"),
            new ToolDescriptor("ticket_info", "Shows a ticket.", "{}"),
            new ToolDescriptor("match_schedule", "Shows the schedule.", "{}")));
    static final Choice REFUND = Choice.tool("refund_ticket", Map.of("ticket", "B-2026-0042"));
    static final Choice OTHER_TICKET = Choice.tool("refund_ticket", Map.of("ticket", "B-1"));
    static final Choice NONE = Choice.none("Please read the FAQ.");

    @TempDir
    Path cassettes;
    WitnessServer server;

    @BeforeEach
    void start() {
        AssertionFixtures.VERDICTS.clear();
        server = WitnessServer.serve(CATALOG);
    }

    @AfterEach
    void stop() {
        server.close();
    }

    EngineTestKit.Builder kit(String mode) {
        return EngineTestKit.engine("junit-jupiter")
                .configurationParameter("toolchoice.server", server.url().toString())
                .configurationParameter("toolchoice.cassettes", cassettes.toString())
                .configurationParameter("toolchoice.mode", mode)
                .configurationParameter("toolchoice.ci", "false");
    }

    Events run(Class<?> fixture, String mode) {
        return kit(mode).selectors(selectClass(fixture)).execute().testEvents();
    }

    @Test
    void the_assertion_passes_when_enough_choices_call_the_tool_with_the_argument() {
        ScriptedEngine.reset("claude-haiku-5-5", REFUND, OTHER_TICKET, REFUND);

        run(AssertionFixtures.Club.class, "live").assertStatistics(stats -> stats.succeeded(1));

        assertThat(AssertionFixtures.VERDICTS.getFirst().conforming()).isEqualTo(2);
        assertThat(AssertionFixtures.VERDICTS.getFirst().caseId()).isEqualTo("refund_with_ticket");
    }

    @Test
    void the_failure_message_explains_the_verdict_and_its_context() {
        ScriptedEngine.reset("claude-haiku-5-5", REFUND, NONE, NONE);

        run(AssertionFixtures.Club.class, "record").assertThatEvents().haveExactly(1, event(finishedWithFailure(
                instanceOf(AssertionError.class),
                message(m -> m.startsWith("""
                        tool choice below threshold for case 'refund_with_ticket': "I am sick. Ticket B-2026-0042."
                        expected: refund_ticket(ticket=B-2026-0042), at least 2 out of 3
                        actual  : 1 out of 3 (Wilson 95%:\s""" + Wilson.interval95(1, 3) + """
                        )
                        choices : no tool ×2, refund_ticket ×1
                          1. refund_ticket(ticket=B-2026-0042)
                          2. no tool: "Please read the FAQ."
                          3. no tool: "Please read the FAQ."
                        """)
                        && m.contains("mode RECORD, choices recorded to " + cassettes.resolve("Club.fake.json"))
                        && m.contains("model claude-haiku-5-5")
                        && m.contains("catalog " + CATALOG.fingerprint().shortSha())
                        && m.contains("execution attempts 0")
                        && m.contains("tokens 3000 in / 150 out")))));
    }

    @Test
    void a_replayed_verdict_says_where_it_comes_from() {
        ScriptedEngine.reset("claude-haiku-5-5", NONE, NONE, NONE);
        run(AssertionFixtures.Club.class, "record");

        run(AssertionFixtures.Club.class, "replay").assertThatEvents().haveExactly(1, event(finishedWithFailure(
                message(m -> m.contains("mode REPLAY, choices replayed from " + cassettes.resolve("Club.fake.json"))
                        && m.contains("tokens 0 in / 0 out")))));
    }

    @Test
    void a_live_verdict_says_nothing_was_written() {
        ScriptedEngine.reset("claude-haiku-5-5", NONE, NONE, NONE);

        run(AssertionFixtures.Club.class, "live").assertThatEvents().haveExactly(1, event(finishedWithFailure(
                message(m -> m.contains("mode LIVE, choices from the model, nothing written")))));
    }

    @Test
    void the_verdict_is_published_as_a_report_entry() {
        ScriptedEngine.reset("claude-haiku-5-5", REFUND, REFUND, REFUND);

        Events events = run(AssertionFixtures.Club.class, "record");

        ReportEntry entry = events.reportingEntryPublished().stream()
                .map(event -> event.getRequiredPayload(ReportEntry.class)).findFirst().orElseThrow();
        assertThat(entry.getKeyValuePairs())
                .containsEntry("toolchoice.case", "refund_with_ticket")
                .containsEntry("toolchoice.verdict",
                        "PASSED refund_ticket(ticket=B-2026-0042): 3 out of 3 (at least 2 out of 3), Wilson 95%: 0.44 – 1.00")
                .containsEntry("toolchoice.mode", "RECORD")
                .containsEntry("toolchoice.source", "RECORDED")
                .containsEntry("toolchoice.model", "claude-haiku-5-5")
                .containsEntry("toolchoice.catalog", CATALOG.fingerprint().sha256())
                .containsEntry("toolchoice.cassette", cassettes.resolve("Club.fake.json").toString())
                .containsEntry("toolchoice.executionAttempts", "0")
                .containsEntry("toolchoice.inputTokens", "3000")
                .containsEntry("toolchoice.outputTokens", "150");
    }

    @Test
    void a_failed_verdict_is_reported_as_failed() {
        ScriptedEngine.reset("claude-haiku-5-5", NONE, NONE, NONE);

        Events events = run(AssertionFixtures.Club.class, "live");

        assertThat(events.reportingEntryPublished().stream().map(e -> e.getRequiredPayload(ReportEntry.class))
                .findFirst().orElseThrow().getKeyValuePairs().get("toolchoice.verdict")).startsWith("FAILED ");
    }

    @Test
    void any_execution_attempt_fails_the_test_even_when_the_choices_are_right() {
        ScriptedEngine.reset("claude-haiku-5-5", REFUND, REFUND, REFUND).attempting(1);

        run(AssertionFixtures.Club.class, "live").assertThatEvents().haveExactly(1, event(finishedWithFailure(
                message(m -> m.startsWith("the engine let 1 tool execution through to the witness: a tool choice test "
                        + "must never execute a tool")))));
    }

    @Test
    void calls_one_of_accepts_either_tool() {
        ScriptedEngine.reset("m", Choice.tool("match_schedule", Map.of()), Choice.tool("ticket_info", Map.of()));

        run(AssertionFixtures.Ambiguous.class, "live").assertStatistics(stats -> stats.succeeded(1));
    }

    @Test
    void calls_no_tool_accepts_a_plain_answer() {
        ScriptedEngine.reset("m", Choice.none("Hello, how can I help?"));

        run(AssertionFixtures.Greeting.class, "live").assertStatistics(stats -> stats.succeeded(1));
        assertThat(AssertionFixtures.VERDICTS.getFirst().passed()).isTrue();
    }

    @Test
    void with_argument_needs_calls_first() {
        kit("live").selectors(selectMethod(AssertionFixtures.Misuse.class, "argument_without_tool",
                ToolChoice.class.getName())).execute().testEvents().assertThatEvents().haveExactly(1,
                event(finishedWithFailure(instanceOf(IllegalStateException.class),
                        message("withArgument(…) needs calls(tool) first"))));
    }

    @Test
    void a_threshold_needs_an_expectation_first() {
        kit("live").selectors(selectMethod(AssertionFixtures.Misuse.class, "threshold_without_expectation",
                ToolChoice.class.getName())).execute().testEvents().assertThatEvents().haveExactly(1,
                event(finishedWithFailure(instanceOf(IllegalStateException.class),
                        message("declare calls(…), callsOneOf(…) or callsNoTool() before atLeast(…)"))));
    }

    @Test
    void an_impossible_threshold_fails_before_calling_the_model() {
        ScriptedEngine engine = ScriptedEngine.reset("m", NONE, NONE, NONE);

        kit("live").selectors(selectMethod(AssertionFixtures.Misuse.class, "impossible_threshold",
                ToolChoice.class.getName())).execute().testEvents().assertThatEvents().haveExactly(1,
                event(finishedWithFailure(instanceOf(IllegalArgumentException.class),
                        message("impossible threshold: at least 3 out of 2"))));
        assertThat(engine.prompts()).isEmpty();
    }
}
