package io.github.mekkiamiri.toolchoice.contract;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.CatalogFingerprint;
import io.github.mekkiamiri.toolchoice.core.Json;
import io.github.mekkiamiri.toolchoice.mcp.McpCatalogReader;
import tools.jackson.core.JacksonException;
import tools.jackson.core.util.DefaultIndenter;
import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

public final class McpContract {

    private static final DefaultIndenter INDENTER = new DefaultIndenter("  ", "\n");
    private static final ObjectWriter WRITER = Json.MAPPER.writer().with(new DefaultPrettyPrinter()
            .withObjectIndenter(INDENTER).withArrayIndenter(INDENTER));

    private final ObjectNode json;

    private McpContract(ObjectNode json) {
        this.json = json;
    }

    public static McpContract read(URI endpoint) {
        McpCatalogReader reader = new McpCatalogReader(endpoint);
        ObjectNode json = Json.MAPPER.createObjectNode();
        for (Section section : Section.ALL) {
            reader.listIfServed(section.method(), section.field())
                    .ifPresent(items -> json.set(section.field(), Json.MAPPER.valueToTree(items)));
        }
        return canonical(json);
    }

    public static McpContract of(Map<String, ? extends List<?>> sections) {
        ObjectNode json = Json.MAPPER.createObjectNode();
        sections.forEach((field, items) -> json.set(field, withoutNulls(Json.MAPPER.valueToTree(items))));
        return parse(Json.MAPPER.writeValueAsString(json));
    }

    private static JsonNode withoutNulls(JsonNode node) {
        if (node.isObject()) {
            ObjectNode result = Json.MAPPER.createObjectNode();
            for (Map.Entry<String, JsonNode> field : node.properties()) {
                if (!field.getValue().isNull()) {
                    result.set(field.getKey(), withoutNulls(field.getValue()));
                }
            }
            return result;
        }
        if (node.isArray()) {
            ArrayNode result = Json.MAPPER.createArrayNode();
            node.forEach(element -> result.add(withoutNulls(element)));
            return result;
        }
        return node;
    }

    public static McpContract parse(String text) {
        JsonNode json;
        try {
            json = Json.MAPPER.readTree(text);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("invalid MCP contract JSON: " + e.getOriginalMessage(), e);
        }
        if (!json.isObject()) {
            throw new IllegalArgumentException("an MCP contract is a JSON object, got: " + text);
        }
        for (Map.Entry<String, JsonNode> field : json.properties()) {
            if (Section.ALL.stream().noneMatch(section -> section.field().equals(field.getKey()))) {
                throw new IllegalArgumentException("unknown section '" + field.getKey() + "' in MCP contract; known: "
                        + Section.ALL.stream().map(Section::field).collect(Collectors.joining(", ")));
            }
            if (!field.getValue().isArray()) {
                throw new IllegalArgumentException("section '" + field.getKey() + "' of an MCP contract must be an array");
            }
        }
        return canonical((ObjectNode) json);
    }

    private static McpContract canonical(ObjectNode json) {
        ObjectNode canonical = Json.MAPPER.createObjectNode();
        for (Section section : Section.ALL) {
            if (json.has(section.field())) {
                List<JsonNode> items = new ArrayList<>();
                json.get(section.field()).forEach(item -> items.add(Json.sorted(item)));
                items.sort(Comparator.comparing(item -> item.path(section.key()).asString("")));
                ArrayNode array = canonical.putArray(section.field());
                items.forEach(array::add);
            }
        }
        return new McpContract(canonical);
    }

    public Optional<List<JsonNode>> section(String field) {
        JsonNode items = json.get(field);
        if (items == null) {
            return Optional.empty();
        }
        List<JsonNode> list = new ArrayList<>();
        items.forEach(list::add);
        return Optional.of(List.copyOf(list));
    }

    public Catalog catalog() {
        return McpCatalogReader.catalog(section("tools").orElse(List.of()));
    }

    public CatalogFingerprint fingerprint() {
        return catalog().fingerprint();
    }

    public List<String> differencesFrom(McpContract approved) {
        return McpContractDiff.between(approved, this);
    }

    public String toJson() {
        return WRITER.writeValueAsString(json) + "\n";
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof McpContract contract && json.equals(contract.json);
    }

    @Override
    public int hashCode() {
        return json.hashCode();
    }

    @Override
    public String toString() {
        return toJson();
    }
}
