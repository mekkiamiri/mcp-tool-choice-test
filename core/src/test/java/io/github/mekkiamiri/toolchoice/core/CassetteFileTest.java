package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.JsonNode;

class CassetteFileTest {

    @TempDir
    Path folder;

    static final Catalog CATALOG = new Catalog(List.of(new ToolDescriptor("refund_ticket", "Refunds a ticket.",
            "{\"type\":\"object\",\"properties\":{\"ticket\":{\"type\":\"string\"}}}")));
    static final String SYSTEM = Hashing.sha256("system");

    static Cassette cassette() {
        Map<String, Object> arguments = new LinkedHashMap<>();
        arguments.put("ticket", "B-2026-0042");
        arguments.put("seats", 2);
        arguments.put("options", Map.of("express", true));
        return Cassette.empty().with("sick", new Recording("I am sick.", LocalDate.of(2026, 12, 19), "claude-haiku-5-5",
                CATALOG.fingerprint(), SYSTEM, List.of(Choice.tool("refund_ticket", arguments), Choice.none("See the FAQ.")),
                new Usage(5120, 410)));
    }

    @Test
    void an_absent_file_reads_as_an_empty_cassette() {
        assertThat(new CassetteFile(folder.resolve("Absent.haiku.json")).read().cases()).isEmpty();
    }

    @Test
    void a_written_cassette_reads_back_identical() {
        CassetteFile file = new CassetteFile(folder.resolve("sub/dir/ClubTest.haiku.json"));

        file.write(cassette());

        assertThat(file.read()).isEqualTo(cassette());
    }

    @Test
    void the_file_holds_decisions_only_in_a_reviewable_format() throws Exception {
        CassetteFile file = new CassetteFile(folder.resolve("ClubTest.haiku.json"));
        file.write(cassette());

        String text = Files.readString(file.path());
        JsonNode root = Json.MAPPER.readTree(text);
        JsonNode sick = root.path("cases").path("sick");

        assertThat(text).endsWith("}\n").contains("\n  \"cases\"");
        assertThat(root.path("format").asInt()).isEqualTo(1);
        assertThat(root.propertyNames()).containsExactly("cases", "format");
        assertThat(sick.propertyNames()).containsExactlyInAnyOrder("prompt", "recordedAt", "model", "catalog",
                "systemPromptSha256", "choices", "usage");
        assertThat(sick.path("recordedAt").asString()).isEqualTo("2026-12-19");
        assertThat(sick.path("catalog").path("sha256").asString()).isEqualTo(CATALOG.fingerprint().sha256());
        assertThat(sick.path("catalog").path("tools").path("refund_ticket").asString())
                .isEqualTo(CATALOG.fingerprint().tools().get("refund_ticket"));
        assertThat(sick.path("choices").get(0).path("tool").asString()).isEqualTo("refund_ticket");
        assertThat(sick.path("choices").get(1).path("tool").isNull()).isTrue();
        assertThat(sick.path("choices").get(1).path("text").asString()).isEqualTo("See the FAQ.");
        assertThat(sick.path("choices").get(0).has("text")).isFalse();
        assertThat(sick.path("choices").get(1).has("arguments")).isFalse();
        assertThat(sick.path("usage").path("inputTokens").asLong()).isEqualTo(5120);
        assertThat(sick.path("usage").path("outputTokens").asLong()).isEqualTo(410);
    }

    @Test
    void a_file_from_a_future_format_is_refused() throws Exception {
        Path path = folder.resolve("Future.json");
        Files.writeString(path, "{\"format\":2,\"cases\":{}}");

        assertThatIllegalStateException().isThrownBy(() -> new CassetteFile(path).read())
                .withMessage("unsupported cassette format 2 in " + path + " (this version reads format 1)");
    }

    @Test
    void a_file_without_usage_reads_with_unknown_usage() throws Exception {
        Path path = folder.resolve("NoUsage.json");
        Files.writeString(path, """
                {"format":1,"cases":{"hello":{"prompt":"Hello!","recordedAt":"2026-12-19","model":"m",
                "catalog":{"sha256":"%s","tools":{}},"systemPromptSha256":"%s","choices":[{"tool":null,"text":"Hi"}]}}}
                """.formatted("a".repeat(64), SYSTEM));

        Recording hello = new CassetteFile(path).read().cases().get("hello");

        assertThat(hello.usage()).isEqualTo(Usage.UNKNOWN);
        assertThat(hello.choices()).containsExactly(Choice.none("Hi"));
        assertThat(hello.catalog().tools()).isEmpty();
    }

    @Test
    void the_received_file_sits_next_to_the_cassette() {
        assertThat(new CassetteFile(folder.resolve("ClubTest.haiku.json")).receivedPath())
                .isEqualTo(folder.resolve("ClubTest.haiku.received.json"));
        assertThat(new CassetteFile(folder.resolve("noextension")).receivedPath())
                .isEqualTo(folder.resolve("noextension.received.json"));
    }

    @Test
    void the_received_file_holds_the_current_catalog_and_every_stale_case() throws Exception {
        CassetteFile file = new CassetteFile(folder.resolve("x/ClubTest.haiku.json"));

        file.writeReceived(CATALOG, SYSTEM, "sick", List.of("definition of 'refund_ticket' changed (description or input schema)"));
        file.writeReceived(CATALOG, SYSTEM, "hello", List.of("system prompt changed"));

        JsonNode root = Json.MAPPER.readTree(Files.readString(file.receivedPath()));
        assertThat(root.propertyNames()).containsExactly("catalog", "format", "staleCases", "systemPromptSha256", "tools");
        assertThat(root.path("catalog").path("sha256").asString()).isEqualTo(CATALOG.fingerprint().sha256());
        assertThat(root.path("tools").get(0).path("name").asString()).isEqualTo("refund_ticket");
        assertThat(root.path("tools").get(0).path("description").asString()).isEqualTo("Refunds a ticket.");
        assertThat(root.path("tools").get(0).path("inputSchema").path("properties").has("ticket")).isTrue();
        assertThat(root.path("systemPromptSha256").asString()).isEqualTo(SYSTEM);
        assertThat(root.path("staleCases").propertyNames()).containsExactly("hello", "sick");
        assertThat(root.path("staleCases").path("hello").get(0).asString()).isEqualTo("system prompt changed");
    }
}
