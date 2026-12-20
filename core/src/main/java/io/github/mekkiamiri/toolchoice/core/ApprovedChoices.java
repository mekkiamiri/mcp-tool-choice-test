package io.github.mekkiamiri.toolchoice.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

public record ApprovedChoices(String model, String system, CatalogFingerprint catalog, SortedMap<String, Entry> entries) {

    private static final int FORMAT = 2;
    private static final Comparator<String> BY_NUMBER = Comparator.<String>comparingInt(String::length)
            .thenComparing(Comparator.naturalOrder());

    public record Entry(String prompt, List<Choice> choices, Usage usage) {

        public Entry {
            choices = List.copyOf(choices);
            usage = usage == null ? Usage.UNKNOWN : usage;
        }
    }

    public ApprovedChoices {
        TreeMap<String, Entry> sorted = new TreeMap<>(BY_NUMBER);
        sorted.putAll(entries);
        entries = Collections.unmodifiableSortedMap(sorted);
    }

    public static ApprovedChoices of(String model, String systemPrompt, Catalog catalog) {
        return new ApprovedChoices(model, Hashing.sha256(systemPrompt), catalog.fingerprint(), new TreeMap<>());
    }

    public ApprovedChoices with(String key, Entry entry) {
        TreeMap<String, Entry> next = new TreeMap<>(entries);
        next.put(key, entry);
        return new ApprovedChoices(model, system, catalog, next);
    }

    public List<String> changesFor(String key, Catalog current, String systemPrompt, String currentModel, String prompt,
            int trials) {
        Entry entry = entries.get(key);
        if (entry == null) {
            return List.of("no approved entry");
        }
        List<String> changes = new ArrayList<>();
        if (!model.equals(currentModel)) {
            changes.add("model changed: " + model + " -> " + currentModel);
        }
        if (!system.equals(Hashing.sha256(systemPrompt))) {
            changes.add("system prompt changed");
        }
        changes.addAll(toolChanges(current.fingerprint()));
        if (!entry.prompt().equals(prompt)) {
            changes.add("prompt changed");
        }
        if (entry.choices().size() != trials) {
            changes.add("trials changed: " + entry.choices().size() + " -> " + trials);
        }
        return changes;
    }

    private List<String> toolChanges(CatalogFingerprint now) {
        if (catalog.matches(now)) {
            return List.of();
        }
        if (catalog.tools().isEmpty()) {
            return List.of("catalog changed");
        }
        List<String> changes = new ArrayList<>();
        TreeSet<String> names = new TreeSet<>(now.tools().keySet());
        names.addAll(catalog.tools().keySet());
        for (String name : names) {
            String before = catalog.tools().get(name);
            String after = now.tools().get(name);
            if (before == null) {
                changes.add("tool '" + name + "' added");
            } else if (after == null) {
                changes.add("tool '" + name + "' removed");
            } else if (!before.equals(after)) {
                changes.add("tool '" + name + "': description or input schema changed");
            }
        }
        return changes.isEmpty() ? List.of("catalog changed") : changes;
    }

    public static Optional<ApprovedChoices> read(Path file) {
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(parse(Files.readString(file)));
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + file, e);
        }
    }

    public static ApprovedChoices parse(String json) {
        JsonNode root = Json.MAPPER.readTree(json);
        int format = root.path("format").asInt();
        if (format != FORMAT) {
            throw new IllegalArgumentException("unsupported approved file format " + format + " (this version reads format "
                    + FORMAT + ")");
        }
        Map<String, String> tools = new TreeMap<>();
        root.path("tools").properties().forEach(tool -> tools.put(tool.getKey(), tool.getValue().asString()));
        TreeMap<String, Entry> entries = new TreeMap<>();
        for (Map.Entry<String, JsonNode> entry : root.path("entries").properties()) {
            entries.put(entry.getKey(), entry(entry.getValue()));
        }
        return new ApprovedChoices(root.path("model").asString(), root.path("system").asString(),
                new CatalogFingerprint(root.path("catalog").asString(), tools), entries);
    }

    public String toJson() {
        ObjectNode root = Json.MAPPER.createObjectNode();
        root.put("format", FORMAT);
        root.put("model", model);
        root.put("system", system);
        root.put("catalog", catalog.sha256());
        ObjectNode tools = root.putObject("tools");
        catalog.tools().forEach(tools::put);
        root.putObject("entries");
        ObjectNode sorted = (ObjectNode) Json.sorted(root);
        ObjectNode ordered = sorted.putObject("entries");
        entries.forEach((key, entry) -> ordered.set(key, Json.sorted(node(entry))));
        return Json.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(sorted) + "\n";
    }

    public void write(Path file) {
        try {
            Path parent = file.toAbsolutePath().getParent();
            Files.createDirectories(parent);
            Files.writeString(file, toJson(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write " + file, e);
        }
    }

    private static Entry entry(JsonNode node) {
        List<Choice> choices = new ArrayList<>();
        for (JsonNode choice : node.path("choices")) {
            choices.add(choice(choice));
        }
        JsonNode usage = node.path("usage");
        return new Entry(node.path("prompt").asString(), choices,
                new Usage(usage.path("inputTokens").asLong(0), usage.path("outputTokens").asLong(0)));
    }

    private static Choice choice(JsonNode node) {
        if (node.path("tool").isNull() || node.path("tool").isMissingNode()) {
            return Choice.none(node.path("text").asString(""));
        }
        Map<String, Object> arguments = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> argument : node.path("arguments").properties()) {
            arguments.put(argument.getKey(), Json.MAPPER.treeToValue(argument.getValue(), Object.class));
        }
        return Choice.tool(node.path("tool").asString(), arguments);
    }

    private static ObjectNode node(Entry entry) {
        ObjectNode node = Json.MAPPER.createObjectNode();
        node.put("prompt", entry.prompt());
        ArrayNode choices = node.putArray("choices");
        for (Choice choice : entry.choices()) {
            ObjectNode element = choices.addObject();
            if (choice.isNoTool()) {
                element.putNull("tool");
                element.put("text", choice.text());
            } else {
                element.put("tool", choice.tool());
                element.set("arguments", Json.MAPPER.valueToTree(choice.arguments()));
            }
        }
        node.putObject("usage").put("inputTokens", entry.usage().inputTokens()).put("outputTokens",
                entry.usage().outputTokens());
        return node;
    }
}
