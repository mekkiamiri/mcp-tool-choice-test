package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class CassetteTest {

    static final String PROMPT = "I am sick, I will not come on Saturday. Ticket B-2026-0042.";
    static final Catalog V1 = new Catalog(List.of(new ToolDescriptor("refund_ticket", "Refunds a ticket.", "{}"),
            new ToolDescriptor("ticket_info", "Shows a ticket.", "{}")));
    static final Catalog V3 = new Catalog(List.of(new ToolDescriptor("refund_ticket", "Refunds a ticket. FAQ first.", "{}"),
            new ToolDescriptor("ticket_info", "Shows a ticket.", "{}"), new ToolDescriptor("faq", "FAQ.", "{}")));
    static final String HAIKU = "claude-haiku-5-5";
    static final String SYSTEM = Hashing.sha256("You are the ticketing assistant.");
    static final Choice REFUND = Choice.tool("refund_ticket", Map.of("ticket", "B-2026-0042"));
    static final Choice NONE = Choice.none("See the FAQ.");

    static Cassette recorded() {
        return Cassette.empty().with("sick", new Recording(PROMPT, LocalDate.of(2026, 12, 19), HAIKU,
                V1.fingerprint(), SYSTEM, List.of(REFUND, NONE, REFUND), new Usage(300, 30)));
    }

    @Test
    void replay_returns_the_first_choices_in_recorded_order() {
        assertThat(recorded().replay("sick", PROMPT, HAIKU, V1.fingerprint(), SYSTEM, 2)).containsExactly(REFUND, NONE);
        assertThat(recorded().replay("sick", PROMPT, HAIKU, V1.fingerprint(), SYSTEM, 3)).containsExactly(REFUND, NONE, REFUND);
    }

    @Test
    void an_absent_case_is_a_missing_recording() {
        assertThatThrownBy(() -> recorded().replay("hello", "Hello!", HAIKU, V1.fingerprint(), SYSTEM, 1))
                .isInstanceOfSatisfying(ToolChoiceCassetteException.class, e -> {
                    assertThat(e.code()).isEqualTo(ToolChoiceCassetteException.Code.MISSING_RECORDING);
                    assertThat(e.caseId()).isEqualTo("hello");
                    assertThat(e.changes()).isEmpty();
                })
                .hasMessage("[MISSING_RECORDING] no recording for case 'hello': run with -Dtoolchoice.mode=auto "
                        + "on a workstation, review the cassette and commit it");
    }

    @Test
    void a_changed_catalog_is_a_stale_cassette_that_names_the_changed_tools() {
        assertThatThrownBy(() -> recorded().replay("sick", PROMPT, HAIKU, V3.fingerprint(), SYSTEM, 3))
                .isInstanceOfSatisfying(ToolChoiceCassetteException.class, e -> {
                    assertThat(e.code()).isEqualTo(ToolChoiceCassetteException.Code.STALE_CASSETTE);
                    assertThat(e.changes()).containsExactly("tool 'faq' appeared",
                            "definition of 'refund_ticket' changed (description or input schema)");
                })
                .hasMessage("[STALE_CASSETTE] stale cassette for case 'sick': tool 'faq' appeared; definition of "
                        + "'refund_ticket' changed (description or input schema). Run with -Dtoolchoice.mode=record, "
                        + "review the diff and commit it. Any change, even a neutral one, makes a recording stale.");
    }

    @Test
    void a_changed_system_prompt_is_a_stale_cassette_too() {
        assertThatThrownBy(() -> recorded().replay("sick", PROMPT, HAIKU, V1.fingerprint(), Hashing.sha256("other"), 3))
                .isInstanceOfSatisfying(ToolChoiceCassetteException.class, e -> {
                    assertThat(e.code()).isEqualTo(ToolChoiceCassetteException.Code.STALE_CASSETTE);
                    assertThat(e.changes()).containsExactly("system prompt changed");
                });
    }

    @Test
    void another_model_is_a_stale_cassette() {
        assertThatThrownBy(() -> recorded().replay("sick", PROMPT, "claude-sonnet-5", V1.fingerprint(), SYSTEM, 3))
                .isInstanceOfSatisfying(ToolChoiceCassetteException.class, e -> {
                    assertThat(e.code()).isEqualTo(ToolChoiceCassetteException.Code.STALE_CASSETTE);
                    assertThat(e.changes()).containsExactly("model changed: recorded 'claude-haiku-5-5', now 'claude-sonnet-5'");
                });
    }

    @Test
    void catalog_and_system_prompt_changes_are_both_reported() {
        assertThatThrownBy(() -> recorded().replay("sick", PROMPT, HAIKU, V3.fingerprint(), Hashing.sha256("other"), 3))
                .isInstanceOfSatisfying(ToolChoiceCassetteException.class,
                        e -> assertThat(e.changes()).hasSize(3).endsWith("system prompt changed"));
        assertThatThrownBy(() -> recorded().replay("sick", PROMPT, "other", V3.fingerprint(), SYSTEM, 3))
                .isInstanceOfSatisfying(ToolChoiceCassetteException.class,
                        e -> assertThat(e.changes()).hasSize(3).startsWith("model changed: recorded 'claude-haiku-5-5', now 'other'"));
    }

    @Test
    void a_new_prompt_text_for_the_same_id_is_a_prompt_change() {
        assertThatThrownBy(() -> recorded().replay("sick", "I am ill.", HAIKU, V1.fingerprint(), SYSTEM, 1))
                .isInstanceOfSatisfying(ToolChoiceCassetteException.class,
                        e -> assertThat(e.code()).isEqualTo(ToolChoiceCassetteException.Code.PROMPT_CHANGED))
                .hasMessage("[PROMPT_CHANGED] the prompt of case 'sick' changed since it was recorded: recorded \""
                        + PROMPT + "\", now \"I am ill.\". Run with -Dtoolchoice.mode=record, review and commit.");
    }

    @Test
    void more_trials_than_recorded_choices_is_refused() {
        assertThatThrownBy(() -> recorded().replay("sick", PROMPT, HAIKU, V1.fingerprint(), SYSTEM, 4))
                .isInstanceOfSatisfying(ToolChoiceCassetteException.class,
                        e -> assertThat(e.code()).isEqualTo(ToolChoiceCassetteException.Code.NOT_ENOUGH_TRIALS))
                .hasMessage("[NOT_ENOUGH_TRIALS] case 'sick' has 3 recorded choices, the test asks for 4: run with "
                        + "-Dtoolchoice.mode=record, review and commit.");
    }

    @Test
    void problem_is_empty_for_a_fresh_recording() {
        assertThat(recorded().problem("sick", PROMPT, HAIKU, V1.fingerprint(), SYSTEM, 3)).isEmpty();
        assertThat(recorded().problem("other", PROMPT, HAIKU, V1.fingerprint(), SYSTEM, 3)).get()
                .extracting(ToolChoiceCassetteException::code)
                .isEqualTo(ToolChoiceCassetteException.Code.MISSING_RECORDING);
    }

    @Test
    void with_adds_or_replaces_a_case_and_keeps_the_original_unchanged() {
        Cassette original = recorded();
        Recording other = new Recording("Hello!", LocalDate.of(2026, 12, 20), HAIKU, V1.fingerprint(), SYSTEM, List.of(NONE),
                Usage.UNKNOWN);

        Cassette next = original.with("hello", other).with("sick", other);

        assertThat(original.cases()).containsOnlyKeys("sick");
        assertThat(next.cases().keySet()).containsExactly("hello", "sick");
        assertThat(next.cases().get("sick")).isEqualTo(other);
        assertThat(next.cases()).isUnmodifiable();
    }

    @Test
    void a_recording_copies_its_choices() {
        java.util.List<Choice> choices = new java.util.ArrayList<>(List.of(NONE));
        Recording recording = new Recording("p", LocalDate.of(2026, 1, 1), HAIKU, V1.fingerprint(), SYSTEM, choices, null);
        choices.add(REFUND);

        assertThat(recording.choices()).containsExactly(NONE).isUnmodifiable();
        assertThat(recording.usage()).isEqualTo(Usage.UNKNOWN);
    }

    @Test
    void usage_adds_up() {
        assertThat(new Usage(10, 2).plus(new Usage(5, 1))).isEqualTo(new Usage(15, 3));
        assertThat(Usage.UNKNOWN).isEqualTo(new Usage(0, 0));
    }
}
