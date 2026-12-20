package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.mekkiamiri.toolchoice.contract.McpContract;

class McpContractTesterTest {

    static final McpContract APPROVED = McpContract.parse(
            "{\"tools\":[{\"name\":\"refund_ticket\",\"description\":\"Refunds a ticket.\",\"inputSchema\":{\"type\":\"object\"}}]}");
    static final McpContract CHANGED = McpContract.parse(
            "{\"tools\":[{\"name\":\"refund_ticket\",\"description\":\"Refunds. Read the FAQ.\",\"inputSchema\":{\"type\":\"object\"}}]}");

    @TempDir
    Path dir;

    McpContractTester tester(String mode, McpContract contract) {
        return new McpContractTester(new ToolChoiceProperties(mode, null, null, null, dir, false), () -> contract);
    }

    Path approved() {
        return dir.resolve("mcp-contract.approved.json");
    }

    Path received() {
        return dir.resolve("mcp-contract.received.json");
    }

    @Test
    void record_writes_the_approved_contract_and_removes_the_received_one() throws Exception {
        Files.writeString(received(), "old");

        assertThat(tester("record", APPROVED)).matchesApproved("mcp-contract");

        assertThat(Files.readString(approved())).isEqualTo(APPROVED.toJson());
        assertThat(received()).doesNotExist();
    }

    @Test
    void an_equal_contract_passes_and_removes_an_old_received_file() throws Exception {
        Files.writeString(approved(), APPROVED.toJson());
        Files.writeString(received(), "old");

        assertThat(tester("replay", APPROVED)).matchesApproved("mcp-contract");

        assertThat(received()).doesNotExist();
    }

    @Test
    void a_missing_approved_contract_fails_and_writes_the_received_file() throws Exception {
        assertThatThrownBy(() -> assertThat(tester("replay", APPROVED)).matchesApproved("mcp-contract"))
                .isInstanceOf(AssertionError.class)
                .hasMessage("no approved MCP contract at " + approved() + "\nreceived file: " + received()
                        + "\nrun with toolchoice.mode=record, review the diff, commit");

        assertThat(Files.readString(received())).isEqualTo(APPROVED.toJson());
    }

    @Test
    void a_changed_description_fails_with_the_element_diff_and_the_stale_fingerprint() throws Exception {
        Files.writeString(approved(), APPROVED.toJson());

        assertThatThrownBy(() -> assertThat(tester("replay", CHANGED)).matchesApproved("mcp-contract"))
                .isInstanceOf(AssertionError.class)
                .hasMessage("MCP contract differs from " + approved() + " (1 change)\n"
                        + "tool 'refund_ticket': description changed\n"
                        + "  - Refunds a ticket.\n"
                        + "  + Refunds. Read the FAQ.\n"
                        + "received file: " + received() + "\n"
                        + "catalog fingerprint: approved " + APPROVED.fingerprint().shortSha() + ", now "
                        + CHANGED.fingerprint().shortSha() + ": approved tool choices recorded against "
                        + APPROVED.fingerprint().shortSha() + " are stale\n"
                        + "run with toolchoice.mode=record, review the diff, commit");

        assertThat(Files.readString(received())).isEqualTo(CHANGED.toJson());
        assertThat(Files.readString(approved())).isEqualTo(APPROVED.toJson());
    }

    @Test
    void two_changes_are_counted_and_unchanged_tools_keep_the_fingerprint() throws Exception {
        Files.writeString(approved(), "{\"tools\":[],\"prompts\":[{\"name\":\"a\",\"description\":\"x\"}]}");
        McpContract now = McpContract.parse("{\"tools\":[],\"prompts\":[{\"name\":\"a\",\"description\":\"y\"},{\"name\":\"b\"}]}");

        assertThatThrownBy(() -> assertThat(tester("replay", now)).matchesApproved("mcp-contract"))
                .hasMessageContaining(" (2 changes)\n")
                .hasMessageContaining("catalog fingerprint: " + now.fingerprint().shortSha() + ", tools unchanged\n");
    }

    @Test
    void a_change_the_diff_cannot_name_is_still_a_change() throws Exception {
        Files.writeString(approved(), "{\"prompts\":[{\"name\":\"a\",\"title\":\"y\"},{\"name\":\"a\",\"title\":\"y\"}]}");
        McpContract now = McpContract.parse("{\"prompts\":[{\"name\":\"a\",\"title\":\"x\"},{\"name\":\"a\",\"title\":\"y\"}]}");

        assertThatThrownBy(() -> assertThat(tester("replay", now)).matchesApproved("mcp-contract"))
                .hasMessageContaining("contract changed outside the compared elements (two elements share a name or URI)");
    }

    @Test
    void matches_approved_returns_the_assertion_in_both_states() throws Exception {
        McpContractTesterAssert recorded = tester("record", APPROVED).assertThat();
        assertThat(recorded.matchesApproved("mcp-contract")).isSameAs(recorded);

        McpContractTesterAssert replayed = tester("replay", APPROVED).assertThat();
        assertThat(replayed.matchesApproved("mcp-contract")).isSameAs(replayed);
    }

    @Test
    void the_contract_is_read_from_the_source() {
        assertThat(tester("replay", APPROVED).contract()).isEqualTo(APPROVED);
    }
}
