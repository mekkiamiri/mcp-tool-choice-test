package io.github.mekkiamiri.toolchoice.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

public final class CassetteFile {

    private static final int FORMAT = 1;
    private static final String RECEIVED = ".received.json";

    private final Path path;

    public CassetteFile(Path path) {
        this.path = path;
    }

    public Path path() {
        return path;
    }

    public Path receivedPath() {
        String name = path.getFileName().toString();
        String base = name.endsWith(".json") ? name.substring(0, name.length() - ".json".length()) : name;
        return path.resolveSibling(base + RECEIVED);
    }

    public Cassette read() {
        if (!Files.exists(path)) {
            return Cassette.empty();
        }
        JsonNode root = Json.MAPPER.readTree(path.toFile());
        int format = root.path("format").asInt();
        if (format != FORMAT) {
            throw new IllegalStateException("unsupported cassette format " + format + " in " + path
                    + " (this version reads format " + FORMAT + ")");
        }
        TreeMap<String, Recording> cases = new TreeMap<>();
        for (Map.Entry<String, JsonNode> entry : root.path("cases").properties()) {
            cases.put(entry.getKey(), recording(entry.getValue()));
        }
        return new Cassette(cases);
    }

    public void write(Cassette cassette) {
        ObjectNode root = Json.MAPPER.createObjectNode();
        root.put("format", FORMAT);
        ObjectNode cases = root.putObject("cases");
        cassette.cases().forEach((id, recording) -> cases.set(id, node(recording)));
        save(path, root);
    }

    public void writeReceived(Catalog catalog, String systemPromptSha256, String caseId, List<String> changes) {
        Path received = receivedPath();
        ObjectNode root = Json.MAPPER.createObjectNode();
        root.put("format", FORMAT);
        root.set("catalog", fingerprint(catalog.fingerprint()));
        ArrayNode tools = root.putArray("tools");
        for (ToolDescriptor tool : catalog.tools()) {
            ObjectNode node = tools.addObject();
            node.put("name", tool.name());
            node.put("description", tool.description());
            node.set("inputSchema", Json.MAPPER.readTree(tool.inputSchema()));
        }
        root.put("systemPromptSha256", systemPromptSha256);
        ObjectNode stale = root.putObject("staleCases");
        if (Files.exists(received)) {
            Json.MAPPER.readTree(received.toFile()).path("staleCases").properties()
                    .forEach(entry -> stale.set(entry.getKey(), entry.getValue()));
        }
        ArrayNode list = stale.putArray(caseId);
        changes.forEach(list::add);
        save(received, root);
    }

    private static Recording recording(JsonNode node) {
        List<Choice> choices = new ArrayList<>();
        for (JsonNode choice : node.path("choices")) {
            choices.add(choice(choice));
        }
        Map<String, String> tools = new TreeMap<>();
        node.path("catalog").path("tools").properties().forEach(entry -> tools.put(entry.getKey(), entry.getValue().asString()));
        JsonNode usage = node.path("usage");
        return new Recording(node.path("prompt").asString(), LocalDate.parse(node.path("recordedAt").asString()),
                node.path("model").asString(), new CatalogFingerprint(node.path("catalog").path("sha256").asString(), tools),
                node.path("systemPromptSha256").asString(), choices,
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

    private static ObjectNode node(Recording recording) {
        ObjectNode node = Json.MAPPER.createObjectNode();
        node.put("prompt", recording.prompt());
        node.put("recordedAt", recording.recordedAt().toString());
        node.put("model", recording.model());
        node.set("catalog", fingerprint(recording.catalog()));
        node.put("systemPromptSha256", recording.systemPromptSha256());
        ArrayNode choices = node.putArray("choices");
        for (Choice choice : recording.choices()) {
            ObjectNode element = choices.addObject();
            if (choice.isNoTool()) {
                element.putNull("tool");
                element.put("text", choice.text());
            } else {
                element.put("tool", choice.tool());
                element.set("arguments", Json.MAPPER.valueToTree(choice.arguments()));
            }
        }
        node.putObject("usage").put("inputTokens", recording.usage().inputTokens())
                .put("outputTokens", recording.usage().outputTokens());
        return node;
    }

    private static ObjectNode fingerprint(CatalogFingerprint fingerprint) {
        ObjectNode node = Json.MAPPER.createObjectNode();
        node.put("sha256", fingerprint.sha256());
        ObjectNode tools = node.putObject("tools");
        fingerprint.tools().forEach(tools::put);
        return node;
    }

    private static void save(Path target, ObjectNode root) {
        try {
            if (target.getParent() != null) {
                Files.createDirectories(target.getParent());
            }
            Files.writeString(target, Json.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(Json.sorted(root))
                    + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
