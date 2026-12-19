package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class CatalogFingerprintTest {

    static final ToolDescriptor REFUND = new ToolDescriptor("refund_ticket", "Refunds a ticket.",
            "{\"type\":\"object\",\"properties\":{\"ticket\":{\"type\":\"string\"}}}");
    static final ToolDescriptor INFO = new ToolDescriptor("ticket_info", "Shows a ticket.", "{\"type\":\"object\"}");

    @Test
    void the_fingerprint_is_a_sha256_of_names_descriptions_and_schemas() {
        CatalogFingerprint fingerprint = new Catalog(List.of(REFUND)).fingerprint();

        assertThat(fingerprint.sha256()).isEqualTo(
                Hashing.sha256("refund_ticket\u001FRefunds a ticket.\u001F" + REFUND.inputSchema() + "\u001E"));
        assertThat(fingerprint.tools()).containsExactly(Map.entry("refund_ticket",
                Hashing.sha256("refund_ticket\u001FRefunds a ticket.\u001F" + REFUND.inputSchema())));
    }

    @Test
    void a_known_text_hashes_to_its_known_sha256() {
        assertThat(Hashing.sha256("")).isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    }

    @Test
    void the_tool_order_and_the_schema_key_order_do_not_change_the_fingerprint() {
        ToolDescriptor reordered = new ToolDescriptor("refund_ticket", "Refunds a ticket.",
                "{\"properties\":{\"ticket\":{\"type\":\"string\"}},\"type\":\"object\"}");

        assertThat(new Catalog(List.of(INFO, reordered)).fingerprint())
                .isEqualTo(new Catalog(List.of(REFUND, INFO)).fingerprint());
    }

    @Test
    void a_changed_description_changes_the_global_fingerprint_and_only_that_tool_fingerprint() {
        CatalogFingerprint before = new Catalog(List.of(REFUND, INFO)).fingerprint();
        CatalogFingerprint after = new Catalog(List.of(
                new ToolDescriptor("refund_ticket", "Refunds a ticket. See the FAQ first.", REFUND.inputSchema()), INFO))
                .fingerprint();

        assertThat(after.sha256()).isNotEqualTo(before.sha256());
        assertThat(after.tools().get("ticket_info")).isEqualTo(before.tools().get("ticket_info"));
        assertThat(after.tools().get("refund_ticket")).isNotEqualTo(before.tools().get("refund_ticket"));
    }

    @Test
    void the_changes_name_the_changed_the_new_and_the_removed_tools_in_name_order() {
        CatalogFingerprint recorded = new Catalog(List.of(REFUND, INFO,
                new ToolDescriptor("buy_ticket", "Buys.", "{}"))).fingerprint();
        CatalogFingerprint current = new Catalog(List.of(new ToolDescriptor("refund_ticket", "Changed.", "{}"), INFO,
                new ToolDescriptor("faq", "FAQ.", "{}"))).fingerprint();

        assertThat(current.changesSince(recorded)).containsExactly(
                "tool 'buy_ticket' disappeared",
                "tool 'faq' appeared",
                "definition of 'refund_ticket' changed (description or input schema)");
    }

    @Test
    void identical_catalogs_have_no_change() {
        CatalogFingerprint fingerprint = new Catalog(List.of(REFUND, INFO)).fingerprint();

        assertThat(fingerprint.changesSince(fingerprint)).isEmpty();
        assertThat(fingerprint.matches(new Catalog(List.of(INFO, REFUND)).fingerprint())).isTrue();
        assertThat(fingerprint.matches(new Catalog(List.of(INFO)).fingerprint())).isFalse();
    }

    @Test
    void a_fingerprint_only_known_globally_reports_a_global_change() {
        CatalogFingerprint current = new Catalog(List.of(REFUND)).fingerprint();
        CatalogFingerprint recorded = new CatalogFingerprint("a".repeat(64), Map.of());

        assertThat(current.changesSince(recorded)).containsExactly("tool 'refund_ticket' appeared");
        assertThat(new CatalogFingerprint("b".repeat(64), Map.of()).changesSince(recorded))
                .containsExactly("catalog changed (no per-tool fingerprint recorded)");
    }

    @Test
    void the_short_form_keeps_twelve_characters() {
        CatalogFingerprint fingerprint = new CatalogFingerprint("ABCDEF0123456789".repeat(4), Map.of());

        assertThat(fingerprint.sha256()).isEqualTo("abcdef0123456789".repeat(4));
        assertThat(fingerprint.shortSha()).isEqualTo("abcdef012345");
        assertThat(fingerprint).hasToString("abcdef012345");
    }

    @Test
    void an_invalid_sha256_is_refused() {
        assertThatIllegalArgumentException().isThrownBy(() -> new CatalogFingerprint("123", Map.of()))
                .withMessage("invalid sha256: 123");
        assertThatIllegalArgumentException().isThrownBy(() -> new CatalogFingerprint(null, Map.of()))
                .withMessage("invalid sha256: null");
    }

    @Test
    void the_per_tool_map_is_sorted_and_immutable() {
        CatalogFingerprint fingerprint = new CatalogFingerprint("a".repeat(64),
                new java.util.HashMap<>(Map.of("z", "1", "a", "2")));

        assertThat(fingerprint.tools().keySet()).containsExactly("a", "z");
        assertThat(fingerprint.tools()).isUnmodifiable();
        assertThat(new CatalogFingerprint("a".repeat(64), null).tools()).isEmpty();
    }
}
