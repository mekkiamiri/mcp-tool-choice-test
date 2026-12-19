package io.github.mekkiamiri.toolchoice.contract;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.assertj.core.api.AbstractAssert;

public final class McpContractAssert extends AbstractAssert<McpContractAssert, McpContract> {

    private static final String HOW = "approve: review the received file, then rename it over the approved one, "
            + "or run with -Dmcpcontract.approve=true (never under CI)";
    private static final String IGNORED = "approval requested with -Dmcpcontract.approve=true, ignored under CI\n";

    private final ApprovalSettings settings;

    McpContractAssert(McpContract actual, ApprovalSettings settings) {
        super(actual, McpContractAssert.class);
        this.settings = settings;
    }

    public McpContractAssert using(ApprovalSettings settings) {
        return new McpContractAssert(actual, settings);
    }

    public McpContractAssert matchesApprovedContract(String approved) {
        return matchesApprovedContract(Path.of(approved));
    }

    public McpContractAssert matchesApprovedContract(Path contract) {
        isNotNull();
        Path approved = settings.resolve(contract);
        Path received = ApprovalSettings.received(approved);
        if (settings.approve() && !settings.ci()) {
            write(approved, actual.toJson());
            delete(received);
            return myself;
        }
        String ignored = settings.approve() ? IGNORED : "";
        if (!Files.exists(approved)) {
            write(received, actual.toJson());
            throw new AssertionError("no approved MCP contract at " + approved + "\nreceived: " + received + "\n"
                    + ignored + HOW);
        }
        McpContract expected = McpContract.parse(read(approved));
        List<String> changes = actual.differencesFrom(expected);
        if (changes.isEmpty() && !actual.equals(expected)) {
            changes = List.of("contract changed outside the compared elements (two elements share a name or URI)");
        }
        if (changes.isEmpty()) {
            delete(received);
            return myself;
        }
        write(received, actual.toJson());
        throw new AssertionError("MCP contract differs from " + approved + " (" + changes.size()
                + (changes.size() == 1 ? " change)\n" : " changes)\n") + String.join("\n", changes) + "\n"
                + "received: " + received + "\n" + fingerprints(expected) + "\n" + ignored + HOW);
    }

    private String fingerprints(McpContract expected) {
        String before = expected.fingerprint().shortSha();
        String now = actual.fingerprint().shortSha();
        if (before.equals(now)) {
            return "catalog fingerprint: " + now + ", tools unchanged";
        }
        return "catalog fingerprint: approved " + before + ", now " + now + ": tool-choice cassettes recorded against "
                + before + " are stale";
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read the approved MCP contract " + file, e);
        }
    }

    private static void write(Path file, String content) {
        try {
            Path parent = file.toAbsolutePath().getParent();
            Files.createDirectories(parent);
            Files.writeString(file, content);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write " + file, e);
        }
    }

    private static void delete(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot delete " + file, e);
        }
    }
}
