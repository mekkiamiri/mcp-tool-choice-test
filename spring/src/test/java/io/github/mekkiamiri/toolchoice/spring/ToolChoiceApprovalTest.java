package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.mekkiamiri.toolchoice.core.ApprovedChoices;
import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ChoiceModel;
import io.github.mekkiamiri.toolchoice.core.Hashing;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import io.github.mekkiamiri.toolchoice.core.Usage;

class ToolChoiceApprovalTest {

    static final ToolDescriptor INFO = new ToolDescriptor("ticket_info", "Shows a ticket.", "{}");
    static final Catalog CATALOG = new Catalog(List.of(new ToolDescriptor("refund_ticket", "Refunds a ticket.", "{}"), INFO));
    static final Catalog CHANGED = new Catalog(List.of(new ToolDescriptor("refund_ticket",
            "Refunds a ticket. Read the FAQ first.", "{}"), INFO));
    static final Choice REFUND = Choice.tool("refund_ticket", Map.of("ticket", "B-2026-0042"));
    static final String SYSTEM = "You are the ticket office assistant.";
    static final String METHOD = "a_sick_supporter_is_refunded";

    @TempDir
    Path dir;

    Path approved() {
        return dir.resolve("ToolChoiceApprovalTest." + METHOD + ".approved.json");
    }

    Path received() {
        return dir.resolve("ToolChoiceApprovalTest." + METHOD + ".received.json");
    }

    ToolChoiceTester tester(String mode, String model, boolean ci, Catalog catalog, ChoiceModel choiceModel) {
        ToolChoiceTester tester = new ToolChoiceTester(new ToolChoiceProperties(mode, model, SYSTEM, 3, dir, ci),
                () -> catalog, () -> choiceModel);
        tester.start(ToolChoiceApprovalTest.class, METHOD);
        return tester;
    }

    void record(Choice... choices) {
        ToolChoiceTester tester = tester("record", null, false, CATALOG, new ScriptedChoiceModel("claude-haiku-5-5", choices));
        tester.prompt("I am sick.").result();
        tester.finish();
    }

    @Test
    void record_writes_the_approved_file_with_one_entry_per_prompt_of_the_method() {
        ScriptedChoiceModel model = new ScriptedChoiceModel("claude-haiku-5-5", REFUND, Choice.none("Hi."));
        ToolChoiceTester tester = tester("record", null, false, CATALOG, model);

        tester.prompt("I am sick.").result();
        tester.prompt("Hello!").trials(2).result();

        ApprovedChoices file = ApprovedChoices.read(approved()).orElseThrow();
        assertThat(model.calls).hasSize(5);
        assertThat(file.model()).isEqualTo("claude-haiku-5-5");
        assertThat(file.system()).isEqualTo(Hashing.sha256(SYSTEM));
        assertThat(file.catalog()).isEqualTo(CATALOG.fingerprint());
        assertThat(file.entries()).containsOnlyKeys("1", "2");
        assertThat(file.entries().get("1").prompt()).isEqualTo("I am sick.");
        assertThat(file.entries().get("1").choices()).containsExactly(REFUND, Choice.none("Hi."), REFUND);
        assertThat(file.entries().get("1").usage()).isEqualTo(new Usage(300, 30));
        assertThat(file.entries().get("2").choices()).hasSize(2);
    }

    @Test
    void replay_gives_back_the_approved_choices_without_calling_the_model() {
        record(REFUND, Choice.none("Hi."));
        ScriptedChoiceModel model = new ScriptedChoiceModel("claude-haiku-5-5", Choice.none("never"));

        ToolChoiceResult result = tester("replay", null, false, CATALOG, model).prompt("I am sick.").result();

        assertThat(result.choices()).containsExactly(REFUND, Choice.none("Hi."), REFUND);
        assertThat(result.mode()).isEqualTo("replay");
        assertThat(result.model()).isEqualTo("claude-haiku-5-5");
        assertThat(result.usage()).isEqualTo(Usage.UNKNOWN);
        assertThat(model.calls).isEmpty();
        assertThat(received()).doesNotExist();
    }

    @Test
    void replay_without_any_model_uses_the_approved_model() {
        record(REFUND);

        ToolChoiceResult result = tester("replay", null, false, CATALOG, null).prompt("I am sick.").result();

        assertThat(result.model()).isEqualTo("claude-haiku-5-5");
        assertThat(result.choices()).hasSize(3);
    }

    @Test
    void a_changed_tool_fails_the_replay_names_only_that_tool_and_writes_the_received_file() throws Exception {
        record(REFUND);
        String before = Files.readString(approved());

        assertThatThrownBy(() -> tester("replay", null, false, CHANGED, null).prompt("I am sick.").result())
                .isInstanceOf(AssertionError.class)
                .hasMessage("approved choices do not match for case 'ToolChoiceApprovalTest." + METHOD + " #1': "
                        + "tool 'refund_ticket': description or input schema changed\n"
                        + "approved file: " + approved() + "\n"
                        + "received file: " + received() + "\n"
                        + "run with toolchoice.mode=record, review the diff, commit");

        ApprovedChoices file = ApprovedChoices.read(received()).orElseThrow();
        assertThat(file.catalog()).isEqualTo(CHANGED.fingerprint());
        assertThat(file.entries().get("1").prompt()).isEqualTo("I am sick.");
        assertThat(file.entries().get("1").choices()).isEmpty();
        assertThat(Files.readString(approved())).isEqualTo(before);
    }

    @Test
    void every_failing_entry_of_the_method_lands_in_the_received_file() {
        record(REFUND);
        ToolChoiceTester tester = tester("replay", null, false, CHANGED, null);

        assertThatThrownBy(() -> tester.prompt("I am sick.").result()).isInstanceOf(AssertionError.class);
        assertThatThrownBy(() -> tester.prompt("Hello!").result()).hasMessageContaining(" #2': no approved entry");

        assertThat(ApprovedChoices.read(received()).orElseThrow().entries()).containsOnlyKeys("1", "2");
    }

    @Test
    void a_missing_file_fails_as_no_approved_entry_and_writes_the_received_file() {
        assertThatThrownBy(() -> tester("replay", null, false, CATALOG, null).prompt("I am sick.").result())
                .hasMessageContaining("#1': no approved entry\n");

        assertThat(received()).exists();
        assertThat(approved()).doesNotExist();
    }

    @Test
    void the_configured_model_is_compared_with_the_approved_one() {
        record(REFUND);

        assertThatThrownBy(() -> tester("replay", "claude-sonnet-5-5", false, CATALOG, null).prompt("I am sick.").result())
                .hasMessageContaining("': model changed: claude-haiku-5-5 -> claude-sonnet-5-5\n");
    }

    @Test
    void the_model_of_the_context_is_compared_with_the_approved_one() {
        record(REFUND);

        assertThatThrownBy(() -> tester("replay", null, false, CATALOG, new ScriptedChoiceModel("gpt-x", REFUND))
                .prompt("I am sick.").result())
                .hasMessageContaining("': model changed: claude-haiku-5-5 -> gpt-x\n");
    }

    @Test
    void several_changes_are_listed_together() {
        record(REFUND);

        assertThatThrownBy(() -> tester("replay", null, false, CHANGED, null).prompt("I am ill.").result())
                .hasMessageContaining("': tool 'refund_ticket': description or input schema changed; prompt changed\n");
    }

    @Test
    void under_ci_the_received_file_is_still_written_and_the_approved_file_never() {
        assertThatThrownBy(() -> tester("replay", null, true, CATALOG, null).prompt("I am sick.").result())
                .isInstanceOf(AssertionError.class);

        assertThat(received()).exists();
        assertThat(approved()).doesNotExist();
    }

    @Test
    void record_writes_the_file_even_when_the_threshold_then_fails() {
        ToolChoiceTester tester = tester("record", null, false, CATALOG,
                new ScriptedChoiceModel("claude-haiku-5-5", Choice.none("No.")));

        assertThatThrownBy(() -> new ToolChoiceAssert(tester.prompt("I am sick.").result()).calls("refund_ticket")
                .atLeast(2)).hasMessageContaining("actual  : 0 out of 3");

        assertThat(ApprovedChoices.read(approved()).orElseThrow().entries().get("1").choices()).hasSize(3);
    }

    @Test
    void record_removes_the_received_file_and_drops_entries_of_older_recordings() {
        ToolChoiceTester first = tester("record", null, false, CATALOG, new ScriptedChoiceModel("m", REFUND));
        first.prompt("a").result();
        first.prompt("b").result();
        first.finish();
        assertThatThrownBy(() -> tester("replay", null, false, CHANGED, null).prompt("a").result())
                .isInstanceOf(AssertionError.class);

        record(REFUND);

        assertThat(received()).doesNotExist();
        assertThat(ApprovedChoices.read(approved()).orElseThrow().entries()).containsOnlyKeys("1");
    }

    @Test
    void a_successful_replay_of_the_first_entry_removes_an_old_received_file() {
        record(REFUND);
        assertThatThrownBy(() -> tester("replay", null, false, CHANGED, null).prompt("I am sick.").result())
                .isInstanceOf(AssertionError.class);

        ToolChoiceTester tester = tester("replay", null, false, CATALOG, null);
        tester.prompt("I am sick.").result();

        assertThat(received()).doesNotExist();
    }

    @Test
    void one_test_method_records_with_one_system_prompt() {
        ToolChoiceTester tester = tester("record", null, false, CATALOG, new ScriptedChoiceModel("m", REFUND));
        tester.prompt("a").result();

        assertThatIllegalStateException().isThrownBy(() -> tester.prompt("b").system("Be brief.").result())
                .withMessage("one approved file per test method holds one system prompt: split 'ToolChoiceApprovalTest."
                        + METHOD + "' into one method per system prompt");
    }
}
