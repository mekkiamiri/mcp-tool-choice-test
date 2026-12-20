package io.github.mekkiamiri.toolchoice.spring.slice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.server.servlet.ServletWebServerFactory;
import org.springframework.context.ApplicationContext;

import io.github.mekkiamiri.toolchoice.core.ToolSource;
import io.github.mekkiamiri.toolchoice.spring.McpToolChoiceTest;
import io.github.mekkiamiri.toolchoice.spring.ToolChoiceProperties;
import io.github.mekkiamiri.toolchoice.spring.ToolChoiceTester;

@McpToolChoiceTest(properties = {"spring.ai.mcp.server.protocol=MODERN", "toolchoice.mode=record", "toolchoice.ci=false",
        "toolchoice.dir=target/slice-test"})
class McpToolChoiceTestSliceTest {

    @Autowired
    ApplicationContext context;

    @Autowired
    ToolSource tools;

    @Autowired
    ToolChoiceTester toolChoice;

    @Autowired
    ToolChoiceProperties properties;

    @Test
    void the_slice_loads_the_tool_components_and_the_tool_beans_of_the_application() {
        assertThat(context.getBeansOfType(RefundTools.class)).hasSize(1);
        assertThat(context.getBeansOfType(ScheduleTools.class)).hasSize(1);
        assertThat(context.getBeansOfType(ProvidedTools.class)).hasSize(1);
        assertThat(tools.catalog().names()).containsExactly("faq", "free_seats", "refund_ticket");
    }

    @Test
    void the_slice_leaves_out_other_components_and_the_web_server() {
        assertThat(context.getBeansOfType(BillingService.class)).isEmpty();
        assertThat(context.getBeanNamesForType(ServletWebServerFactory.class)).isEmpty();
    }

    @Test
    void the_properties_attribute_reaches_the_tool_choice_properties() {
        assertThat(properties.recording()).isTrue();
    }

    @Test
    void record_without_a_chat_model_explains_how_to_add_one() {
        assertThatThrownBy(() -> toolChoice.prompt("I am sick.").result()).hasMessageStartingWith("record needs a model");
    }
}
