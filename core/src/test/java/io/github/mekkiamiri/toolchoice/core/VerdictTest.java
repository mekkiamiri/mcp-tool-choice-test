package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class VerdictTest {

    static final Choice REFUND = Choice.tool("refund_ticket", Map.of("ticket", "B-1"));
    static final Choice INFO = Choice.tool("ticket_info", Map.of());
    static final Choice NONE = Choice.none("Please read the FAQ.");

    @Test
    void the_verdict_counts_conforming_choices_and_passes_at_the_threshold() {
        Verdict verdict = Verdict.of("sick", "I am sick.", Expectation.calls("refund_ticket"), new Threshold(4, 5),
                List.of(REFUND, REFUND, INFO, REFUND, REFUND));

        assertThat(verdict.conforming()).isEqualTo(4);
        assertThat(verdict.passed()).isTrue();
        assertThat(verdict.wilson()).isEqualTo(Wilson.interval95(4, 5));
    }

    @Test
    void below_the_threshold_the_verdict_fails() {
        Verdict verdict = Verdict.of("sick", "I am sick.", Expectation.calls("refund_ticket"), new Threshold(4, 5),
                List.of(REFUND, NONE, INFO, REFUND, REFUND));

        assertThat(verdict.passed()).isFalse();
    }

    @Test
    void the_distribution_is_sorted_by_count_then_by_label() {
        Verdict verdict = Verdict.of("sick", "I am sick.", Expectation.calls("refund_ticket"), new Threshold(1, 6),
                List.of(NONE, INFO, REFUND, NONE, REFUND, REFUND));

        assertThat(verdict.distribution()).containsExactly(Map.entry("refund_ticket", 3L), Map.entry("no tool", 2L),
                Map.entry("ticket_info", 1L));
        assertThat(Verdict.of("x", "p", Expectation.callsNoTool(), new Threshold(1, 2), List.of(INFO, REFUND))
                .distribution()).containsExactly(Map.entry("refund_ticket", 1L), Map.entry("ticket_info", 1L));
    }

    @Test
    void the_summary_fits_on_one_line() {
        Verdict verdict = Verdict.of("sick", "I am sick.", Expectation.calls("refund_ticket"), new Threshold(4, 5),
                List.of(REFUND, REFUND, INFO, REFUND, REFUND));

        assertThat(verdict.summary())
                .isEqualTo("refund_ticket(…): 4 out of 5 (at least 4 out of 5), Wilson 95%: 0.38 – 0.96");
    }

    @Test
    void the_message_lists_expected_actual_interval_distribution_and_numbered_choices() {
        Verdict verdict = Verdict.of("sick", "I am sick.", Expectation.calls("refund_ticket").withArgument("ticket", "B-1"),
                new Threshold(4, 5), List.of(REFUND, NONE, NONE, NONE, NONE));

        assertThat(verdict.message()).isEqualTo("""
                tool choice below threshold for case 'sick': "I am sick."
                expected: refund_ticket(ticket=B-1), at least 4 out of 5
                actual  : 1 out of 5 (Wilson 95%: 0.04 – 0.62)
                choices : no tool ×4, refund_ticket ×1
                  1. refund_ticket(ticket=B-1)
                  2. no tool: "Please read the FAQ."
                  3. no tool: "Please read the FAQ."
                  4. no tool: "Please read the FAQ."
                  5. no tool: "Please read the FAQ.\"""");
    }

    @Test
    void the_choices_must_match_the_number_of_trials() {
        assertThatIllegalArgumentException().isThrownBy(() -> Verdict.of("sick", "p", Expectation.callsNoTool(),
                new Threshold(1, 2), List.of(NONE))).withMessage("2 trials expected, 1 choices received");
    }

    @Test
    void the_choices_are_copied() {
        java.util.List<Choice> choices = new java.util.ArrayList<>(List.of(NONE));
        Verdict verdict = Verdict.of("x", "p", Expectation.callsNoTool(), new Threshold(1, 1), choices);
        choices.add(INFO);

        assertThat(verdict.choices()).containsExactly(NONE).isUnmodifiable();
    }
}
