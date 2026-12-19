package io.github.mekkiamiri.toolchoice.springai.club;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import io.modelcontextprotocol.modern.McpSchema;
import io.modelcontextprotocol.modern.server.McpSyncResponse;
import io.modelcontextprotocol.modern.server.feature.McpSyncPrompt;
import io.modelcontextprotocol.modern.server.feature.McpSyncTool;

@SpringBootApplication(proxyBeanMethods = false)
public class ClubMcpServer {

    public static final String SYSTEM = "You are the ticket office assistant of a football club. "
            + "Use a tool when one fits the supporter's request.";
    public static final String REFUND = "Refunds a ticket when the supporter cannot attend the match. "
            + "Takes the ticket number as written by the supporter; no need to look the ticket up first.";
    public static final String MODEL = "claude-haiku-5-5";

    public static final AtomicInteger EXECUTIONS = new AtomicInteger();

    @Bean
    List<McpSyncTool> clubTools(@Value("${club.refund-description:" + REFUND + "}") String refund) {
        return List.of(
                tool("refund_ticket", refund, "ticket", "Ticket number, for example B-2026-0042.", false),
                tool("ticket_info", "Shows the seat, the gate and the match of a ticket.", "ticket",
                        "Ticket number, for example B-2026-0042.", true),
                tool("match_schedule", "Gives the date and kick-off time of the next home matches.", "team",
                        "Opponent team, optional.", true));
    }

    @Bean
    List<McpSyncPrompt> clubPrompts() {
        return List.of(McpSyncPrompt.of(McpSchema.Prompt.builder("refund_request")
                .description("Asks the supporter for the ticket number before a refund.")
                .arguments(List.of(McpSchema.PromptArgument.builder("ticket").description("Ticket number, if known.")
                        .required(false).build()))
                .build(), (context, request) -> McpSyncResponse.result(McpSchema.GetPromptResult.builder(List.of()).build())));
    }

    static McpSyncTool tool(String name, String description, String field, String fieldDescription, boolean readOnly) {
        Map<String, Object> property = new LinkedHashMap<>();
        property.put("type", "string");
        property.put("description", fieldDescription);
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put(field, property);
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", "team".equals(field) ? List.of() : List.of(field));
        McpSchema.ToolAnnotations annotations = McpSchema.ToolAnnotations.builder().readOnlyHint(readOnly)
                .destructiveHint(!readOnly).idempotentHint(readOnly).openWorldHint(false).build();
        return McpSyncTool.of(McpSchema.Tool.builder(name, schema).description(description).annotations(annotations).build(),
                (context, request) -> {
                    EXECUTIONS.incrementAndGet();
                    return McpSyncResponse.result(McpSchema.CallToolResult.builder()
                            .addContent(McpSchema.TextContent.builder("done").build()).build());
                });
    }
}
