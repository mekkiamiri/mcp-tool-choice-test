package io.github.mekkiamiri.toolchoice.springai;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.mcp.modern.client.McpModernConnectionInfo;
import org.springframework.ai.mcp.modern.client.McpModernToolNamePrefixGenerator;
import org.springframework.ai.mcp.modern.client.SyncModernMcpConnection;
import org.springframework.ai.mcp.modern.client.SyncModernMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ChoiceEngine;
import io.github.mekkiamiri.toolchoice.core.Json;
import io.github.mekkiamiri.toolchoice.core.Usage;
import io.github.mekkiamiri.toolchoice.mcp.WitnessServer;
import io.modelcontextprotocol.modern.McpSchema;
import io.modelcontextprotocol.modern.client.McpClient;
import io.modelcontextprotocol.modern.client.McpSyncClient;
import io.modelcontextprotocol.modern.client.transport.HttpClientMcpTransport;
import tools.jackson.databind.JsonNode;

public final class SpringAiChoiceEngine implements ChoiceEngine, AutoCloseable {

    private static final McpModernConnectionInfo CONNECTION = new McpModernConnectionInfo("witness",
            McpSchema.Implementation.builder("mcp-tool-choice-test", "0.1.0").build());

    private final ChatModel chatModel;
    private final String modelId;
    private WitnessServer witness;
    private List<ToolCallback> callbacks;
    private long closedWitnessAttempts;
    private Usage lastUsage = Usage.UNKNOWN;

    public SpringAiChoiceEngine(ChatModel chatModel) {
        this(chatModel, defaultModel(chatModel));
    }

    public SpringAiChoiceEngine(ChatModel chatModel, String modelId) {
        this.chatModel = chatModel;
        this.modelId = modelId;
    }

    @Override
    public synchronized Choice choose(Catalog catalog, String systemPrompt, String userPrompt) {
        ChatClient.ChatClientRequestSpec request = ChatClient.create(chatModel).prompt()
                .advisors(ToolCallingAdvisor.builder().toolExecutionEligibilityChecker(response -> false).build())
                .toolCallbacks(callbacks(catalog)).user(userPrompt);
        if (!systemPrompt.isBlank()) {
            request = request.system(systemPrompt);
        }
        ChatResponse response = request.call().chatResponse();
        org.springframework.ai.chat.metadata.Usage usage = response.getMetadata().getUsage();
        lastUsage = new Usage(tokens(usage.getPromptTokens()), tokens(usage.getCompletionTokens()));
        AssistantMessage message = response.getResult().getOutput();
        if (message.getToolCalls().isEmpty()) {
            return Choice.none(message.getText());
        }
        AssistantMessage.ToolCall call = message.getToolCalls().getFirst();
        Map<String, Object> arguments = new LinkedHashMap<>();
        if (call.arguments() != null && !call.arguments().isBlank()) {
            for (Map.Entry<String, JsonNode> field : Json.MAPPER.readTree(call.arguments()).properties()) {
                arguments.put(field.getKey(), Json.MAPPER.treeToValue(field.getValue(), Object.class));
            }
        }
        return Choice.tool(mcpName(call.name(), catalog.names()), arguments);
    }

    @Override
    public String modelId() {
        return modelId;
    }

    @Override
    public synchronized Usage lastUsage() {
        return lastUsage;
    }

    @Override
    public synchronized long executionAttempts() {
        return closedWitnessAttempts + (witness == null ? 0 : witness.toolCalls());
    }

    @Override
    public synchronized void close() {
        if (witness != null) {
            closedWitnessAttempts += witness.toolCalls();
            witness.close();
            witness = null;
        }
    }

    static long tokens(Integer count) {
        return count == null ? 0 : count;
    }

    static String mcpName(String called, List<String> mcpNames) {
        return mcpNames.stream().filter(called::endsWith).max(Comparator.comparingInt(String::length)).orElse(called);
    }

    private List<ToolCallback> callbacks(Catalog catalog) {
        if (witness == null || !witness.catalog().equals(catalog)) {
            close();
            witness = WitnessServer.serve(catalog);
            McpSyncClient client = McpClient.sync(HttpClientMcpTransport.builder(witness.url()).build()).build();
            callbacks = List.of(SyncModernMcpToolCallbackProvider.builder()
                    .connection(SyncModernMcpConnection.shared(CONNECTION, client))
                    .toolNamePrefixGenerator(McpModernToolNamePrefixGenerator.noPrefix()).build().getToolCallbacks());
        }
        return callbacks;
    }

    private static String defaultModel(ChatModel chatModel) {
        ChatOptions options = chatModel.getOptions();
        return options == null || options.getModel() == null ? "unknown-model" : options.getModel();
    }
}
