package io.github.mekkiamiri.toolchoice.springai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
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

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ChoiceEngineProvider;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import io.github.mekkiamiri.toolchoice.core.Usage;

class SpringAiChoiceEngineTest {

    static final Catalog CATALOG = new Catalog(List.of(
            new ToolDescriptor("refund_ticket", "Refunds a ticket.",
                    "{\"type\":\"object\",\"properties\":{\"ticket\":{\"type\":\"string\"}}}"),
            new ToolDescriptor("match_schedule", "Shows the schedule.", "{\"type\":\"object\",\"properties\":{}}")));
    static final Catalog OTHER = new Catalog(List.of(new ToolDescriptor("faq", "FAQ.", "{\"type\":\"object\"}")));

    final List<Prompt> prompts = new ArrayList<>();
    SpringAiChoiceEngine engine;

    @AfterEach
    void close() {
        if (engine != null) {
            engine.close();
        }
    }

    ChatModel model(ChatResponse response, String defaultModel) {
        return new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                prompts.add(prompt);
                return response;
            }

            @Override
            public ChatOptions getOptions() {
                return ToolCallingChatOptions.builder().model(defaultModel).build();
            }
        };
    }

    SpringAiChoiceEngine engine(AssistantMessage message) {
        engine = new SpringAiChoiceEngine(model(new ChatResponse(List.of(new Generation(message))), "claude-haiku-5-5"));
        return engine;
    }

    @Test
    void the_tool_call_asked_by_the_model_is_read_without_being_executed() {
        Choice choice = engine(AssistantMessage.builder().toolCalls(List.of(new AssistantMessage.ToolCall("1", "function",
                "refund_ticket", "{\"ticket\":\"B-2026-0042\"}"))).build())
                .choose(CATALOG, "You are the ticketing assistant.", "I am sick.");

        assertThat(choice).isEqualTo(Choice.tool("refund_ticket", Map.of("ticket", "B-2026-0042")));
        assertThat(engine.executionAttempts()).isZero();
        assertThat(prompts).hasSize(1);
    }

    @Test
    void the_first_of_several_tool_calls_is_the_choice() {
        Choice choice = engine(AssistantMessage.builder().toolCalls(List.of(
                new AssistantMessage.ToolCall("1", "function", "match_schedule", ""),
                new AssistantMessage.ToolCall("2", "function", "refund_ticket", "{}"))).build())
                .choose(CATALOG, "", "When?");

        assertThat(choice).isEqualTo(Choice.tool("match_schedule", Map.of()));
    }

    @Test
    void the_model_receives_the_system_prompt_the_user_prompt_and_the_catalog_tools() {
        engine(AssistantMessage.builder().content("Hello.").build()).choose(CATALOG, "You are the ticketing assistant.",
                "I am sick.");

        Prompt prompt = prompts.getFirst();
        assertThat(prompt.getInstructions()).extracting(m -> m.getMessageType())
                .containsExactly(MessageType.SYSTEM, MessageType.USER);
        assertThat(prompt.getInstructions().getFirst().getText()).isEqualTo("You are the ticketing assistant.");
        assertThat(prompt.getInstructions().getLast().getText()).isEqualTo("I am sick.");
        assertThat(((ToolCallingChatOptions) prompt.getOptions()).getToolCallbacks())
                .extracting(callback -> callback.getToolDefinition().description())
                .containsExactlyInAnyOrder("Refunds a ticket.", "Shows the schedule.");
    }

    @Test
    void without_system_prompt_only_the_user_prompt_is_sent() {
        engine(AssistantMessage.builder().content("ok").build()).choose(CATALOG, " ", "I am sick.");

        assertThat(prompts.getFirst().getInstructions()).extracting(m -> m.getMessageType())
                .containsExactly(MessageType.USER);
    }

    @Test
    void without_tool_call_the_answer_is_quoted() {
        Choice choice = engine(AssistantMessage.builder().content("I cannot refund.").build())
                .choose(CATALOG, "", "I am sick.");

        assertThat(choice).isEqualTo(Choice.none("I cannot refund."));
    }

    @Test
    void a_new_catalog_is_served_by_a_new_witness() {
        engine(AssistantMessage.builder().content("ok").build());
        engine.choose(CATALOG, "", "a");
        engine.choose(CATALOG, "", "b");
        engine.choose(OTHER, "", "c");

        assertThat(((ToolCallingChatOptions) prompts.getLast().getOptions()).getToolCallbacks())
                .extracting(callback -> callback.getToolDefinition().name()).containsExactly("faq");
        assertThat(((ToolCallingChatOptions) prompts.get(1).getOptions()).getToolCallbacks()).hasSize(2);
    }

    @Test
    void a_tool_executed_through_the_callbacks_is_refused_by_the_witness_and_counted() {
        engine(AssistantMessage.builder().content("ok").build()).choose(CATALOG, "", "I am sick.");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ((ToolCallingChatOptions) prompts.getFirst()
                .getOptions()).getToolCallbacks().getFirst().call("{}")).hasMessageContaining("execution refused");

        assertThat(engine.executionAttempts()).isEqualTo(1);
        engine.choose(OTHER, "", "again");
        assertThat(engine.executionAttempts()).isEqualTo(1);
        engine.close();
        assertThat(engine.executionAttempts()).isEqualTo(1);
    }

    @Test
    void a_name_prefixed_by_spring_ai_maps_back_to_the_mcp_name() {
        assertThat(SpringAiChoiceEngine.mcpName("club_refund_ticket", List.of("match_schedule", "refund_ticket")))
                .isEqualTo("refund_ticket");
        assertThat(SpringAiChoiceEngine.mcpName("x_ticket", List.of("ticket", "x_ticket"))).isEqualTo("x_ticket");
        assertThat(SpringAiChoiceEngine.mcpName("unknown", List.of("match_schedule"))).isEqualTo("unknown");
    }

    @Test
    void the_token_usage_of_the_last_call_is_reported() {
        ChatResponse response = new ChatResponse(List.of(new Generation(AssistantMessage.builder().content("ok").build())),
                ChatResponseMetadata.builder().usage(new DefaultUsage(5120, 41)).build());
        engine = new SpringAiChoiceEngine(model(response, "m"));

        assertThat(engine.lastUsage()).isEqualTo(Usage.UNKNOWN);
        engine.choose(CATALOG, "", "I am sick.");

        assertThat(engine.lastUsage()).isEqualTo(new Usage(5120, 41));
    }

    @Test
    void missing_token_counts_count_as_zero() {
        assertThat(SpringAiChoiceEngine.tokens(null)).isZero();
        assertThat(SpringAiChoiceEngine.tokens(7)).isEqualTo(7);
    }

    @Test
    void the_model_id_comes_from_the_default_options_or_from_the_caller() {
        ChatResponse response = new ChatResponse(List.of(new Generation(AssistantMessage.builder().content("ok").build())));

        assertThat(new SpringAiChoiceEngine(model(response, "claude-haiku-5-5")).modelId()).isEqualTo("claude-haiku-5-5");
        assertThat(new SpringAiChoiceEngine(model(response, null)).modelId()).isEqualTo("unknown-model");
        assertThat(new SpringAiChoiceEngine(model(response, "x"), "pinned").modelId()).isEqualTo("pinned");
    }

    @Test
    void the_provider_adapts_a_spring_ai_chat_model_found_by_the_service_loader() {
        ChatModel chatModel = model(new ChatResponse(List.of()), "claude-haiku-5-5");

        assertThat(new SpringAiChoiceEngineProvider().supports(chatModel)).isTrue();
        assertThat(new SpringAiChoiceEngineProvider().supports("text")).isFalse();
        assertThat(ChoiceEngineProvider.adapt(chatModel)).isInstanceOf(SpringAiChoiceEngine.class)
                .extracting(e -> e.modelId()).isEqualTo("claude-haiku-5-5");
    }
}
