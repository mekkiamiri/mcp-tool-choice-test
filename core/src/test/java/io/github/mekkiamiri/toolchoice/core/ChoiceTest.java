package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class ChoiceTest {

    @Test
    void a_tool_choice_shows_the_tool_and_its_arguments_in_order() {
        Map<String, Object> arguments = new LinkedHashMap<>();
        arguments.put("ticket", "B-2026-0042");
        arguments.put("reason", "sick");

        Choice choice = Choice.tool("refund_ticket", arguments);

        assertThat(choice.isNoTool()).isFalse();
        assertThat(choice.text()).isEmpty();
        assertThat(choice).hasToString("refund_ticket(ticket=B-2026-0042, reason=sick)");
    }

    @Test
    void a_tool_choice_without_arguments_shows_empty_parentheses() {
        assertThat(Choice.tool("faq", null)).hasToString("faq()");
        assertThat(Choice.tool("faq", null).arguments()).isEmpty();
    }

    @Test
    void a_no_tool_choice_quotes_the_answer_on_one_line() {
        Choice choice = Choice.none("Hello!\nHow can I help?");

        assertThat(choice.isNoTool()).isTrue();
        assertThat(choice.tool()).isNull();
        assertThat(choice).hasToString("no tool: \"Hello! How can I help?\"");
        assertThat(Choice.none(null).text()).isEmpty();
    }

    @Test
    void a_long_answer_is_cut_at_160_characters() {
        assertThat(Choice.none("a".repeat(161))).hasToString("no tool: \"" + "a".repeat(160) + "…\"");
        assertThat(Choice.none("a".repeat(160))).hasToString("no tool: \"" + "a".repeat(160) + "\"");
    }

    @Test
    void the_arguments_are_copied_and_immutable() {
        Map<String, Object> arguments = new HashMap<>(Map.of("k", "v"));
        Choice choice = Choice.tool("t", arguments);
        arguments.put("other", "x");

        assertThat(choice.arguments()).containsOnlyKeys("k").isUnmodifiable();
    }

    @Test
    void a_tool_choice_needs_a_tool_name() {
        assertThatIllegalArgumentException().isThrownBy(() -> Choice.tool(" ", Map.of()))
                .withMessage("a tool choice needs a tool name");
    }
}
