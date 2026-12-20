package io.github.mekkiamiri.toolchoice.spring.club;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import io.github.mekkiamiri.toolchoice.spring.McpContractTester;
import io.github.mekkiamiri.toolchoice.spring.McpToolChoiceTest;

@McpToolChoiceTest
class ClubContractTest {

    @Autowired
    McpContractTester contract;

    @Test
    void the_club_server_matches_its_approved_contract() {
        assertThat(contract).matchesApproved("mcp-contract");
    }
}
