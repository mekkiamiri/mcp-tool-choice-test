package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.JsonNode;

class ApprovedChoicesTest {

    static final String SCHEMA = "{\"type\":\"object\",\"properties\":{\"ticket\":{\"type\":\"string\"}}}";
    static final ToolDescriptor REFUND = new ToolDescriptor("refund_ticket", "Refunds a ticket.", SCHEMA);
    static final ToolDescriptor INFO = new ToolDescriptor("ticket_info", "Shows a ticket.", SCHEMA);
    static final Catalog CATALOG = new Catalog(List.of(REFUND, INFO));
    static final String SYSTEM = "You are the ticket office assistant.";
    static final String MODEL = "claude-haiku-5-5";
    static final String SICK = "I am sick.";

    @TempDir
    Path folder;

    static ApprovedChoices approved() {
        Map<String, Object> arguments = new LinkedHashMap<>();
        arguments.put("ticket", "B-2026-0042");
        arguments.put("seats", 2);
        return ApprovedChoices.of(MODEL, SYSTEM, CATALOG)
                .with("1", new ApprovedChoices.Entry(SICK, List.of(Choice.tool("refund_ticket", arguments),
                        Choice.none("See the FAQ.")), new Usage(5120, 41)));
    }

    @Test
    void the_file_level_fields_are_the_model_the_system_fingerprint_and_the_catalog_fingerprints() {
        ApprovedChoices approved = approved();

        assertThat(approved.model()).isEqualTo(MODEL);
        assertThat(approved.system()).isEqualTo(Hashing.sha256(SYSTEM));
        assertThat(approved.catalog()).isEqualTo(CATALOG.fingerprint());
        assertThat(approved.entries()).containsOnlyKeys("1");
    }

    @Test
    void the_json_has_format_2_and_one_object_per_entry() {
        JsonNode root = Json.MAPPER.readTree(approved().toJson());

        assertThat(root.path("format").asInt()).isEqualTo(2);
        assertThat(root.path("model").asString()).isEqualTo(MODEL);
        assertThat(root.path("system").asString()).isEqualTo(Hashing.sha256(SYSTEM));
        assertThat(root.path("catalog").asString()).isEqualTo(CATALOG.fingerprint().sha256());
        assertThat(root.path("tools").path("refund_ticket").asString())
                .isEqualTo(CATALOG.fingerprint().tools().get("refund_ticket"));
        JsonNode entry = root.path("entries").path("1");
        assertThat(entry.path("prompt").asString()).isEqualTo(SICK);
        assertThat(entry.path("choices").get(0).path("tool").asString()).isEqualTo("refund_ticket");
        assertThat(entry.path("choices").get(0).path("arguments").path("seats").asInt()).isEqualTo(2);
        assertThat(entry.path("choices").get(1).path("tool").isNull()).isTrue();
        assertThat(entry.path("choices").get(1).path("text").asString()).isEqualTo("See the FAQ.");
        assertThat(entry.path("usage").path("inputTokens").asLong()).isEqualTo(5120);
        assertThat(entry.path("usage").path("outputTokens").asLong()).isEqualTo(41);
    }

    @Test
    void the_json_is_pretty_sorted_and_ends_with_a_new_line() {
        String json = approved().toJson();

        assertThat(json).startsWith("{\n  \"catalog\"").endsWith("}\n");
        assertThat(json).isEqualTo(approved().toJson());
    }

    @Test
    void the_json_parses_back_to_the_same_value() {
        assertThat(ApprovedChoices.parse(approved().toJson())).isEqualTo(approved());
    }

    @Test
    void a_file_written_then_read_gives_the_same_value_and_the_same_bytes() throws Exception {
        Path file = folder.resolve("sub/ClubToolChoiceTest.a_sick_supporter_is_refunded.approved.json");

        approved().write(file);

        assertThat(ApprovedChoices.read(file)).contains(approved());
        assertThat(Files.readString(file)).isEqualTo(approved().toJson());
    }

    @Test
    void an_absent_file_reads_as_empty() {
        assertThat(ApprovedChoices.read(folder.resolve("absent.approved.json"))).isEmpty();
    }

    @Test
    void another_format_is_refused_with_the_supported_one() {
        assertThatIllegalArgumentException().isThrownBy(() -> ApprovedChoices.parse("{\"format\":1,\"cases\":{}}"))
                .withMessage("unsupported approved file format 1 (this version reads format 2)");
    }

    @Test
    void an_entry_with_equal_fingerprints_has_no_change() {
        assertThat(approved().changesFor("1", CATALOG, SYSTEM, MODEL, SICK, 2)).isEmpty();
    }

    @Test
    void a_missing_entry_is_the_only_change_reported() {
        assertThat(approved().changesFor("2", new Catalog(List.of(REFUND)), "other", "other", SICK, 2))
                .containsExactly("no approved entry");
    }

    @Test
    void a_changed_tool_is_named_alone() {
        Catalog changed = new Catalog(List.of(new ToolDescriptor("refund_ticket", "Refunds. Read the FAQ.", SCHEMA), INFO));

        assertThat(approved().changesFor("1", changed, SYSTEM, MODEL, SICK, 2))
                .containsExactly("tool 'refund_ticket': description or input schema changed");
    }

    @Test
    void added_and_removed_tools_are_named() {
        Catalog changed = new Catalog(List.of(REFUND, new ToolDescriptor("faq", "FAQ.", SCHEMA)));

        assertThat(approved().changesFor("1", changed, SYSTEM, MODEL, SICK, 2))
                .containsExactly("tool 'faq' added", "tool 'ticket_info' removed");
    }

    @Test
    void the_system_prompt_the_model_the_prompt_and_the_trials_are_named() {
        assertThat(approved().changesFor("1", CATALOG, "Be brief.", "claude-sonnet-5-5", "I am ill.", 5))
                .containsExactly("model changed: claude-haiku-5-5 -> claude-sonnet-5-5", "system prompt changed",
                        "prompt changed", "trials changed: 2 -> 5");
    }

    @Test
    void a_catalog_without_per_tool_fingerprints_reports_a_global_change() {
        ApprovedChoices old = new ApprovedChoices(MODEL, Hashing.sha256(SYSTEM),
                new CatalogFingerprint("a".repeat(64), Map.of()), approved().entries());

        assertThat(old.changesFor("1", CATALOG, SYSTEM, MODEL, SICK, 2)).containsExactly("catalog changed");
    }

    @Test
    void with_replaces_an_entry_and_keeps_the_others() {
        ApprovedChoices.Entry other = new ApprovedChoices.Entry("Hello!", List.of(Choice.none("Hi.")), Usage.UNKNOWN);

        ApprovedChoices next = approved().with("2", other).with("1", other);

        assertThat(next.entries()).containsOnlyKeys("1", "2");
        assertThat(next.entries().get("1")).isEqualTo(other);
        assertThat(approved().entries().get("1").prompt()).isEqualTo(SICK);
    }

    @Test
    void entries_are_immutable_copies() {
        ApprovedChoices.Entry entry = new ApprovedChoices.Entry(SICK, new java.util.ArrayList<>(List.of(Choice.none("x"))),
                null);

        assertThat(entry.usage()).isEqualTo(Usage.UNKNOWN);
        assertThat(entry.choices()).isUnmodifiable();
        assertThat(approved().entries()).isUnmodifiable();
    }

    @Test
    void entry_keys_sort_by_number() {
        ApprovedChoices.Entry entry = new ApprovedChoices.Entry(SICK, List.of(Choice.none("x")), Usage.UNKNOWN);
        ApprovedChoices many = ApprovedChoices.of(MODEL, SYSTEM, CATALOG);
        for (int i = 1; i <= 11; i++) {
            many = many.with(String.valueOf(i), entry);
        }

        assertThat(many.entries().keySet()).startsWith("1", "2", "3").endsWith("10", "11");
        assertThat(ApprovedChoices.parse(many.toJson()).entries().keySet()).startsWith("1", "2").endsWith("11");
    }
}
