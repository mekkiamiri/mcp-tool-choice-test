package io.github.mekkiamiri.toolchoice.spring;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.ai.mcp.modern.McpModernToolUtils;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.ListableBeanFactory;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Json;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import io.github.mekkiamiri.toolchoice.core.ToolSource;
import io.modelcontextprotocol.modern.McpSchema;
import io.modelcontextprotocol.modern.server.feature.McpAsyncToolRepository;
import io.modelcontextprotocol.modern.server.feature.McpSyncToolRepository;
import io.modelcontextprotocol.modern.server.feature.ToolsPage;

public final class ContextToolSource implements ToolSource {

    static final int MAX_PAGES = 1000;

    private final ListableBeanFactory beans;

    public ContextToolSource(ListableBeanFactory beans) {
        this.beans = beans;
    }

    @Override
    public Catalog catalog() {
        Map<String, McpSchema.Tool> tools = new LinkedHashMap<>();
        Map<String, String> origins = new LinkedHashMap<>();
        Map<String, McpSyncToolRepository> sync = beans.getBeansOfType(McpSyncToolRepository.class);
        Map<String, McpAsyncToolRepository> async = beans.getBeansOfType(McpAsyncToolRepository.class);
        sync.forEach((name, repository) -> pages(name, cursor -> repository.list(null, cursor))
                .forEach(tool -> add(tools, origins, tool, name)));
        async.forEach((name, repository) -> pages(name, cursor -> repository.list(null, cursor).block())
                .forEach(tool -> add(tools, origins, tool, name)));
        if (sync.isEmpty() && async.isEmpty()) {
            beans.getBeansOfType(ToolCallback.class).forEach((name, callback) -> add(tools, origins, definition(callback), name));
            beans.getBeansOfType(ToolCallbackProvider.class).forEach((name, provider) -> {
                for (ToolCallback callback : provider.getToolCallbacks()) {
                    add(tools, origins, definition(callback), name);
                }
            });
        }
        if (tools.isEmpty()) {
            throw new IllegalStateException("no MCP tool in the application context: declare @McpTool methods, ToolCallback "
                    + "or ToolCallbackProvider beans, or List<McpSyncTool> beans with the MCP server starter");
        }
        return new Catalog(tools.values().stream().map(ContextToolSource::descriptor).toList());
    }

    static ToolDescriptor descriptor(McpSchema.Tool tool) {
        return new ToolDescriptor(tool.name(), tool.description(),
                Json.MAPPER.writeValueAsString(tool.inputSchema() == null ? Map.of() : tool.inputSchema()));
    }

    private static McpSchema.Tool definition(ToolCallback callback) {
        return McpModernToolUtils.toSyncTool(callback).definition();
    }

    private static void add(Map<String, McpSchema.Tool> tools, Map<String, String> origins, McpSchema.Tool tool,
            String bean) {
        String previous = origins.putIfAbsent(tool.name(), bean);
        if (previous != null) {
            throw new IllegalStateException("tool '" + tool.name() + "' is declared twice in the application context (beans '"
                    + previous + "' and '" + bean + "')");
        }
        tools.put(tool.name(), tool);
    }

    private static List<McpSchema.Tool> pages(String bean, Function<String, ToolsPage> list) {
        List<McpSchema.Tool> tools = new ArrayList<>();
        String cursor = null;
        for (int page = 0; page < MAX_PAGES; page++) {
            ToolsPage current;
            try {
                current = list.apply(cursor);
            } catch (RuntimeException e) {
                throw new IllegalStateException("cannot list the tools of repository bean '" + bean
                        + "' outside an MCP request: " + e.getMessage(), e);
            }
            tools.addAll(current.tools());
            cursor = current.nextCursor();
            if (cursor == null) {
                return tools;
            }
        }
        throw new IllegalStateException("repository bean '" + bean + "' returned more than " + MAX_PAGES + " pages of tools");
    }
}
