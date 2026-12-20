package io.github.mekkiamiri.toolchoice.spring.club;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import io.github.mekkiamiri.toolchoice.spring.McpContractTester;
import io.github.mekkiamiri.toolchoice.spring.McpToolChoiceTest;

@McpToolChoiceTest(properties = {"toolchoice.dir=" + ClubContractDriftTest.DIR,
        "club.refund-description=" + StaleApprovalTest.FAQ})
class ClubContractDriftTest {

    static final String DIR = "target/contract-drift";

    @Autowired
    McpContractTester contract;

    @Test
    void a_new_sentence_in_a_tool_description_fails_with_a_one_tool_diff_and_a_received_file() throws Exception {
        Path approved = Path.of(DIR, "mcp-contract.approved.json");
        Files.createDirectories(approved.getParent());
        Files.copy(Path.of("src/test/resources/tool-choice/mcp-contract.approved.json"), approved,
                StandardCopyOption.REPLACE_EXISTING);

        assertThatThrownBy(() -> assertThat(contract).matchesApproved("mcp-contract"))
                .hasMessageStartingWith("MCP contract differs from " + approved + " (1 change)\n"
                        + "tool 'refund_ticket': description changed\n"
                        + "  - " + ClubMcpServer.REFUND + "\n"
                        + "  + " + StaleApprovalTest.FAQ + "\n");

        assertThat(Files.readString(Path.of(DIR, "mcp-contract.received.json"))).contains("most requests are answered there");
        assertThat(Files.readString(approved)).doesNotContain("most requests are answered there");
    }
}
