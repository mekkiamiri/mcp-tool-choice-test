package io.github.mekkiamiri.toolchoice.spring;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.assertj.core.api.AbstractAssert;

import io.github.mekkiamiri.toolchoice.contract.McpContract;

public final class McpContractTesterAssert extends AbstractAssert<McpContractTesterAssert, McpContract> {

    private static final String HOW = "run with toolchoice.mode=record, review the diff, commit";

    private final ToolChoiceProperties properties;

    McpContractTesterAssert(McpContract contract, ToolChoiceProperties properties) {
        super(contract, McpContractTesterAssert.class);
        this.properties = properties;
    }

    public McpContractTesterAssert matchesApproved(String name) {
        Path approved = properties.dir().resolve(name + ".approved.json");
        Path received = properties.dir().resolve(name + ".received.json");
        if (properties.recording()) {
            write(approved, actual.toJson());
            delete(received);
            return this;
        }
        if (!Files.exists(approved)) {
            write(received, actual.toJson());
            throw new AssertionError("no approved MCP contract at " + approved + "\nreceived file: " + received + "\n" + HOW);
        }
        McpContract expected = McpContract.parse(read(approved));
        List<String> changes = actual.differencesFrom(expected);
        if (changes.isEmpty() && !actual.equals(expected)) {
            changes = List.of("contract changed outside the compared elements (two elements share a name or URI)");
        }
        if (changes.isEmpty()) {
            delete(received);
            return this;
        }
        write(received, actual.toJson());
        throw new AssertionError("MCP contract differs from " + approved + " (" + changes.size()
                + (changes.size() == 1 ? " change)\n" : " changes)\n") + String.join("\n", changes) + "\n"
                + "received file: " + received + "\n" + fingerprints(expected) + "\n" + HOW);
    }

    private String fingerprints(McpContract expected) {
        String before = expected.fingerprint().shortSha();
        String now = actual.fingerprint().shortSha();
        if (before.equals(now)) {
            return "catalog fingerprint: " + now + ", tools unchanged";
        }
        return "catalog fingerprint: approved " + before + ", now " + now + ": approved tool choices recorded against "
                + before + " are stale";
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + file, e);
        }
    }

    private static void write(Path file, String content) {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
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
