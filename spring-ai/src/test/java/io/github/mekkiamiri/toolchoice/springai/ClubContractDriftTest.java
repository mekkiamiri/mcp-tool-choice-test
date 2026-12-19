package io.github.mekkiamiri.toolchoice.springai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;

import io.github.mekkiamiri.toolchoice.contract.ApprovalSettings;
import io.github.mekkiamiri.toolchoice.contract.McpContract;
import io.github.mekkiamiri.toolchoice.contract.McpContractAssertions;
import io.github.mekkiamiri.toolchoice.springai.club.ClubMcpServer;

@SpringBootTest(classes = ClubMcpServer.class, webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {"server.port=47424", "club.refund-description=" + StaleCassetteTest.FAQ})
class ClubContractDriftTest {

    @TempDir
    Path dir;

    @Test
    void a_new_sentence_in_a_tool_description_fails_with_a_one_tool_diff_and_a_received_file() throws Exception {
        Path approved = dir.resolve("mcp-contract.json");
        Files.copy(Path.of("src/test/resources/mcp-contract.json"), approved);
        McpContract before = McpContract.parse(Files.readString(approved));
        McpContract now = McpContract.read(URI.create("http://localhost:47424/mcp"));

        assertThatThrownBy(() -> McpContractAssertions.assertThat(now).using(new ApprovalSettings(dir, false, true))
                .matchesApprovedContract(approved))
                .hasMessage("MCP contract differs from " + approved + " (1 change)\n"
                        + "tool 'refund_ticket': description changed\n"
                        + "  - " + ClubMcpServer.REFUND + "\n"
                        + "  + " + StaleCassetteTest.FAQ + "\n"
                        + "received: " + dir.resolve("mcp-contract.received.json") + "\n"
                        + "catalog fingerprint: approved " + before.fingerprint().shortSha() + ", now "
                        + now.fingerprint().shortSha() + ": tool-choice cassettes recorded against "
                        + before.fingerprint().shortSha() + " are stale\n"
                        + "approve: review the received file, then rename it over the approved one, "
                        + "or run with -Dmcpcontract.approve=true (never under CI)");
        assertThat(Files.readString(dir.resolve("mcp-contract.received.json"))).contains("most requests are answered there");
        assertThat(Files.readString(approved)).doesNotContain("most requests are answered there");
    }
}
