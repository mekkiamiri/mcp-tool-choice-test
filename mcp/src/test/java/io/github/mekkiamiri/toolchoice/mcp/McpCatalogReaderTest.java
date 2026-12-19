package io.github.mekkiamiri.toolchoice.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Json;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import tools.jackson.databind.JsonNode;

class McpCatalogReaderTest {

    record Exchange(String method, String mcpMethod, String protocolVersion, String accept, JsonNode body) {
    }

    record Answer(int status, String contentType, String body) {
    }

    HttpServer server;
    final List<Exchange> exchanges = new ArrayList<>();

    URI serve(Function<JsonNode, Answer> answers) throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/mcp", exchange -> answer(exchange, answers));
        server.start();
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/mcp");
    }

    void answer(HttpExchange exchange, Function<JsonNode, Answer> answers) throws IOException {
        try (exchange) {
            JsonNode body = Json.MAPPER.readTree(exchange.getRequestBody().readAllBytes());
            exchanges.add(new Exchange(exchange.getRequestMethod(), exchange.getRequestHeaders().getFirst("Mcp-Method"),
                    exchange.getRequestHeaders().getFirst("MCP-Protocol-Version"),
                    exchange.getRequestHeaders().getFirst("Accept"), body));
            Answer answer = answers.apply(body);
            byte[] bytes = answer.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", answer.contentType());
            exchange.sendResponseHeaders(answer.status(), bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        }
    }

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    static String result(JsonNode request, String result) {
        return "{\"jsonrpc\":\"2.0\",\"id\":\"" + request.path("id").asString() + "\",\"result\":" + result + "}";
    }

    @Test
    void the_catalog_is_read_with_the_2026_07_28_headers_and_metadata() throws IOException {
        URI uri = serve(request -> new Answer(200, "application/json", result(request, """
                {"tools":[{"name":"refund_ticket","description":"Refunds a ticket.",
                "inputSchema":{"type":"object","properties":{"ticket":{"type":"string"}}}},
                {"name":"faq","inputSchema":{"type":"object"}}]}""")));

        Catalog catalog = new McpCatalogReader(uri).read();

        assertThat(catalog).isEqualTo(new Catalog(List.of(new ToolDescriptor("refund_ticket", "Refunds a ticket.",
                "{\"type\":\"object\",\"properties\":{\"ticket\":{\"type\":\"string\"}}}"),
                new ToolDescriptor("faq", "", "{\"type\":\"object\"}"))));
        Exchange exchange = exchanges.getFirst();
        assertThat(exchange.method()).isEqualTo("POST");
        assertThat(exchange.mcpMethod()).isEqualTo("tools/list");
        assertThat(exchange.protocolVersion()).isEqualTo("2026-07-28");
        assertThat(exchange.accept()).isEqualTo("application/json, text/event-stream");
        assertThat(exchange.body().path("jsonrpc").asString()).isEqualTo("2.0");
        assertThat(exchange.body().path("method").asString()).isEqualTo("tools/list");
        JsonNode meta = exchange.body().path("params").path("_meta");
        assertThat(meta.path("io.modelcontextprotocol/protocolVersion").asString()).isEqualTo("2026-07-28");
        assertThat(meta.path("io.modelcontextprotocol/clientInfo").path("name").asString())
                .isEqualTo("mcp-tool-choice-test");
        assertThat(meta.path("io.modelcontextprotocol/clientCapabilities").isObject()).isTrue();
        assertThat(exchange.body().path("params").has("cursor")).isFalse();
    }

    @Test
    void every_page_is_read_by_following_next_cursor() throws IOException {
        URI uri = serve(request -> switch (request.path("params").path("cursor").asString("")) {
            case "" -> new Answer(200, "application/json",
                    result(request, "{\"tools\":[{\"name\":\"a\"}],\"nextCursor\":\"p2\"}"));
            case "p2" -> new Answer(200, "application/json",
                    result(request, "{\"tools\":[{\"name\":\"b\"}],\"nextCursor\":\"\"}"));
            default -> new Answer(500, "text/plain", "unexpected");
        });

        assertThat(new McpCatalogReader(uri).read().names()).containsExactly("a", "b");
        assertThat(exchanges).hasSize(2);
        assertThat(exchanges.get(1).body().path("params").path("cursor").asString()).isEqualTo("p2");
        assertThat(exchanges.get(0).body().path("id").asString())
                .isNotEqualTo(exchanges.get(1).body().path("id").asString());
    }

    @Test
    void a_server_that_never_stops_paginating_is_refused() throws IOException {
        URI uri = serve(request -> new Answer(200, "application/json",
                result(request, "{\"tools\":[],\"nextCursor\":\"again\"}")));

        assertThatIllegalStateException().isThrownBy(() -> new McpCatalogReader(uri).read())
                .withMessage("tools/list of " + uri + " still paginates after 100 pages");
        assertThat(exchanges).hasSize(100);
    }

    @Test
    void an_sse_answer_is_read() throws IOException {
        URI uri = serve(request -> new Answer(200, "text/event-stream", "event: message\ndata: "
                + result(request, "{\"tools\":[{\"name\":\"sse_tool\"}]}") + "\n\n"));

        assertThat(new McpCatalogReader(uri).read().names()).containsExactly("sse_tool");
    }

    @Test
    void an_http_error_without_json_rpc_body_is_reported_with_its_status() throws IOException {
        URI uri = serve(request -> new Answer(401, "text/plain", "missing token"));

        assertThatIllegalStateException().isThrownBy(() -> new McpCatalogReader(uri).read())
                .withMessage("MCP server " + uri + " answered HTTP 401 to tools/list: missing token");
    }

    @Test
    void an_http_error_with_a_json_body_that_is_not_json_rpc_is_reported_with_its_status() throws IOException {
        URI uri = serve(request -> new Answer(404, "application/json",
                "{\"status\":404,\"error\":\"Not Found\",\"path\":\"/mcp\"}"));

        assertThatIllegalStateException().isThrownBy(() -> new McpCatalogReader(uri).read())
                .withMessage("MCP server " + uri + " answered HTTP 404 to tools/list: "
                        + "{\"status\":404,\"error\":\"Not Found\",\"path\":\"/mcp\"}");
    }

    @Test
    void an_http_error_carrying_a_json_rpc_error_reports_the_json_rpc_error() throws IOException {
        URI uri = serve(request -> new Answer(400, "application/json",
                "{\"jsonrpc\":\"2.0\",\"id\":\"tools-list-1\",\"error\":{\"code\":-32020,\"message\":\"bad header\"}}"));

        assertThatIllegalStateException().isThrownBy(() -> new McpCatalogReader(uri).read())
                .withMessage("the MCP server refused tools-list-1: bad header (code -32020)");
    }

    @Test
    void an_sse_stream_is_scanned_for_the_matching_id() {
        String stream = "event: message\nid: 1\ndata: {\"jsonrpc\":\"2.0\",\"id\":\"other\",\"result\":{}}\n\n"
                + "data: {\"jsonrpc\":\"2.0\",\"id\":\"list\",\"result\":{\"tools\":[]}}\n\n";

        assertThat(McpCatalogReader.message("text/event-stream", stream, "list").path("result").has("tools")).isTrue();
    }

    @Test
    void a_json_answer_is_read_whatever_its_charset() {
        assertThat(McpCatalogReader.message("application/json; charset=utf-8",
                "{\"jsonrpc\":\"2.0\",\"id\":\"list\",\"result\":{\"tools\":[]}}", "list").path("id").asString())
                .isEqualTo("list");
    }

    @Test
    void a_json_rpc_error_is_reported() {
        assertThatIllegalStateException().isThrownBy(() -> McpCatalogReader.message("application/json",
                "{\"jsonrpc\":\"2.0\",\"id\":\"list\",\"error\":{\"code\":-32601,\"message\":\"unknown\"}}", "list"))
                .withMessage("the MCP server refused list: unknown (code -32601)");
        assertThatIllegalStateException().isThrownBy(() -> McpCatalogReader.message("application/json",
                "{\"jsonrpc\":\"2.0\",\"id\":\"list\",\"error\":{\"code\":-32020,\"message\":\"\",\"data\":{\"header\":\"Host\"}}}", "list"))
                .withMessage("the MCP server refused list:  (code -32020) {\"header\":\"Host\"}");
        assertThatIllegalStateException().isThrownBy(() -> McpCatalogReader.message("text/event-stream",
                "data: {\"jsonrpc\":\"2.0\",\"id\":\"x\"}\n\nnot data\n", "list"))
                .withMessage("no answer to list in the MCP server stream");
    }

    @Test
    void an_unreachable_server_is_reported_with_its_address() {
        assertThatIllegalStateException()
                .isThrownBy(() -> new McpCatalogReader(URI.create("http://127.0.0.1:1/mcp")).read())
                .withMessageStartingWith("MCP server unreachable: http://127.0.0.1:1/mcp");
    }

    @Test
    void the_reader_knows_its_endpoint() {
        assertThat(new McpCatalogReader(URI.create("http://localhost:8080/mcp")).endpoint())
                .isEqualTo(URI.create("http://localhost:8080/mcp"));
    }
}
