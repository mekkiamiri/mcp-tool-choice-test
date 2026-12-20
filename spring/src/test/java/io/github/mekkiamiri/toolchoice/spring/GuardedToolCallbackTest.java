package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import org.junit.jupiter.api.Test;

import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;

class GuardedToolCallbackTest {

    static final ToolDescriptor REFUND = new ToolDescriptor("refund_ticket", "Refunds a ticket.",
            "{\"type\":\"object\",\"properties\":{\"ticket\":{\"type\":\"string\"}}}");

    @Test
    void the_definition_is_the_mcp_definition() {
        GuardedToolCallback callback = new GuardedToolCallback(REFUND);

        assertThat(callback.getToolDefinition().name()).isEqualTo("refund_ticket");
        assertThat(callback.getToolDefinition().description()).isEqualTo("Refunds a ticket.");
        assertThat(callback.getToolDefinition().inputSchema()).isEqualTo(REFUND.inputSchema());
    }

    @Test
    void a_call_is_recorded_and_refused() {
        GuardedToolCallback callback = new GuardedToolCallback(REFUND);

        assertThat(callback.executed()).isFalse();
        assertThatIllegalStateException().isThrownBy(() -> callback.call("{\"ticket\":\"B-1\"}"))
                .withMessage("tool 'refund_ticket' was executed: a tool choice test never executes a tool");
        assertThat(callback.executed()).isTrue();
    }
}
