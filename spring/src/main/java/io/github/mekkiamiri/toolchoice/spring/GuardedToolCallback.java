package io.github.mekkiamiri.toolchoice.spring;

import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;

import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;

public final class GuardedToolCallback implements ToolCallback {

    private final ToolDefinition definition;
    private final AtomicBoolean executed = new AtomicBoolean();

    public GuardedToolCallback(ToolDescriptor tool) {
        this.definition = DefaultToolDefinition.builder().name(tool.name()).description(tool.description())
                .inputSchema(tool.inputSchema()).build();
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return definition;
    }

    @Override
    public String call(String toolInput) {
        executed.set(true);
        throw new IllegalStateException(message());
    }

    public boolean executed() {
        return executed.get();
    }

    String message() {
        return "tool '" + definition.name() + "' was executed: a tool choice test never executes a tool";
    }
}
