package io.github.mekkiamiri.toolchoice.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class McpContractAssertTest {

    static final McpContract APPROVED = McpContract.parse("""
            {"tools":[{"name":"refund_ticket","description":"Refunds a ticket."},{"name":"ticket_info"}]}""");
    static final McpContract CHANGED = McpContract.parse("""
            {"tools":[{"name":"refund_ticket","description":"Refunds a ticket. Check it first."},{"name":"ticket_info"}]}""");
    static final String HOW = "approve: review the received file, then rename it over the approved one, "
            + "or run with -Dmcpcontract.approve=true (never under CI)";

    @TempDir
    Path dir;

    ApprovalSettings local() {
        return new ApprovalSettings(dir, false, false);
    }

    Path approved() throws IOException {
        Path approved = dir.resolve("mcp-contract.json");
        Files.writeString(approved, APPROVED.toJson());
        return approved;
    }

    @Test
    void the_same_contract_passes_and_removes_a_leftover_received_file() throws IOException {
        approved();
        Files.writeString(dir.resolve("mcp-contract.received.json"), "old");

        McpContractAssertions.assertThat(APPROVED).using(local()).matchesApprovedContract("mcp-contract.json");

        assertThat(dir.resolve("mcp-contract.received.json")).doesNotExist();
    }

    @Test
    void a_difference_writes_the_received_file_and_fails_with_the_diff() throws IOException {
        Path approved = approved();
        Path received = dir.resolve("mcp-contract.received.json");

        assertThatThrownBy(() -> McpContractAssertions.assertThat(CHANGED).using(local()).matchesApprovedContract(approved))
                .isInstanceOf(AssertionError.class)
                .hasMessage("MCP contract differs from " + approved + " (1 change)\n"
                        + "tool 'refund_ticket': description changed\n"
                        + "  - Refunds a ticket.\n"
                        + "  + Refunds a ticket. Check it first.\n"
                        + "received: " + received + "\n"
                        + "catalog fingerprint: approved " + APPROVED.fingerprint().shortSha() + ", now "
                        + CHANGED.fingerprint().shortSha() + ": tool-choice cassettes recorded against "
                        + APPROVED.fingerprint().shortSha() + " are stale\n"
                        + HOW);
        assertThat(received).hasContent(CHANGED.toJson().stripTrailing());
        assertThat(Files.readString(received)).isEqualTo(CHANGED.toJson());
        assertThat(Files.readString(approved)).isEqualTo(APPROVED.toJson());
    }

    @Test
    void several_changes_are_counted_and_unchanged_tools_keep_the_fingerprint() throws IOException {
        Path approved = approved();
        McpContract withPrompts = McpContract.parse("""
                {"tools":[{"name":"refund_ticket","description":"Refunds a ticket."},{"name":"ticket_info"}],
                 "prompts":[{"name":"welcome"},{"name":"apology"}]}""");

        assertThatThrownBy(() -> McpContractAssertions.assertThat(withPrompts).using(local()).matchesApprovedContract(approved))
                .hasMessage("MCP contract differs from " + approved + " (2 changes)\n"
                        + "prompt 'apology' added\n"
                        + "prompt 'welcome' added\n"
                        + "received: " + dir.resolve("mcp-contract.received.json") + "\n"
                        + "catalog fingerprint: " + APPROVED.fingerprint().shortSha() + ", tools unchanged\n"
                        + HOW);
    }

    @Test
    void elements_sharing_a_name_still_fail_when_they_change() throws IOException {
        Path approved = dir.resolve("dup.json");
        Files.writeString(approved, "{\"prompts\":[{\"name\":\"a\",\"description\":\"x\"},{\"name\":\"a\",\"description\":\"y\"}]}");
        McpContract now = McpContract.parse("{\"prompts\":[{\"name\":\"a\",\"description\":\"y\"},{\"name\":\"a\",\"description\":\"y\"}]}");

        assertThatThrownBy(() -> McpContractAssertions.assertThat(now).using(local()).matchesApprovedContract(approved))
                .hasMessageStartingWith("MCP contract differs from " + approved + " (1 change)\n"
                        + "contract changed outside the compared elements (two elements share a name or URI)\n");
    }

    @Test
    void a_missing_approved_file_writes_the_received_file_and_fails() {
        Path received = dir.resolve("mcp-contract.received.json");

        assertThatThrownBy(() -> McpContractAssertions.assertThat(APPROVED).using(local())
                .matchesApprovedContract("mcp-contract.json"))
                .isInstanceOf(AssertionError.class)
                .hasMessage("no approved MCP contract at " + dir.resolve("mcp-contract.json") + "\n"
                        + "received: " + received + "\n" + HOW);
        assertThat(received).exists();
        assertThat(dir.resolve("mcp-contract.json")).doesNotExist();
    }

    @Test
    void approving_locally_writes_the_approved_file_and_removes_the_received_one() throws IOException {
        Path approved = approved();
        Files.writeString(dir.resolve("mcp-contract.received.json"), "old");

        McpContractAssertions.assertThat(CHANGED).using(new ApprovalSettings(dir, true, false))
                .matchesApprovedContract(approved);

        assertThat(Files.readString(approved)).isEqualTo(CHANGED.toJson());
        assertThat(dir.resolve("mcp-contract.received.json")).doesNotExist();
    }

    @Test
    void approving_creates_missing_directories() {
        Path approved = dir.resolve("nested/deeper/mcp-contract.json");

        McpContractAssertions.assertThat(APPROVED).using(new ApprovalSettings(dir, true, false))
                .matchesApprovedContract(approved);

        assertThat(approved).exists();
    }

    @Test
    void ci_never_writes_the_approved_file_and_says_the_approval_was_ignored() throws IOException {
        Path approved = approved();

        assertThatThrownBy(() -> McpContractAssertions.assertThat(CHANGED).using(new ApprovalSettings(dir, true, true))
                .matchesApprovedContract(approved))
                .hasMessageContaining("\napproval requested with -Dmcpcontract.approve=true, ignored under CI\n" + HOW);
        assertThat(Files.readString(approved)).isEqualTo(APPROVED.toJson());
        assertThat(dir.resolve("mcp-contract.received.json")).exists();
    }

    @Test
    void ci_never_creates_a_missing_approved_file() {
        Path approved = dir.resolve("mcp-contract.json");

        assertThatThrownBy(() -> McpContractAssertions.assertThat(APPROVED).using(new ApprovalSettings(dir, true, true))
                .matchesApprovedContract(approved))
                .hasMessage("no approved MCP contract at " + approved + "\n"
                        + "received: " + dir.resolve("mcp-contract.received.json") + "\n"
                        + "approval requested with -Dmcpcontract.approve=true, ignored under CI\n" + HOW);
        assertThat(approved).doesNotExist();
    }

    @Test
    void ci_still_passes_a_matching_contract() throws IOException {
        Path approved = approved();

        McpContractAssertions.assertThat(APPROVED).using(new ApprovalSettings(dir, false, true)).matchesApprovedContract(approved);

        assertThat(dir.resolve("mcp-contract.received.json")).doesNotExist();
    }

    @Test
    void the_live_server_is_read_through_the_protocol() throws IOException {
        Path approved = approved();
        try (FakeMcpServer server = FakeMcpServer.serving(Map.of("tools/list",
                "{\"tools\":[{\"name\":\"ticket_info\"},{\"name\":\"refund_ticket\",\"description\":\"Refunds a ticket.\"}]}"))) {
            McpContractAssertions.assertThat(server.url()).matchesApprovedContract(approved.toString());
        }
    }

    @Test
    void every_passing_path_returns_the_assertion_for_chaining() throws IOException {
        Path approved = approved();
        McpContractAssert local = McpContractAssertions.assertThat(APPROVED).using(local());

        assertThat(local.matchesApprovedContract("mcp-contract.json")).isSameAs(local);
        assertThat(local.matchesApprovedContract(approved)).isSameAs(local);
        McpContractAssert approving = McpContractAssertions.assertThat(APPROVED).using(new ApprovalSettings(dir, true, false));
        assertThat(approving.matchesApprovedContract(approved)).isSameAs(approving);
    }

    @Test
    void a_null_contract_fails_like_any_assertion() {
        assertThatThrownBy(() -> McpContractAssertions.assertThat((McpContract) null).matchesApprovedContract("x.json"))
                .isInstanceOf(AssertionError.class).hasMessageContaining("Expecting actual not to be null");
    }

    @Test
    void an_unreadable_approved_file_is_reported() throws IOException {
        Path approved = Files.createDirectories(dir.resolve("mcp-contract.json"));

        assertThatThrownBy(() -> McpContractAssertions.assertThat(APPROVED).using(local()).matchesApprovedContract(approved))
                .isInstanceOf(java.io.UncheckedIOException.class).hasMessageContaining(approved.toString());
    }
}
