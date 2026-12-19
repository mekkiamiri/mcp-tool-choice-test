package io.github.mekkiamiri.toolchoice.contract;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import io.github.mekkiamiri.toolchoice.core.Json;
import tools.jackson.databind.JsonNode;

public final class McpContractMarkdown {

    private McpContractMarkdown() {
    }

    public static String render(McpContract contract) {
        StringBuilder page = new StringBuilder("# MCP contract\n\nCatalog fingerprint: `")
                .append(contract.fingerprint().shortSha()).append("` (the one stored in tool-choice cassettes).\n");
        contract.section("tools").ifPresent(tools -> section(page, "Tools", tools, McpContractMarkdown::tool));
        contract.section("prompts").ifPresent(prompts -> section(page, "Prompts", prompts, McpContractMarkdown::prompt));
        contract.section("resources").ifPresent(resources -> table(page, "Resources", "URI", "uri", resources));
        contract.section("resourceTemplates")
                .ifPresent(templates -> table(page, "Resource templates", "URI template", "uriTemplate", templates));
        return page.toString();
    }

    public static void write(McpContract contract, Path file) {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, render(contract));
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write " + file, e);
        }
    }

    private interface Element {
        void render(StringBuilder page, JsonNode item);
    }

    private static void section(StringBuilder page, String title, List<JsonNode> items, Element element) {
        page.append("\n## ").append(title).append('\n');
        if (items.isEmpty()) {
            page.append("\nNone.\n");
        }
        for (JsonNode item : items) {
            page.append("\n### ").append(item.path("name").asString("")).append('\n');
            element.render(page, item);
        }
    }

    private static void tool(StringBuilder page, JsonNode tool) {
        if (tool.has("title")) {
            page.append("\nTitle: ").append(cell(tool.get("title"))).append('\n');
        }
        description(page, tool);
        if (tool.has("annotations")) {
            List<String> annotations = new ArrayList<>();
            for (Map.Entry<String, JsonNode> annotation : tool.get("annotations").properties()) {
                annotations.add("`" + annotation.getKey() + ": " + text(annotation.getValue()) + "`");
            }
            page.append("\nAnnotations: ").append(String.join(", ", annotations)).append('\n');
        }
        JsonNode properties = tool.path("inputSchema").path("properties");
        if (properties.isEmpty()) {
            page.append("\nNo parameters.\n");
        } else {
            Set<String> required = new TreeSet<>();
            tool.path("inputSchema").path("required").forEach(name -> required.add(name.asString()));
            page.append("\n| Parameter | Type | Required | Description |\n|---|---|---|---|\n");
            for (Map.Entry<String, JsonNode> property : properties.properties()) {
                page.append("| `").append(property.getKey()).append("` | ").append(cell(property.getValue().get("type")))
                        .append(" | ").append(required.contains(property.getKey()) ? "yes" : "no").append(" | ")
                        .append(cell(property.getValue().get("description"))).append(" |\n");
            }
        }
        if (tool.has("outputSchema")) {
            page.append("\nOutput schema:\n\n```json\n").append(Json.MAPPER.writeValueAsString(tool.get("outputSchema")))
                    .append("\n```\n");
        }
    }

    private static void prompt(StringBuilder page, JsonNode prompt) {
        description(page, prompt);
        JsonNode arguments = prompt.path("arguments");
        if (arguments.isEmpty()) {
            page.append("\nNo arguments.\n");
            return;
        }
        page.append("\n| Argument | Required | Description |\n|---|---|---|\n");
        for (JsonNode argument : arguments) {
            page.append("| `").append(argument.path("name").asString("")).append("` | ")
                    .append(argument.path("required").asBoolean(false) ? "yes" : "no").append(" | ")
                    .append(cell(argument.get("description"))).append(" |\n");
        }
    }

    private static void table(StringBuilder page, String title, String keyTitle, String key, List<JsonNode> items) {
        page.append("\n## ").append(title).append('\n');
        if (items.isEmpty()) {
            page.append("\nNone.\n");
            return;
        }
        page.append("\n| ").append(keyTitle).append(" | Name | MIME type | Description |\n|---|---|---|---|\n");
        for (JsonNode item : items) {
            page.append("| `").append(item.path(key).asString("")).append("` | ").append(cell(item.get("name")))
                    .append(" | ").append(cell(item.get("mimeType"))).append(" | ").append(cell(item.get("description")))
                    .append(" |\n");
        }
    }

    private static void description(StringBuilder page, JsonNode item) {
        String description = cell(item.get("description"));
        if (!description.isEmpty()) {
            page.append('\n').append(description).append('\n');
        }
    }

    private static String cell(JsonNode node) {
        return node == null ? "" : text(node).replace("|", "\\|").replace("\n", " ");
    }

    private static String text(JsonNode node) {
        return node.isString() ? node.asString() : Json.MAPPER.writeValueAsString(node);
    }
}
