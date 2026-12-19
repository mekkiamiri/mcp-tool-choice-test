package io.github.mekkiamiri.toolchoice.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

public record Choice(String tool, Map<String, Object> arguments, String text) {

    private static final int QUOTE_LENGTH = 160;

    public Choice {
        arguments = arguments == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(arguments));
        text = text == null ? "" : text;
    }

    public static Choice tool(String tool, Map<String, Object> arguments) {
        if (tool == null || tool.isBlank()) {
            throw new IllegalArgumentException("a tool choice needs a tool name");
        }
        return new Choice(tool, arguments, "");
    }

    public static Choice none(String text) {
        return new Choice(null, Map.of(), text);
    }

    public boolean isNoTool() {
        return tool == null;
    }

    @Override
    public String toString() {
        if (isNoTool()) {
            String line = text.replace('\n', ' ');
            String quote = line.length() > QUOTE_LENGTH ? line.substring(0, QUOTE_LENGTH) + "…" : line;
            return "no tool: \"" + quote + "\"";
        }
        return call(tool, arguments);
    }

    static String call(String tool, Map<String, Object> arguments) {
        return tool + arguments.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining(", ", "(", ")"));
    }
}
