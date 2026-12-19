package io.github.mekkiamiri.toolchoice.mcp;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Json;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

public final class WitnessServer implements AutoCloseable {

    public static final String REFUSAL = "mcp-tool-choice-test: execution refused. This witness server shows the "
            + "catalog to the model and executes no tool.";

    private final Catalog catalog;
    private final HttpServer server;
    private final List<String> calledTools = new CopyOnWriteArrayList<>();

    private WitnessServer(Catalog catalog) {
        this.catalog = catalog;
        try {
            this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/mcp", this::handle);
        server.start();
    }

    public static WitnessServer serve(Catalog catalog) {
        return new WitnessServer(catalog);
    }

    public URI url() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/mcp");
    }

    public Catalog catalog() {
        return catalog;
    }

    public long toolCalls() {
        return calledTools.size();
    }

    public List<String> calledTools() {
        return List.copyOf(calledTools);
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!"POST".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }
            JsonNode request = Json.MAPPER.readTree(exchange.getRequestBody().readAllBytes());
            if (!request.has("id")) {
                exchange.sendResponseHeaders(202, -1);
                return;
            }
            ObjectNode response = Json.MAPPER.createObjectNode().put("jsonrpc", "2.0");
            response.set("id", request.get("id"));
            int status = 200;
            if (exchange.getRequestHeaders().getFirst("Mcp-Method") == null
                    || exchange.getRequestHeaders().getFirst("MCP-Protocol-Version") == null) {
                status = 400;
                response.putObject("error").put("code", -32020)
                        .put("message", "Mcp-Method and MCP-Protocol-Version headers are required");
            } else {
                answer(request, response);
            }
            byte[] body = Json.MAPPER.writeValueAsBytes(response);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        }
    }

    private void answer(JsonNode request, ObjectNode response) {
        switch (request.path("method").asString("")) {
            case "server/discover" -> {
                ObjectNode result = response.putObject("result");
                result.putArray("supportedVersions").add(McpProtocol.VERSION);
                result.putObject("capabilities").putObject("tools").put("listChanged", false);
                result.put("ttlMs", 0).put("cacheScope", "private").put("resultType", "complete");
                result.putObject("_meta").putObject("io.modelcontextprotocol/serverInfo")
                        .put("name", McpProtocol.NAME + "-witness").put("version", McpProtocol.IMPLEMENTATION_VERSION);
            }
            case "tools/list" -> {
                ObjectNode result = response.putObject("result");
                ArrayNode tools = result.putArray("tools");
                for (ToolDescriptor tool : catalog.tools()) {
                    ObjectNode node = tools.addObject().put("name", tool.name()).put("description", tool.description());
                    node.set("inputSchema", Json.MAPPER.readTree(tool.inputSchema()));
                }
                result.put("ttlMs", 0).put("cacheScope", "private").put("resultType", "complete");
            }
            case "tools/call" -> {
                calledTools.add(request.path("params").path("name").asString(""));
                ObjectNode result = response.putObject("result");
                result.putArray("content").addObject().put("type", "text").put("text", REFUSAL);
                result.put("isError", true).put("resultType", "complete");
            }
            default -> response.putObject("error").put("code", -32601).put("message", "method not served by the witness");
        }
    }
}
