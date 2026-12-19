package io.github.mekkiamiri.toolchoice.core;

public record ToolDescriptor(String name, String description, String inputSchema) {

    public ToolDescriptor {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("a tool needs a name");
        }
        description = description == null ? "" : description;
        String schema = inputSchema == null || inputSchema.isBlank() ? "{}" : inputSchema;
        if (!Json.isValid(schema)) {
            throw new IllegalArgumentException("invalid input schema for tool '" + name + "': " + schema);
        }
        inputSchema = Json.canonical(schema);
    }
}
