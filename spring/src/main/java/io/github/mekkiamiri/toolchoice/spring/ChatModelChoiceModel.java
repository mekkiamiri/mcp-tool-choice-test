package io.github.mekkiamiri.toolchoice.spring;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ChoiceModel;
import io.github.mekkiamiri.toolchoice.core.Json;
import io.github.mekkiamiri.toolchoice.core.Usage;
import tools.jackson.databind.JsonNode;

public final class ChatModelChoiceModel implements ChoiceModel {

    static final String UNKNOWN_MODEL = "unknown-model";

    private final ChatModel chatModel;
    private final String model;
    private Usage lastUsage = Usage.UNKNOWN;

    public ChatModelChoiceModel(ChatModel chatModel, String model) {
        this.chatModel = chatModel;
        this.model = model == null || model.isBlank() ? null : model;
    }

    @Override
    public synchronized Choice choose(Catalog catalog, String system, String user) {
        List<GuardedToolCallback> guards = catalog.tools().stream().map(GuardedToolCallback::new).toList();
        ChatClient.ChatClientRequestSpec request = ChatClient.create(chatModel).prompt()
                .advisors(ToolCallingAdvisor.builder().toolExecutionEligibilityChecker(response -> false).build())
                .toolCallbacks(List.<ToolCallback>copyOf(guards)).user(user);
        if (!system.isBlank()) {
            request = request.system(system);
        }
        if (model != null) {
            request = request.options(ToolCallingChatOptions.builder().model(model));
        }
        ChatResponse response;
        try {
            response = request.call().chatResponse();
        } catch (RuntimeException e) {
            Optional<GuardedToolCallback> executed = executed(guards);
            if (executed.isPresent()) {
                throw new AssertionError(executed.get().message(), e);
            }
            throw e;
        }
        executed(guards).ifPresent(guard -> {
            throw new AssertionError(guard.message());
        });
        org.springframework.ai.chat.metadata.Usage usage = response.getMetadata().getUsage();
        lastUsage = new Usage(tokens(usage.getPromptTokens()), tokens(usage.getCompletionTokens()));
        AssistantMessage message = response.getResult().getOutput();
        if (message.getToolCalls().isEmpty()) {
            return Choice.none(message.getText());
        }
        AssistantMessage.ToolCall call = message.getToolCalls().getFirst();
        return Choice.tool(call.name(), arguments(call.arguments()));
    }

    @Override
    public String modelId() {
        if (model != null) {
            return model;
        }
        ChatOptions options = chatModel.getOptions();
        return options == null || options.getModel() == null ? UNKNOWN_MODEL : options.getModel();
    }

    @Override
    public synchronized Usage lastUsage() {
        return lastUsage;
    }

    static long tokens(Integer count) {
        return count == null ? 0 : count;
    }

    private static Optional<GuardedToolCallback> executed(List<GuardedToolCallback> guards) {
        return guards.stream().filter(GuardedToolCallback::executed).findFirst();
    }

    private static Map<String, Object> arguments(String json) {
        Map<String, Object> arguments = new LinkedHashMap<>();
        if (json != null && !json.isBlank()) {
            for (Map.Entry<String, JsonNode> field : Json.MAPPER.readTree(json).properties()) {
                arguments.put(field.getKey(), Json.MAPPER.treeToValue(field.getValue(), Object.class));
            }
        }
        return arguments;
    }
}
