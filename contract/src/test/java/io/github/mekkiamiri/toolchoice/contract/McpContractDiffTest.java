package io.github.mekkiamiri.toolchoice.contract;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class McpContractDiffTest {

    static final String APPROVED = """
            {"tools":[
              {"name":"refund_ticket","description":"Refunds a ticket.","inputSchema":{"type":"object"},
               "annotations":{"destructiveHint":false,"readOnlyHint":false}},
              {"name":"ticket_info","description":"Shows a ticket.","inputSchema":{"type":"object"}}]}""";

    @Test
    void the_same_contract_has_no_difference() {
        assertThat(McpContract.parse(APPROVED).differencesFrom(McpContract.parse(APPROVED))).isEmpty();
    }

    @Test
    void a_changed_description_shows_the_old_and_the_new_text() {
        McpContract now = McpContract.parse(APPROVED.replace("Refunds a ticket.", "Refunds a ticket. Check it first."));

        assertThat(now.differencesFrom(McpContract.parse(APPROVED))).containsExactly("""
                tool 'refund_ticket': description changed
                  - Refunds a ticket.
                  + Refunds a ticket. Check it first.""");
    }

    @Test
    void added_and_removed_elements_are_named() {
        McpContract now = McpContract.parse("""
                {"tools":[{"name":"refund_ticket","description":"Refunds a ticket.","inputSchema":{"type":"object"},
                "annotations":{"destructiveHint":false,"readOnlyHint":false}},{"name":"cancel_order"}]}""");

        assertThat(now.differencesFrom(McpContract.parse(APPROVED)))
                .containsExactly("tool 'cancel_order' added", "tool 'ticket_info' removed");
    }

    @Test
    void schema_changes_show_both_schemas_in_canonical_form() {
        McpContract approved = McpContract.parse("""
                {"tools":[{"name":"a","inputSchema":{"type":"object","required":[]},"outputSchema":{"type":"string"}}]}""");
        McpContract now = McpContract.parse("""
                {"tools":[{"name":"a","inputSchema":{"required":["ticket"],"type":"object"}}]}""");

        assertThat(now.differencesFrom(approved)).containsExactly("""
                tool 'a': input schema changed
                  - {"required":[],"type":"object"}
                  + {"required":["ticket"],"type":"object"}""", """
                tool 'a': output schema changed
                  - {"type":"string"}
                  + (absent)""");
    }

    @Test
    void each_annotation_change_has_its_own_line() {
        McpContract now = McpContract.parse(APPROVED.replace("\"destructiveHint\":false,\"readOnlyHint\":false",
                "\"destructiveHint\":true,\"idempotentHint\":true"));

        assertThat(now.differencesFrom(McpContract.parse(APPROVED))).containsExactly(
                "tool 'refund_ticket': annotation destructiveHint changed: false -> true",
                "tool 'refund_ticket': annotation idempotentHint changed: (absent) -> true",
                "tool 'refund_ticket': annotation readOnlyHint changed: false -> (absent)");
    }

    @Test
    void annotations_appearing_on_a_tool_are_listed_one_by_one() {
        McpContract approved = McpContract.parse("{\"tools\":[{\"name\":\"a\"}]}");
        McpContract now = McpContract.parse("{\"tools\":[{\"name\":\"a\",\"annotations\":{\"title\":\"A\"}}]}");

        assertThat(now.differencesFrom(approved)).containsExactly("tool 'a': annotation title changed: (absent) -> \"A\"");
    }

    @Test
    void a_description_appearing_shows_absent_before() {
        McpContract approved = McpContract.parse("{\"prompts\":[{\"name\":\"welcome\"}]}");
        McpContract now = McpContract.parse("{\"prompts\":[{\"name\":\"welcome\",\"description\":\"Greets.\"}]}");

        assertThat(now.differencesFrom(approved)).containsExactly("""
                prompt 'welcome': description changed
                  - (absent)
                  + Greets.""");
    }

    @Test
    void any_other_field_is_reported_with_both_values() {
        McpContract approved = McpContract.parse("""
                {"prompts":[{"name":"welcome","arguments":[{"name":"supporter"}]}],
                 "resources":[{"uri":"club://rules","name":"rules","mimeType":"text/plain"}],
                 "resourceTemplates":[{"uriTemplate":"club://ticket/{id}","title":"Ticket"}]}""");
        McpContract now = McpContract.parse("""
                {"prompts":[{"name":"welcome","arguments":[{"name":"supporter","required":true}]}],
                 "resources":[{"uri":"club://rules","name":"rules","mimeType":"text/markdown"}],
                 "resourceTemplates":[{"uriTemplate":"club://ticket/{id}"}]}""");

        assertThat(now.differencesFrom(approved)).containsExactly("""
                prompt 'welcome': arguments changed
                  - [{"name":"supporter"}]
                  + [{"name":"supporter","required":true}]""", """
                resource template 'club://ticket/{id}': title changed
                  - "Ticket"
                  + (absent)""", """
                resource 'club://rules': mimeType changed
                  - "text/plain"
                  + "text/markdown\"""");
    }

    @Test
    void a_section_that_appears_or_disappears_empty_is_named() {
        assertThat(McpContract.parse("{\"tools\":[],\"prompts\":[]}").differencesFrom(McpContract.parse("{\"tools\":[]}")))
                .containsExactly("section 'prompts' added");
        assertThat(McpContract.parse("{\"tools\":[]}").differencesFrom(McpContract.parse("{\"tools\":[],\"resources\":[]}")))
                .containsExactly("section 'resources' removed");
    }

    @Test
    void elements_of_a_section_that_appears_are_listed_without_a_section_line() {
        McpContract now = McpContract.parse("{\"resources\":[{\"uri\":\"club://b\"},{\"uri\":\"club://a\"}]}");

        assertThat(now.differencesFrom(McpContract.parse("{}")))
                .containsExactly("resource 'club://a' added", "resource 'club://b' added");
    }
}
