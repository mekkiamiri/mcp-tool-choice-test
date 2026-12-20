package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;

class ExecutionDisabledSpikeTest {

    final AtomicInteger executions = new AtomicInteger();
    final List<Prompt> prompts = new ArrayList<>();

    final ChatModel scripted = new ChatModel() {
        @Override
        public ChatResponse call(Prompt prompt) {
            prompts.add(prompt);
            AssistantMessage message = prompts.size() == 1
                    ? AssistantMessage.builder().toolCalls(List.of(
                            new AssistantMessage.ToolCall("1", "function", "refund_ticket", "{\"ticket\":\"B-1\"}"))).build()
                    : AssistantMessage.builder().content("done").build();
            return new ChatResponse(List.of(new Generation(message)));
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder().model("scripted").build();
        }
    };

    final ToolCallback guarded = new ToolCallback() {
        @Override
        public ToolDefinition getToolDefinition() {
            return DefaultToolDefinition.builder().name("refund_ticket").description("Refunds.")
                    .inputSchema("{\"type\":\"object\"}").build();
        }

        @Override
        public String call(String toolInput) {
            executions.incrementAndGet();
            return "executed";
        }
    };

    @Test
    void the_chat_model_alone_never_executes_a_tool() {
        scripted.call(new Prompt("I am sick."));

        assertThat(executions).hasValue(0);
    }

    @Test
    void an_advisor_with_the_default_checker_executes_the_tool() {
        ChatClient.create(scripted).prompt().advisors(ToolCallingAdvisor.builder().build()).toolCallbacks(guarded).user("I am sick.").call().chatResponse();

        assertThat(executions).hasValue(1);
        assertThat(prompts).hasSize(2);
    }

    @Test
    void an_advisor_whose_eligibility_checker_says_no_leaves_the_tool_call_unexecuted() {
        ChatResponse response = ChatClient.create(scripted).prompt()
                .advisors(ToolCallingAdvisor.builder().toolExecutionEligibilityChecker(r -> false).build())
                .toolCallbacks(guarded).user("I am sick.").call().chatResponse();

        assertThat(executions).hasValue(0);
        assertThat(prompts).hasSize(1);
        assertThat(response.getResult().getOutput().getToolCalls()).extracting(AssistantMessage.ToolCall::name)
                .containsExactly("refund_ticket");
    }
}
