package io.github.mekkiamiri.toolchoice.junit;

import static io.github.mekkiamiri.toolchoice.junit.ToolChoiceAssertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.github.mekkiamiri.toolchoice.core.ChoiceEngine;
import io.github.mekkiamiri.toolchoice.core.Verdict;

final class AssertionFixtures {

    static final List<Verdict> VERDICTS = new ArrayList<>();

    private AssertionFixtures() {
    }

    @Tag("fixture")
    @ToolChoiceTest(system = "You are the ticketing assistant.")
    static class Club {

        @ToolChoiceEngine("fake")
        ChoiceEngine engine = ScriptedEngine.INSTANCE;

        @Test
        void refund_with_ticket(ToolChoice choice) {
            VERDICTS.add(assertThat(choice.forPrompt("I am sick. Ticket B-2026-0042."))
                    .calls("refund_ticket")
                    .withArgument("ticket", "B-2026-0042")
                    .atLeast(2).outOf(3));
        }
    }

    @Tag("fixture")
    @ToolChoiceTest
    static class Ambiguous {

        @ToolChoiceEngine
        ChoiceEngine engine = ScriptedEngine.INSTANCE;

        @Test
        void schedule_or_ticket(ToolChoice choice) {
            VERDICTS.add(assertThat(choice.forPrompt("When does the match start?"))
                    .callsOneOf("match_schedule", "ticket_info").atLeast(2).outOf(2));
        }
    }

    @Tag("fixture")
    @ToolChoiceTest
    static class Greeting {

        @ToolChoiceEngine
        ChoiceEngine engine = ScriptedEngine.INSTANCE;

        @Test
        void hello(ToolChoice choice) {
            VERDICTS.add(assertThat(choice.forPrompt("Hello!")).callsNoTool().atLeast(1).outOf(1));
        }
    }

    @Tag("fixture")
    @ToolChoiceTest
    static class Misuse {

        @ToolChoiceEngine
        ChoiceEngine engine = ScriptedEngine.INSTANCE;

        @Test
        void argument_without_tool(ToolChoice choice) {
            assertThat(choice.forPrompt("x")).callsNoTool().withArgument("k", "v");
        }

        @Test
        void threshold_without_expectation(ToolChoice choice) {
            assertThat(choice.forPrompt("x")).atLeast(1).outOf(1);
        }

        @Test
        void impossible_threshold(ToolChoice choice) {
            assertThat(choice.forPrompt("x")).callsNoTool().atLeast(3).outOf(2);
        }
    }
}
