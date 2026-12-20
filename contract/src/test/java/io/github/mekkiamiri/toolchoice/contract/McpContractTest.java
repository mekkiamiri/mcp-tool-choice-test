package io.github.mekkiamiri.toolchoice.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Json;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;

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

    static McpContract read(Map<String, String> answers) {
        Map<String, List<?>> sections = new java.util.LinkedHashMap<>();
        Map<String, String> fields = Map.of("tools/list", "tools", "prompts/list", "prompts", "resources/list", "resources",
                "resources/templates/list", "resourceTemplates");
        answers.forEach((method, answer) -> sections.put(fields.get(method),
                Json.MAPPER.convertValue(Json.MAPPER.readTree(answer).get(fields.get(method)), List.class)));
        return McpContract.of(sections);
    }

    @Test
    void the_four_lists_become_one_canonical_json_sorted_by_key_and_by_element() {
        assertThat(read(CLUB).toJson()).isEqualTo(CLUB_JSON);
    }

    @Test
    void a_list_the_server_does_not_serve_is_left_out() {
        assertThat(read(Map.of("tools/list", "{\"tools\":[{\"name\":\"a\"}]}")).toJson()).isEqualTo("""
                {
                  "tools" : [
                    {
                      "name" : "a"
                    }
                  ]
                }
                """);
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
        McpContract contract = read(shuffled);

        assertThat(contract.toJson()).isEqualTo(CLUB_JSON);
        assertThat(contract).isEqualTo(McpContract.parse(CLUB_JSON)).hasSameHashCodeAs(McpContract.parse(CLUB_JSON));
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
        McpContract contract = read(CLUB);
        Catalog expected = new Catalog(List.of(
                new ToolDescriptor("refund_ticket", "Refunds a ticket.", "{\"type\":\"object\"}"),
                new ToolDescriptor("ticket_info", "Shows a ticket.",
                        "{\"type\":\"object\",\"properties\":{\"ticket\":{\"type\":\"string\"}}}")));

        assertThat(contract.catalog()).isEqualTo(expected);
        assertThat(contract.fingerprint()).isEqualTo(expected.fingerprint());
    }

    @Test
    void different_contracts_have_different_hash_codes() {
        assertThat(McpContract.parse("{\"tools\":[{\"name\":\"a\"}]}").hashCode())
                .isNotEqualTo(McpContract.parse("{\"prompts\":[]}").hashCode());
    }

    @Test
    void a_tool_without_description_or_schema_gets_empty_ones() {
        assertThat(McpContract.parse("{\"tools\":[{\"name\":\"a\"}]}").catalog())
                .isEqualTo(new Catalog(List.of(new ToolDescriptor("a", "", "{}"))));
    }

    @Test
    void a_contract_without_tools_has_an_empty_catalog() {
        assertThat(McpContract.parse("{\"prompts\":[]}").catalog().tools()).isEmpty();
    }
}
