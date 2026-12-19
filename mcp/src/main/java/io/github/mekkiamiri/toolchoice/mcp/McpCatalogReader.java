package io.github.mekkiamiri.toolchoice.mcp;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Json;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

public final class McpCatalogReader {

    private static final int MAX_PAGES = 100;
    private static final int METHOD_NOT_FOUND = -32601;

    private final URI endpoint;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public McpCatalogReader(URI endpoint) {
        this.endpoint = endpoint;
    }

    public URI endpoint() {
        return endpoint;
    }

    public Catalog read() {
        return catalog(list("tools/list", "tools"));
    }

    public static Catalog catalog(List<JsonNode> tools) {
        List<ToolDescriptor> descriptors = new ArrayList<>();
        for (JsonNode tool : tools) {
            descriptors.add(new ToolDescriptor(tool.path("name").asString(), tool.path("description").asString(""),
                    Json.MAPPER.writeValueAsString(tool.path("inputSchema").isMissingNode()
                            ? Json.MAPPER.createObjectNode() : tool.path("inputSchema"))));
        }
        return new Catalog(descriptors);
    }

    public List<JsonNode> list(String method, String field) {
        return listing(method, field, false).orElseThrow();
    }

    public Optional<List<JsonNode>> listIfServed(String method, String field) {
        return listing(method, field, true);
    }

    private Optional<List<JsonNode>> listing(String method, String field, boolean optional) {
        List<JsonNode> items = new ArrayList<>();
        String cursor = "";
        for (int page = 1; page <= MAX_PAGES; page++) {
            String id = method.replace('/', '-') + "-" + page;
            HttpResponse<String> response = post(method, request(method, id, cursor));
            if (optional && isMethodNotFound(response)) {
                return Optional.empty();
            }
            JsonNode result = message(response, method, id).path("result");
            result.path(field).forEach(items::add);
            cursor = result.path("nextCursor").asString("");
            if (cursor.isEmpty()) {
                return Optional.of(List.copyOf(items));
            }
        }
        throw new IllegalStateException(method + " of " + endpoint + " still paginates after " + MAX_PAGES + " pages");
    }

    private static boolean isMethodNotFound(HttpResponse<String> response) {
        String contentType = response.headers().firstValue("Content-Type").orElse("application/json");
        if (!contentType.startsWith("application/json") || !Json.isValid(response.body())) {
            return false;
        }
        return Json.MAPPER.readTree(response.body()).path("error").path("code").asInt() == METHOD_NOT_FOUND;
    }

    static JsonNode message(String contentType, String body, String id) {
        JsonNode message = contentType.startsWith("text/event-stream") ? fromStream(body, id) : Json.MAPPER.readTree(body);
        if (message.has("error")) {
            JsonNode error = message.path("error");
            String data = error.has("data") ? " " + Json.MAPPER.writeValueAsString(error.get("data")) : "";
            throw new IllegalStateException("the MCP server refused " + id + ": " + error.path("message").asString()
                    + " (code " + error.path("code").asInt() + ")" + data);
        }
        return message;
    }

    private JsonNode message(HttpResponse<String> response, String method, String id) {
        String contentType = response.headers().firstValue("Content-Type").orElse("application/json");
        if (response.statusCode() >= 400 && !(contentType.startsWith("application/json")
                && Json.isValid(response.body()) && Json.MAPPER.readTree(response.body()).has("jsonrpc"))) {
            throw new IllegalStateException("MCP server " + endpoint + " answered HTTP " + response.statusCode()
                    + " to " + method + ": " + response.body());
        }
        return message(contentType, response.body(), id);
    }

    private static JsonNode fromStream(String body, String id) {
        for (String line : body.split("\n")) {
            if (line.startsWith("data:")) {
                JsonNode message = Json.MAPPER.readTree(line.substring("data:".length()).trim());
                if (id.equals(message.path("id").asString())) {
                    return message;
                }
            }
        }
        throw new IllegalStateException("no answer to " + id + " in the MCP server stream");
    }

    private static String request(String method, String id, String cursor) {
        ObjectNode request = Json.MAPPER.createObjectNode().put("jsonrpc", "2.0").put("id", id).put("method", method);
        ObjectNode params = request.putObject("params");
        ObjectNode meta = params.putObject("_meta");
        meta.put("io.modelcontextprotocol/protocolVersion", McpProtocol.VERSION);
        meta.putObject("io.modelcontextprotocol/clientInfo").put("name", McpProtocol.NAME)
                .put("version", McpProtocol.IMPLEMENTATION_VERSION);
        meta.putObject("io.modelcontextprotocol/clientCapabilities");
        if (!cursor.isEmpty()) {
            params.put("cursor", cursor);
        }
        return Json.MAPPER.writeValueAsString(request);
    }

    private HttpResponse<String> post(String method, String body) {
        HttpRequest request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json").header("Accept", "application/json, text/event-stream")
                .header("Mcp-Method", method).header("MCP-Protocol-Version", McpProtocol.VERSION)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException("MCP server unreachable: " + endpoint, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("reading the catalog was interrupted: " + endpoint, e);
        }
    }
}
