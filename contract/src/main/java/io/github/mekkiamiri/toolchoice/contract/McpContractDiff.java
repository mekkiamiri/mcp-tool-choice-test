package io.github.mekkiamiri.toolchoice.contract;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

import io.github.mekkiamiri.toolchoice.core.Json;
import tools.jackson.databind.JsonNode;

final class McpContractDiff {

    private static final String ABSENT = "(absent)";
    private static final Map<String, String> LABELS = Map.of("inputSchema", "input schema", "outputSchema", "output schema");

    private McpContractDiff() {
    }

    static List<String> between(McpContract approved, McpContract current) {
        List<String> changes = new ArrayList<>();
        for (Section section : Section.ALL) {
            Optional<List<JsonNode>> before = approved.section(section.field());
            Optional<List<JsonNode>> now = current.section(section.field());
            Map<String, JsonNode> beforeItems = byKey(section, before.orElse(List.of()));
            Map<String, JsonNode> nowItems = byKey(section, now.orElse(List.of()));
            if (before.isPresent() != now.isPresent() && beforeItems.isEmpty() && nowItems.isEmpty()) {
                changes.add("section '" + section.field() + "' " + (now.isPresent() ? "added" : "removed"));
            }
            TreeSet<String> keys = new TreeSet<>(beforeItems.keySet());
            keys.addAll(nowItems.keySet());
            for (String key : keys) {
                String element = section.label() + " '" + key + "'";
                JsonNode was = beforeItems.get(key);
                JsonNode is = nowItems.get(key);
                if (was == null) {
                    changes.add(element + " added");
                } else if (is == null) {
                    changes.add(element + " removed");
                } else {
                    fields(element, was, is, changes);
                }
            }
        }
        return changes;
    }

    private static Map<String, JsonNode> byKey(Section section, List<JsonNode> items) {
        Map<String, JsonNode> byKey = new LinkedHashMap<>();
        items.forEach(item -> byKey.put(item.path(section.key()).asString(""), item));
        return byKey;
    }

    private static void fields(String element, JsonNode was, JsonNode is, List<String> changes) {
        TreeSet<String> names = new TreeSet<>(was.propertyNames());
        names.addAll(is.propertyNames());
        for (String name : names) {
            JsonNode before = was.get(name);
            JsonNode now = is.get(name);
            if (same(before, now)) {
                continue;
            }
            if ("annotations".equals(name)) {
                annotations(element, before, now, changes);
            } else if ("description".equals(name)) {
                changes.add(element + ": description changed\n  - " + text(before) + "\n  + " + text(now));
            } else {
                changes.add(element + ": " + LABELS.getOrDefault(name, name) + " changed\n  - " + json(before)
                        + "\n  + " + json(now));
            }
        }
    }

    private static void annotations(String element, JsonNode was, JsonNode is, List<String> changes) {
        JsonNode before = was == null ? Json.MAPPER.createObjectNode() : was;
        JsonNode now = is == null ? Json.MAPPER.createObjectNode() : is;
        TreeSet<String> names = new TreeSet<>(before.propertyNames());
        names.addAll(now.propertyNames());
        for (String name : names) {
            if (!same(before.get(name), now.get(name))) {
                changes.add(element + ": annotation " + name + " changed: " + json(before.get(name)) + " -> "
                        + json(now.get(name)));
            }
        }
    }

    private static boolean same(JsonNode before, JsonNode now) {
        return before == null ? now == null : before.equals(now);
    }

    private static String text(JsonNode node) {
        return node == null ? ABSENT : node.isString() ? node.asString() : json(node);
    }

    private static String json(JsonNode node) {
        return node == null ? ABSENT : Json.MAPPER.writeValueAsString(node);
    }
}
