package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import io.github.mekkiamiri.toolchoice.core.Usage;

class ToolChoiceAssertTest {

    static final Catalog CATALOG = new Catalog(List.of(new ToolDescriptor("refund_ticket", "Refunds a ticket.", "{}")));
    static final Choice REFUND = Choice.tool("refund_ticket", Map.of("ticket", "B-2026-0042"));
    static final Choice OTHER_TICKET = Choice.tool("refund_ticket", Map.of("ticket", "B-1"));
    static final Choice INFO = Choice.tool("ticket_info", Map.of("ticket", "B-2026-0042"));
    static final Choice NONE = Choice.none("Please read the FAQ.");

    static ToolChoiceAssert assertThatChoices(Choice... choices) {
        return new ToolChoiceAssert(new ToolChoiceResult("ClubTest.sick #1", "I am sick.", List.of(choices), "replay",
                "claude-haiku-5-5", CATALOG.fingerprint(), new Usage(5120, 41),
                Path.of("tool-choice/ClubTest.sick.approved.json")));
    }

    @Test
    void enough_conforming_choices_pass() {
        assertThatChoices(REFUND, REFUND, REFUND, REFUND, NONE).calls("refund_ticket").withArgument("ticket", "B-2026-0042")
                .atLeast(4);
    }

    @Test
    void too_few_conforming_choices_fail_with_k_out_of_n_wilson_the_distribution_and_the_context() {
        assertThatThrownBy(() -> assertThatChoices(REFUND, OTHER_TICKET, NONE, REFUND, INFO).calls("refund_ticket")
                .withArgument("ticket", "B-2026-0042").atLeast(4))
                .isInstanceOf(AssertionError.class)
                .hasMessage("tool choice below threshold for case 'ClubTest.sick #1': \"I am sick.\"\n"
                        + "expected: refund_ticket(ticket=B-2026-0042), at least 4 out of 5\n"
                        + "actual  : 2 out of 5 (Wilson 95%: 0.12 – 0.77)\n"
                        + "choices : refund_ticket ×3, no tool ×1, ticket_info ×1\n"
                        + "  1. refund_ticket(ticket=B-2026-0042)\n"
                        + "  2. refund_ticket(ticket=B-1)\n"
                        + "  3. no tool: \"Please read the FAQ.\"\n"
                        + "  4. refund_ticket(ticket=B-2026-0042)\n"
                        + "  5. ticket_info(ticket=B-2026-0042)\n"
                        + "mode replay, model claude-haiku-5-5, catalog " + CATALOG.fingerprint().shortSha()
                        + ", tokens 5120 in / 41 out, approved file tool-choice/ClubTest.sick.approved.json");
    }

    @Test
    void four_out_of_five_has_a_wilson_lower_bound_of_0_38() {
        assertThatThrownBy(() -> assertThatChoices(REFUND, REFUND, REFUND, REFUND, NONE).calls("refund_ticket").atLeast(5))
                .hasMessageContaining("actual  : 4 out of 5 (Wilson 95%: 0.38 – 0.96)");
    }

    @Test
    void calls_one_of_accepts_any_listed_tool() {
        assertThatChoices(REFUND, INFO, NONE).callsOneOf("refund_ticket", "ticket_info").atLeast(2);
        assertThatThrownBy(() -> assertThatChoices(REFUND, INFO, NONE).callsOneOf("ticket_info").atLeast(2))
                .hasMessageContaining("expected: one of [ticket_info], at least 2 out of 3");
    }

    @Test
    void calls_no_tool_counts_text_answers() {
        assertThatChoices(NONE, NONE, REFUND).callsNoTool().atLeast(2);
        assertThatThrownBy(() -> assertThatChoices(NONE, REFUND, REFUND).callsNoTool().atLeast(2))
                .hasMessageContaining("actual  : 1 out of 3");
    }

    @Test
    void with_argument_needs_calls_first() {
        assertThatIllegalStateException().isThrownBy(() -> assertThatChoices(REFUND).callsNoTool().withArgument("a", 1))
                .withMessage("withArgument(…) needs calls(tool) first");
        assertThatIllegalStateException().isThrownBy(() -> assertThatChoices(REFUND).withArgument("a", 1))
                .withMessage("withArgument(…) needs calls(tool) first");
    }

    @Test
    void at_least_needs_an_expectation() {
        assertThatIllegalStateException().isThrownBy(() -> assertThatChoices(REFUND).atLeast(1))
                .withMessage("declare calls(…), callsOneOf(…) or callsNoTool() before atLeast(…)");
    }

    @Test
    void a_threshold_above_the_number_of_trials_is_impossible() {
        assertThatIllegalArgumentException().isThrownBy(() -> assertThatChoices(REFUND).calls("refund_ticket").atLeast(2))
                .withMessage("impossible threshold: at least 2 out of 1");
    }

    @Test
    void at_least_returns_the_assertion_for_chaining() {
        ToolChoiceAssert assertion = assertThatChoices(REFUND, REFUND);

        assertThat(assertion.calls("refund_ticket").atLeast(2)).isSameAs(assertion);
    }

    @Test
    void a_result_is_itself_an_assertj_provider() {
        ToolChoiceResult result = new ToolChoiceResult("c", "p", List.of(NONE, NONE), "record", "m", CATALOG.fingerprint(),
                Usage.UNKNOWN, Path.of("f.approved.json"));

        assertThat(result).callsNoTool().atLeast(2);
        assertThatThrownBy(() -> assertThat(result).calls("refund_ticket").atLeast(1))
                .hasMessageContaining("actual  : 0 out of 2");
    }

    @Test
    void the_result_context_line_names_the_mode_the_model_the_catalog_the_tokens_and_the_file() {
        ToolChoiceResult result = new ToolChoiceResult("c", "p", List.of(NONE), "record", "m", CATALOG.fingerprint(),
                new Usage(1, 2), Path.of("f.approved.json"));

        assertThat(result.context()).isEqualTo("mode record, model m, catalog " + CATALOG.fingerprint().shortSha()
                + ", tokens 1 in / 2 out, approved file f.approved.json");
    }
}
