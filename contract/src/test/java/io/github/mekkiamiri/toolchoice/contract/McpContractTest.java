package io.github.mekkiamiri.toolchoice.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.mekkiamiri.toolchoice.mcp.McpCatalogReader;

class McpContractTest {

    static final Map<String, String> CLUB = Map.of(
            "tools/list", """
                    {"tools":[
                    {"name":"ticket_info","description":"Shows a ticket.","inputSchema":{"type":"object","properties":{"ticket":{"type":"string"}}}},
                    {"name":"refund_ticket","inputSchema":{"type":"object"},"description":"Refunds a ticket.",
                     "annotations":{"readOnlyHint":false,"destructiveHint":true},"title":"Refund"}],
                    "ttlMs":0,"resultType":"complete"}""",
            "prompts/list", """
                    {"prompts":[{"name":"welcome","arguments":[{"name":"supporter","required":true}]},{"name":"apology"}]}""",
            "resources/list", """
                    {"resources":[{"uri":"club://stadium","name":"stadium","mimeType":"text/plain"},
                    {"uri":"club://rules","name":"rules"}],"nextCursor":""}""",
            "resources/templates/list", """
                    {"resourceTemplates":[{"uriTemplate":"club://ticket/{id}","name":"ticket"}]}""");

    static final String CLUB_JSON = """
            {
              "prompts" : [
                {
                  "name" : "apology"
                },
                {
                  "arguments" : [
                    {
                      "name" : "supporter",
                      "required" : true
                    }
                  ],
                  "name" : "welcome"
                }
              ],
              "resourceTemplates" : [
                {
                  "name" : "ticket",
                  "uriTemplate" : "club://ticket/{id}"
                }
              ],
              "resources" : [
                {
                  "name" : "rules",
                  "uri" : "club://rules"
                },
                {
                  "mimeType" : "text/plain",
                  "name" : "stadium",
                  "uri" : "club://stadium"
                }
              ],
              "tools" : [
                {
                  "annotations" : {
                    "destructiveHint" : true,
                    "readOnlyHint" : false
                  },
                  "description" : "Refunds a ticket.",
                  "inputSchema" : {
                    "type" : "object"
                  },
                  "name" : "refund_ticket",
                  "title" : "Refund"
                },
                {
                  "description" : "Shows a ticket.",
                  "inputSchema" : {
                    "properties" : {
                      "ticket" : {
                        "type" : "string"
                      }
                    },
                    "type" : "object"
                  },
                  "name" : "ticket_info"
                }
              ]
            }
            """;

    @Test
    void the_four_lists_become_one_canonical_json_sorted_by_key_and_by_element() {
        try (FakeMcpServer server = FakeMcpServer.serving(CLUB)) {
            assertThat(McpContract.read(server.url()).toJson()).isEqualTo(CLUB_JSON);
        }
    }

    @Test
    void a_list_the_server_does_not_serve_is_left_out() {
        try (FakeMcpServer server = FakeMcpServer.serving(Map.of("tools/list", "{\"tools\":[{\"name\":\"a\"}]}"))) {
            assertThat(McpContract.read(server.url()).toJson()).isEqualTo("""
                    {
                      "tools" : [
                        {
                          "name" : "a"
                        }
                      ]
                    }
                    """);
        }
    }

    @Test
    void the_same_server_in_another_order_gives_the_same_bytes() {
        Map<String, String> shuffled = Map.of(
                "tools/list", """
                        {"tools":[{"title":"Refund","annotations":{"destructiveHint":true,"readOnlyHint":false},
                        "description":"Refunds a ticket.","name":"refund_ticket","inputSchema":{"type":"object"}},
                        {"inputSchema":{"type":"object","properties":{"ticket":{"type":"string"}}},"name":"ticket_info","description":"Shows a ticket."}]}""",
                "prompts/list", """
                        {"prompts":[{"name":"apology"},{"arguments":[{"required":true,"name":"supporter"}],"name":"welcome"}]}""",
                "resources/list", """
                        {"resources":[{"name":"rules","uri":"club://rules"},{"name":"stadium","mimeType":"text/plain","uri":"club://stadium"}]}""",
                "resources/templates/list", """
                        {"resourceTemplates":[{"name":"ticket","uriTemplate":"club://ticket/{id}"}]}""");
        try (FakeMcpServer server = FakeMcpServer.serving(shuffled)) {
            McpContract contract = McpContract.read(server.url());

            assertThat(contract.toJson()).isEqualTo(CLUB_JSON);
            assertThat(contract).isEqualTo(McpContract.parse(CLUB_JSON)).hasSameHashCodeAs(McpContract.parse(CLUB_JSON));
        }
    }

    @Test
    void a_contract_file_is_read_back_canonical() {
        McpContract contract = McpContract.parse("{\"tools\":[{\"name\":\"b\"},{\"name\":\"a\",\"description\":\"x\"}]}");

        assertThat(contract.toJson()).isEqualTo("""
                {
                  "tools" : [
                    {
                      "description" : "x",
                      "name" : "a"
                    },
                    {
                      "name" : "b"
                    }
                  ]
                }
                """);
        assertThat(McpContract.parse(contract.toJson())).isEqualTo(contract);
        assertThat(contract).isNotEqualTo(McpContract.parse("{\"tools\":[]}")).isNotEqualTo("tools");
        assertThat(contract.section("tools")).hasValueSatisfying(tools -> assertThat(tools).hasSize(2));
        assertThat(contract.section("prompts")).isEmpty();
        assertThat(contract.toString()).isEqualTo(contract.toJson());
    }

    @Test
    void a_file_that_is_not_a_contract_is_refused() {
        assertThatIllegalArgumentException().isThrownBy(() -> McpContract.parse("[]"))
                .withMessage("an MCP contract is a JSON object, got: []");
        assertThatIllegalArgumentException().isThrownBy(() -> McpContract.parse("{\"widgets\":[]}"))
                .withMessage("unknown section 'widgets' in MCP contract; known: prompts, resourceTemplates, resources, tools");
        assertThatIllegalArgumentException().isThrownBy(() -> McpContract.parse("{\"tools\":{}}"))
                .withMessage("section 'tools' of an MCP contract must be an array");
        assertThatIllegalArgumentException().isThrownBy(() -> McpContract.parse("{\"tools\":"))
                .withMessageStartingWith("invalid MCP contract JSON");
    }

    @Test
    void the_catalog_and_its_fingerprint_are_the_ones_tool_choice_cassettes_store() {
        try (FakeMcpServer server = FakeMcpServer.serving(CLUB)) {
            McpContract contract = McpContract.read(server.url());

            assertThat(contract.catalog()).isEqualTo(new McpCatalogReader(server.url()).read());
            assertThat(contract.fingerprint()).isEqualTo(new McpCatalogReader(server.url()).read().fingerprint());
            assertThat(contract.catalog().names()).containsExactly("refund_ticket", "ticket_info");
        }
    }

    @Test
    void different_contracts_have_different_hash_codes() {
        assertThat(McpContract.parse("{\"tools\":[{\"name\":\"a\"}]}").hashCode())
                .isNotEqualTo(McpContract.parse("{\"prompts\":[]}").hashCode());
    }

    @Test
    void a_contract_without_tools_has_an_empty_catalog() {
        assertThat(McpContract.parse("{\"prompts\":[]}").catalog().tools()).isEmpty();
    }
}
