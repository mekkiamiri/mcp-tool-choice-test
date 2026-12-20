package io.github.mekkiamiri.toolchoice.spring.slice;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

import io.github.mekkiamiri.toolchoice.core.ToolSource;
import io.github.mekkiamiri.toolchoice.spring.McpToolChoiceTest;

@McpToolChoiceTest(tools = RefundTools.class, properties = "spring.ai.mcp.server.protocol=MODERN")
class McpToolChoiceTestToolsAttributeTest {

    @Autowired
    ApplicationContext context;

    @Autowired
    ToolSource tools;

    @Test
    void the_tools_attribute_limits_the_components_to_the_listed_classes() {
        assertThat(context.getBeansOfType(RefundTools.class)).hasSize(1);
        assertThat(context.getBeansOfType(ScheduleTools.class)).isEmpty();
        assertThat(context.getBeansOfType(ProvidedTools.class)).isEmpty();
        assertThat(tools.catalog().names()).containsExactly("faq", "refund_ticket");
    }
}
