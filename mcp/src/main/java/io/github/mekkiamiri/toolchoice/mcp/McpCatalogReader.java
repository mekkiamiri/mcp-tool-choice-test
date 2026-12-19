package io.github.mekkiamiri.toolchoice.mcp;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Json;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

public final class McpCatalogReader {

    private static final int MAX_PAGES = 100;

    private final URI endpoint;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public McpCatalogReader(URI endpoint) {
        this.endpoint = endpoint;
    }

    public URI endpoint() {
        return endpoint;
    }

    public Catalog read() {
        List<ToolDescriptor> tools = new ArrayList<>();
        String cursor = "";
        for (int page = 1; page <= MAX_PAGES; page++) {
            String id = "tools-list-" + page;
            JsonNode result = message(post(request(id, cursor)), id).path("result");
            for (JsonNode tool : result.path("tools")) {
                tools.add(new ToolDescriptor(tool.path("name").asString(), tool.path("description").asString(""),
                        Json.MAPPER.writeValueAsString(tool.path("inputSchema").isMissingNode()
                                ? Json.MAPPER.createObjectNode() : tool.path("inputSchema"))));
            }
            cursor = result.path("nextCursor").asString("");
            if (cursor.isEmpty()) {
                return new Catalog(tools);
            }
        }
        throw new IllegalStateException("tools/list of " + endpoint + " still paginates after " + MAX_PAGES + " pages");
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

    private JsonNode message(HttpResponse<String> response, String id) {
        String contentType = response.headers().firstValue("Content-Type").orElse("application/json");
        if (response.statusCode() >= 400 && !(contentType.startsWith("application/json")
                && Json.isValid(response.body()) && Json.MAPPER.readTree(response.body()).has("jsonrpc"))) {
            throw new IllegalStateException("MCP server " + endpoint + " answered HTTP " + response.statusCode()
                    + " to tools/list: " + response.body());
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

    private static String request(String id, String cursor) {
        ObjectNode request = Json.MAPPER.createObjectNode().put("jsonrpc", "2.0").put("id", id).put("method", "tools/list");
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

    private HttpResponse<String> post(String body) {
        HttpRequest request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json").header("Accept", "application/json, text/event-stream")
                .header("Mcp-Method", "tools/list").header("MCP-Protocol-Version", McpProtocol.VERSION)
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
