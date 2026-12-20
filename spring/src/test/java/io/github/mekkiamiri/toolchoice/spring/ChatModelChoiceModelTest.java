package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import io.github.mekkiamiri.toolchoice.core.Usage;

class ChatModelChoiceModelTest {

    static final Catalog CATALOG = new Catalog(List.of(
            new ToolDescriptor("refund_ticket", "Refunds a ticket.",
                    "{\"type\":\"object\",\"properties\":{\"ticket\":{\"type\":\"string\"}}}"),
            new ToolDescriptor("match_schedule", "Shows the schedule.", "{\"type\":\"object\",\"properties\":{}}")));

    final List<Prompt> prompts = new ArrayList<>();

    ChatModel model(String defaultModel, Function<Prompt, ChatResponse> answer) {
        return new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                prompts.add(prompt);
                return answer.apply(prompt);
            }

            @Override
            public ChatOptions getOptions() {
                return ToolCallingChatOptions.builder().model(defaultModel).build();
            }
        };
    }

    ChatModel answering(AssistantMessage message) {
        return model("claude-haiku-5-5", prompt -> new ChatResponse(List.of(new Generation(message))));
    }

    static AssistantMessage toolCalls(AssistantMessage.ToolCall... calls) {
        return AssistantMessage.builder().toolCalls(List.of(calls)).build();
    }

    static List<ToolCallback> callbacks(Prompt prompt) {
        return ((ToolCallingChatOptions) prompt.getOptions()).getToolCallbacks();
    }

    @Test
    void the_tool_call_asked_by_the_model_is_the_choice_and_is_not_executed() {
        ChatModelChoiceModel model = new ChatModelChoiceModel(answering(toolCalls(
                new AssistantMessage.ToolCall("1", "function", "refund_ticket", "{\"ticket\":\"B-2026-0042\",\"seats\":2}"))),
                null);

        Choice choice = model.choose(CATALOG, "You are the ticket office assistant.", "I am sick.");

        assertThat(choice).isEqualTo(Choice.tool("refund_ticket", Map.of("ticket", "B-2026-0042", "seats", 2)));
        assertThat(prompts).hasSize(1);
    }

    @Test
    void the_first_of_several_tool_calls_is_the_choice_and_empty_arguments_are_allowed() {
        ChatModelChoiceModel model = new ChatModelChoiceModel(answering(toolCalls(
                new AssistantMessage.ToolCall("1", "function", "match_schedule", ""),
                new AssistantMessage.ToolCall("2", "function", "refund_ticket", "{}"))), null);

        assertThat(model.choose(CATALOG, "", "When?")).isEqualTo(Choice.tool("match_schedule", Map.of()));
    }

    @Test
    void null_arguments_read_as_no_argument() {
        ChatModelChoiceModel model = new ChatModelChoiceModel(answering(toolCalls(
                new AssistantMessage.ToolCall("1", "function", "match_schedule", null))), null);

        assertThat(model.choose(CATALOG, "", "When?")).isEqualTo(Choice.tool("match_schedule", Map.of()));
    }

    @Test
    void an_answer_without_tool_call_is_kept_as_text() {
        ChatModelChoiceModel model = new ChatModelChoiceModel(answering(
                AssistantMessage.builder().content("I cannot refund.").build()), null);

        assertThat(model.choose(CATALOG, "", "I am sick.")).isEqualTo(Choice.none("I cannot refund."));
    }

    @Test
    void the_model_receives_the_system_prompt_the_user_prompt_and_one_guarded_callback_per_tool() {
        new ChatModelChoiceModel(answering(AssistantMessage.builder().content("ok").build()), null)
                .choose(CATALOG, "You are the ticket office assistant.", "I am sick.");

        Prompt prompt = prompts.getFirst();
        assertThat(prompt.getInstructions()).extracting(m -> m.getMessageType())
                .containsExactly(MessageType.SYSTEM, MessageType.USER);
        assertThat(prompt.getInstructions().getFirst().getText()).isEqualTo("You are the ticket office assistant.");
        assertThat(prompt.getInstructions().getLast().getText()).isEqualTo("I am sick.");
        assertThat(callbacks(prompt)).allMatch(GuardedToolCallback.class::isInstance)
                .extracting(callback -> callback.getToolDefinition().name())
                .containsExactlyInAnyOrder("refund_ticket", "match_schedule");
    }

    @Test
    void a_blank_system_prompt_is_not_sent() {
        new ChatModelChoiceModel(answering(AssistantMessage.builder().content("ok").build()), null)
                .choose(CATALOG, " ", "I am sick.");

        assertThat(prompts.getFirst().getInstructions()).extracting(m -> m.getMessageType())
                .containsExactly(MessageType.USER);
    }

    @Test
    void the_configured_model_overrides_the_options_and_is_the_model_id() {
        ChatModelChoiceModel model = new ChatModelChoiceModel(answering(AssistantMessage.builder().content("ok").build()),
                "claude-sonnet-5-5");

        model.choose(CATALOG, "", "I am sick.");

        assertThat(prompts.getFirst().getOptions().getModel()).isEqualTo("claude-sonnet-5-5");
        assertThat(model.modelId()).isEqualTo("claude-sonnet-5-5");
    }

    @Test
    void without_configured_model_the_id_comes_from_the_default_options() {
        assertThat(new ChatModelChoiceModel(answering(AssistantMessage.builder().content("ok").build()), null).modelId())
                .isEqualTo("claude-haiku-5-5");
        assertThat(new ChatModelChoiceModel(answering(AssistantMessage.builder().content("ok").build()), " ").modelId())
                .isEqualTo("claude-haiku-5-5");
        assertThat(new ChatModelChoiceModel(model(null, p -> null), null).modelId()).isEqualTo("unknown-model");
        ChatModel noOptions = prompt -> null;
        assertThat(new ChatModelChoiceModel(noOptions, null).modelId()).isEqualTo("unknown-model");
    }

    @Test
    void the_token_usage_of_the_last_call_is_reported() {
        ChatModelChoiceModel model = new ChatModelChoiceModel(model("m", prompt -> new ChatResponse(
                List.of(new Generation(AssistantMessage.builder().content("ok").build())),
                ChatResponseMetadata.builder().usage(new DefaultUsage(5120, 41)).build())), null);

        assertThat(model.lastUsage()).isEqualTo(Usage.UNKNOWN);
        model.choose(CATALOG, "", "I am sick.");

        assertThat(model.lastUsage()).isEqualTo(new Usage(5120, 41));
    }

    @Test
    void missing_token_counts_count_as_zero() {
        assertThat(ChatModelChoiceModel.tokens(null)).isZero();
        assertThat(ChatModelChoiceModel.tokens(7)).isEqualTo(7);
    }

    @Test
    void a_model_that_executes_a_tool_fails_and_names_the_tool_even_if_the_choice_was_right() {
        ChatModel executing = model("m", prompt -> {
            ToolCallback refund = callbacks(prompt).stream()
                    .filter(callback -> callback.getToolDefinition().name().equals("refund_ticket")).findFirst().orElseThrow();
            try {
                refund.call("{\"ticket\":\"B-1\"}");
            } catch (IllegalStateException swallowed) {
                prompts.add(prompt);
            }
            return new ChatResponse(List.of(new Generation(toolCalls(
                    new AssistantMessage.ToolCall("1", "function", "refund_ticket", "{}")))));
        });

        assertThatThrownBy(() -> new ChatModelChoiceModel(executing, null).choose(CATALOG, "", "I am sick."))
                .isInstanceOf(AssertionError.class)
                .hasMessage("tool 'refund_ticket' was executed: a tool choice test never executes a tool");
    }

    @Test
    void an_execution_that_escapes_as_an_exception_fails_the_same_way() {
        ChatModel executing = model("m", prompt -> {
            callbacks(prompt).getFirst().call("{}");
            return null;
        });

        assertThatThrownBy(() -> new ChatModelChoiceModel(executing, null).choose(CATALOG, "", "I am sick."))
                .isInstanceOf(AssertionError.class)
                .hasMessageStartingWith("tool '").hasMessageEndingWith("' was executed: a tool choice test never executes a tool")
                .hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void a_model_failure_without_execution_is_left_as_is() {
        ChatModel failing = model("m", prompt -> {
            throw new IllegalArgumentException("rate limited");
        });

        assertThatThrownBy(() -> new ChatModelChoiceModel(failing, null).choose(CATALOG, "", "I am sick."))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("rate limited");
    }
}
