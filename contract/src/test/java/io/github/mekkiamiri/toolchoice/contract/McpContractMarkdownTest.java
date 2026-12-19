package io.github.mekkiamiri.toolchoice.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class McpContractMarkdownTest {

    static final McpContract CLUB = McpContract.parse("""
            {"tools":[
              {"name":"refund_ticket","title":"Refund","description":"Refunds a ticket.\\nNo lookup needed.",
               "annotations":{"readOnlyHint":false,"destructiveHint":true},
               "inputSchema":{"type":"object","required":["ticket"],"properties":{
                 "ticket":{"type":"string","description":"Ticket number | as written."},
                 "reason":{"type":["string","null"]}}},
               "outputSchema":{"type":"object"}},
              {"name":"ping","inputSchema":{"type":"object"}}],
             "prompts":[{"name":"welcome","description":"Greets a supporter.",
               "arguments":[{"name":"supporter","required":true,"description":"Name."},{"name":"seat"}]},
               {"name":"bye"}],
             "resources":[{"uri":"club://rules","name":"rules","mimeType":"text/markdown","description":"Stadium rules."},
               {"uri":"club://logo"}],
             "resourceTemplates":[{"uriTemplate":"club://ticket/{id}","name":"ticket","mimeType":"application/json"}]}""");

    static final String CLUB_MARKDOWN = """
            # MCP contract

            Catalog fingerprint: `%s` (the one stored in tool-choice cassettes).

            ## Tools

            ### ping

            No parameters.

            ### refund_ticket

            Title: Refund

            Refunds a ticket. No lookup needed.

            Annotations: `destructiveHint: true`, `readOnlyHint: false`

            | Parameter | Type | Required | Description |
            |---|---|---|---|
            | `reason` | ["string","null"] | no |  |
            | `ticket` | string | yes | Ticket number \\| as written. |

            Output schema:

            ```json
            {"type":"object"}
            ```

            ## Prompts

            ### bye

            No arguments.

            ### welcome

            Greets a supporter.

            | Argument | Required | Description |
            |---|---|---|
            | `supporter` | yes | Name. |
            | `seat` | no |  |

            ## Resources

            | URI | Name | MIME type | Description |
            |---|---|---|---|
            | `club://logo` |  |  |  |
            | `club://rules` | rules | text/markdown | Stadium rules. |

            ## Resource templates

            | URI template | Name | MIME type | Description |
            |---|---|---|---|
            | `club://ticket/{id}` | ticket | application/json |  |
            """.formatted(CLUB.fingerprint().shortSha());

    @TempDir
    Path dir;

    @Test
    void the_page_lists_tools_prompts_resources_and_templates() {
        assertThat(McpContractMarkdown.render(CLUB)).isEqualTo(CLUB_MARKDOWN);
    }

    @Test
    void only_served_lists_appear_and_an_empty_one_says_so() {
        McpContract contract = McpContract.parse("{\"tools\":[],\"resources\":[]}");

        assertThat(McpContractMarkdown.render(contract)).isEqualTo("""
                # MCP contract

                Catalog fingerprint: `%s` (the one stored in tool-choice cassettes).

                ## Tools

                None.

                ## Resources

                None.
                """.formatted(contract.fingerprint().shortSha()));
    }

    @Test
    void a_tool_without_properties_in_its_schema_has_no_parameters() {
        McpContract contract = McpContract.parse("{\"tools\":[{\"name\":\"a\",\"inputSchema\":{\"properties\":{}}},{\"name\":\"b\"}]}");

        assertThat(McpContractMarkdown.render(contract)).contains("### a\n\nNo parameters.\n\n### b\n\nNo parameters.\n");
    }

    @Test
    void the_page_is_written_to_a_file_creating_its_directories() throws IOException {
        Path page = dir.resolve("docs/mcp/contract.md");

        McpContractMarkdown.write(CLUB, page);

        assertThat(Files.readString(page)).isEqualTo(CLUB_MARKDOWN);
    }

    @Test
    void a_file_that_cannot_be_written_is_reported() throws IOException {
        Path page = Files.createDirectories(dir.resolve("taken"));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> McpContractMarkdown.write(CLUB, page))
                .isInstanceOf(java.io.UncheckedIOException.class).hasMessage("cannot write " + page);
    }
}
