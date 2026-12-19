package io.github.mekkiamiri.toolchoice.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Json;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import tools.jackson.databind.JsonNode;

class WitnessServerTest {

    static final Catalog CATALOG = new Catalog(List.of(
            new ToolDescriptor("refund_ticket", "Refunds a ticket.",
                    "{\"type\":\"object\",\"properties\":{\"ticket\":{\"type\":\"string\"}},\"required\":[\"ticket\"]}"),
            new ToolDescriptor("faq", "Answers questions.", "{\"type\":\"object\"}")));

    final HttpClient http = HttpClient.newHttpClient();
    WitnessServer witness = WitnessServer.serve(CATALOG);

    @AfterEach
    void stop() {
        witness.close();
    }

    HttpResponse<String> post(String mcpMethod, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(witness.url()).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (mcpMethod != null) {
            request.header("Mcp-Method", mcpMethod).header("MCP-Protocol-Version", "2026-07-28");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void the_reader_reads_the_witness_catalog_back_with_the_same_fingerprint() {
        Catalog read = new McpCatalogReader(witness.url()).read();

        assertThat(read).isEqualTo(CATALOG);
        assertThat(read.fingerprint()).isEqualTo(CATALOG.fingerprint());
    }

    @Test
    void the_witness_listens_on_the_loopback_interface() {
        assertThat(witness.url().toString()).matches("http://127\\.0\\.0\\.1:\\d+/mcp");
        assertThat(witness.catalog()).isEqualTo(CATALOG);
    }

    @Test
    void every_tools_call_is_refused_and_counted() throws Exception {
        HttpResponse<String> response = post("tools/call",
                "{\"jsonrpc\":\"2.0\",\"id\":7,\"method\":\"tools/call\",\"params\":{\"name\":\"refund_ticket\",\"arguments\":{}}}");
        post("tools/call", "{\"jsonrpc\":\"2.0\",\"id\":8,\"method\":\"tools/call\",\"params\":{\"name\":\"faq\"}}");

        JsonNode answer = Json.MAPPER.readTree(response.body());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).contains("application/json");
        assertThat(answer.path("id").asInt()).isEqualTo(7);
        assertThat(answer.path("result").path("isError").asBoolean()).isTrue();
        assertThat(answer.path("result").path("content").get(0).path("text").asString())
                .isEqualTo(WitnessServer.REFUSAL);
        assertThat(witness.toolCalls()).isEqualTo(2);
        assertThat(witness.calledTools()).containsExactly("refund_ticket", "faq");
    }

    @Test
    void discovery_announces_the_2026_07_28_version_and_the_tools_capability() throws Exception {
        JsonNode result = Json.MAPPER.readTree(post("server/discover",
                "{\"jsonrpc\":\"2.0\",\"id\":\"d\",\"method\":\"server/discover\"}").body()).path("result");

        assertThat(result.path("supportedVersions").get(0).asString()).isEqualTo("2026-07-28");
        assertThat(result.path("capabilities").path("tools").path("listChanged").asBoolean(true)).isFalse();
        assertThat(result.path("_meta").path("io.modelcontextprotocol/serverInfo").path("name").asString())
                .isEqualTo("mcp-tool-choice-test-witness");
        assertThat(witness.toolCalls()).isZero();
    }

    @Test
    void tools_list_carries_the_cache_hints_of_the_spec() throws Exception {
        JsonNode result = Json.MAPPER.readTree(post("tools/list",
                "{\"jsonrpc\":\"2.0\",\"id\":\"l\",\"method\":\"tools/list\"}").body()).path("result");

        assertThat(result.path("tools")).hasSize(2);
        assertThat(result.path("ttlMs").asInt(-1)).isZero();
        assertThat(result.path("resultType").asString()).isEqualTo("complete");
    }

    @Test
    void an_unknown_method_is_a_json_rpc_error() throws Exception {
        JsonNode answer = Json.MAPPER.readTree(post("prompts/list",
                "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"prompts/list\"}").body());

        assertThat(answer.path("error").path("code").asInt()).isEqualTo(-32601);
    }

    @Test
    void a_request_without_mcp_headers_is_a_bad_request() throws Exception {
        HttpResponse<String> response = post(null, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(Json.MAPPER.readTree(response.body()).path("error").path("code").asInt()).isEqualTo(-32020);
    }

    @Test
    void a_notification_is_accepted_without_body() throws Exception {
        HttpResponse<String> response = post("notifications/cancelled",
                "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\"}");

        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(response.body()).isEmpty();
    }

    @Test
    void get_is_not_allowed() throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(witness.url()).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(405);
    }

    @Test
    void a_closed_witness_no_longer_answers() {
        URI url = witness.url();
        witness.close();

        org.assertj.core.api.Assertions.assertThatIllegalStateException()
                .isThrownBy(() -> new McpCatalogReader(url).read());
    }
}
