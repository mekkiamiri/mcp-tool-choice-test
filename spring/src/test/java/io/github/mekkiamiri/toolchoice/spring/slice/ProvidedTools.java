package io.github.mekkiamiri.toolchoice.spring.slice;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.stereotype.Component;

@Component
public class ProvidedTools implements ToolCallbackProvider {

    static class Seats {

        @Tool(name = "free_seats", description = "Counts the free seats.")
        String seats(String match) {
            return match;
        }
    }

    @Override
    public ToolCallback[] getToolCallbacks() {
        return MethodToolCallbackProvider.builder().toolObjects(new Seats()).build().getToolCallbacks();
    }
}
