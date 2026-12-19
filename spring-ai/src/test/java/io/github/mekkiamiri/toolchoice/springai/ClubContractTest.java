package io.github.mekkiamiri.toolchoice.springai;

import static io.github.mekkiamiri.toolchoice.contract.McpContractAssertions.assertThat;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import io.github.mekkiamiri.toolchoice.springai.club.ClubMcpServer;

@SpringBootTest(classes = ClubMcpServer.class, webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = "server.port=47423")
class ClubContractTest {

    @Test
    void the_club_server_matches_its_approved_contract() {
        assertThat(URI.create("http://localhost:47423/mcp")).matchesApprovedContract("mcp-contract.json");
    }
}
