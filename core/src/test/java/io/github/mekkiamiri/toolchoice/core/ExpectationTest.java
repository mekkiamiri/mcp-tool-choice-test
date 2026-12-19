package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Map;

import org.junit.jupiter.api.Test;

class ExpectationTest {

    static final Choice REFUND = Choice.tool("refund_ticket", Map.of("ticket", "B-2026-0042", "seats", 2));

    @Test
    void calls_matches_the_named_tool_whatever_its_arguments() {
        assertThat(Expectation.calls("refund_ticket").matches(REFUND)).isTrue();
        assertThat(Expectation.calls("ticket_info").matches(REFUND)).isFalse();
        assertThat(Expectation.calls("refund_ticket").matches(Choice.none("no"))).isFalse();
    }

    @Test
    void with_argument_compares_only_the_declared_arguments() {
        Expectation.CallsTool expectation = Expectation.calls("refund_ticket").withArgument("ticket", "B-2026-0042");

        assertThat(expectation.matches(REFUND)).isTrue();
        assertThat(expectation.withArgument("ticket", "B-1").matches(REFUND)).isFalse();
        assertThat(expectation.withArgument("missing", "x").matches(REFUND)).isFalse();
    }

    @Test
    void numbers_match_whatever_their_java_type() {
        assertThat(Expectation.calls("refund_ticket").withArgument("seats", 2.0).matches(REFUND)).isTrue();
        assertThat(Expectation.calls("refund_ticket").withArgument("seats", 3L).matches(REFUND)).isFalse();
        assertThat(Expectation.calls("refund_ticket").withArgument("seats", "2").matches(REFUND)).isTrue();
    }

    @Test
    void a_null_expected_value_matches_a_null_argument_only() {
        Choice withNull = Choice.tool("t", new java.util.HashMap<>(java.util.Collections.singletonMap("k", null)));

        assertThat(Expectation.calls("t").withArgument("k", null).matches(withNull)).isTrue();
        assertThat(Expectation.calls("t").withArgument("k", null).matches(Choice.tool("t", Map.of("k", "v")))).isFalse();
    }

    @Test
    void with_argument_keeps_the_previous_expectation_unchanged() {
        Expectation.CallsTool base = Expectation.calls("refund_ticket");
        base.withArgument("ticket", "B-1");

        assertThat(base.arguments()).isEmpty();
    }

    @Test
    void calls_one_of_accepts_any_listed_tool() {
        Expectation expectation = Expectation.callsOneOf("match_schedule", "ticket_info");

        assertThat(expectation.matches(Choice.tool("ticket_info", Map.of()))).isTrue();
        assertThat(expectation.matches(Choice.tool("match_schedule", Map.of()))).isTrue();
        assertThat(expectation.matches(REFUND)).isFalse();
        assertThat(expectation.matches(Choice.none("hi"))).isFalse();
    }

    @Test
    void calls_no_tool_accepts_only_an_answer_without_tool() {
        assertThat(Expectation.callsNoTool().matches(Choice.none("Hello"))).isTrue();
        assertThat(Expectation.callsNoTool().matches(REFUND)).isFalse();
    }

    @Test
    void each_expectation_describes_itself() {
        assertThat(Expectation.calls("refund_ticket").withArgument("ticket", "B-1"))
                .hasToString("refund_ticket(ticket=B-1)");
        assertThat(Expectation.calls("faq")).hasToString("faq(…)");
        assertThat(Expectation.callsOneOf("b", "a")).hasToString("one of [a, b]");
        assertThat(Expectation.callsNoTool()).hasToString("no tool");
    }

    @Test
    void empty_or_blank_tool_names_are_refused() {
        assertThatIllegalArgumentException().isThrownBy(() -> Expectation.calls(""))
                .withMessage("expected tool name is empty");
        assertThatIllegalArgumentException().isThrownBy(() -> Expectation.calls(null))
                .withMessage("expected tool name is empty");
        assertThatIllegalArgumentException().isThrownBy(() -> Expectation.callsOneOf())
                .withMessage("callsOneOf needs at least one tool name");
        assertThatIllegalArgumentException().isThrownBy(() -> Expectation.callsOneOf("a", " "))
                .withMessage("expected tool name is empty");
    }
}
