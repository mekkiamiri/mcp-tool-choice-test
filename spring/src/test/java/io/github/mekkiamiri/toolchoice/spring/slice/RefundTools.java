package io.github.mekkiamiri.toolchoice.spring.slice;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
public class RefundTools {

    @McpTool(name = "refund_ticket", description = "Refunds a ticket.")
    public String refund(@McpToolParam(description = "Ticket number.") String ticket) {
        return ticket;
    }
}
