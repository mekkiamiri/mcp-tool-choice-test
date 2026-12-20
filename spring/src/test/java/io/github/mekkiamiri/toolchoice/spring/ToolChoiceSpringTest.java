package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@SpringBootTest(classes = ToolChoiceSpringTest.Application.class,
        properties = {"toolchoice.mode=record", "toolchoice.ci=false", "toolchoice.trials=3",
                "toolchoice.dir=target/tool-choice-spring-test"})
@AutoConfigureToolChoice
class ToolChoiceSpringTest {

    static class Refunds {

        @Tool(name = "refund_ticket", description = "Refunds a ticket.")
        String refund(String ticket) {
            return ticket;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Application {

        @Bean
        ToolCallback refund() {
            return ToolCallbacks.from(new Refunds())[0];
        }

        @Bean
        ChatModel chatModel() {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    return new ChatResponse(List.of(new Generation(AssistantMessage.builder().toolCalls(List.of(
                            new AssistantMessage.ToolCall("1", "function", "refund_ticket", "{\"ticket\":\"B-2026-0042\"}")))
                            .build())));
                }

                @Override
                public ChatOptions getOptions() {
                    return ToolCallingChatOptions.builder().model("scripted-model").build();
                }
            };
        }
    }

    @Autowired
    ToolChoiceTester toolChoice;

    @Test
    void a_plain_assertj_assertion_runs_the_request() {
        assertThat(toolChoice.prompt("I am sick. My ticket is B-2026-0042.").trials(2))
                .calls("refund_ticket").withArgument("ticket", "B-2026-0042").atLeast(2);
    }

    @Test
    void the_listener_names_the_case_after_the_test_class_and_method() {
        assertThatThrownBy(() -> assertThat(toolChoice.prompt("Hello!")).callsNoTool().atLeast(1))
                .hasMessageContaining("for case 'ToolChoiceSpringTest.the_listener_names_the_case_after_the_test_class_and_method #1'")
                .hasMessageContaining("mode record, model scripted-model")
                .hasMessageContaining("approved file target/tool-choice-spring-test/"
                        + "ToolChoiceSpringTest.the_listener_names_the_case_after_the_test_class_and_method.approved.json");
    }
}
