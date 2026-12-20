package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import io.github.mekkiamiri.toolchoice.core.Usage;

class ToolChoiceTesterTest {

    static final Catalog CATALOG = new Catalog(List.of(new ToolDescriptor("refund_ticket", "Refunds a ticket.", "{}"),
            new ToolDescriptor("ticket_info", "Shows a ticket.", "{}")));
    static final Choice REFUND = Choice.tool("refund_ticket", Map.of("ticket", "B-2026-0042"));

    @TempDir
    Path dir;

    ToolChoiceTester tester(String mode, ScriptedChoiceModel model) {
        return new ToolChoiceTester(new ToolChoiceProperties(mode, null, "You are the ticket office assistant.", 3, dir, false),
                () -> CATALOG, () -> model);
    }

    @Test
    void record_asks_the_model_once_per_trial_with_the_catalog_the_system_and_the_prompt() {
        ScriptedChoiceModel model = new ScriptedChoiceModel("claude-haiku-5-5", REFUND);
        ToolChoiceTester tester = tester("record", model);
        tester.start(ToolChoiceTesterTest.class, "sick");

        ToolChoiceResult result = tester.prompt("I am sick.").result();

        assertThat(result.choices()).containsExactly(REFUND, REFUND, REFUND);
        assertThat(model.calls).hasSize(3).allSatisfy(call -> {
            assertThat(call.catalog()).isEqualTo(CATALOG);
            assertThat(call.system()).isEqualTo("You are the ticket office assistant.");
            assertThat(call.user()).isEqualTo("I am sick.");
        });
        assertThat(result.caseId()).isEqualTo("ToolChoiceTesterTest.sick #1");
        assertThat(result.prompt()).isEqualTo("I am sick.");
        assertThat(result.mode()).isEqualTo("record");
        assertThat(result.model()).isEqualTo("claude-haiku-5-5");
        assertThat(result.catalog()).isEqualTo(CATALOG.fingerprint());
        assertThat(result.usage()).isEqualTo(new Usage(300, 30));
        assertThat(result.approvedFile()).isEqualTo(dir.resolve("ToolChoiceTesterTest.sick.approved.json"));
        assertThat(result.approvedFile()).exists();
    }

    @Test
    void the_request_overrides_the_system_prompt_and_the_trials() {
        ScriptedChoiceModel model = new ScriptedChoiceModel("m", REFUND);
        ToolChoiceTester tester = tester("record", model);
        tester.start(ToolChoiceTesterTest.class, "sick");

        ToolChoiceResult result = tester.prompt("I am sick.").system("Be brief.").trials(2).result();

        assertThat(result.choices()).hasSize(2);
        assertThat(model.calls).extracting(ScriptedChoiceModel.Call::system).containsOnly("Be brief.");
    }

    @Test
    void the_entries_of_one_test_method_are_numbered_and_a_new_method_starts_again() {
        ToolChoiceTester tester = tester("record", new ScriptedChoiceModel("m", REFUND));
        tester.start(ToolChoiceTesterTest.class, "first");

        assertThat(tester.prompt("a").result().caseId()).isEqualTo("ToolChoiceTesterTest.first #1");
        assertThat(tester.prompt("b").result().caseId()).isEqualTo("ToolChoiceTesterTest.first #2");
        tester.finish();
        tester.start(ToolChoiceTesterTest.class, "second");
        assertThat(tester.prompt("c").result().caseId()).isEqualTo("ToolChoiceTesterTest.second #1");
    }

    @Test
    void a_request_outside_a_spring_test_method_fails_with_the_reason() {
        ToolChoiceTester tester = tester("record", new ScriptedChoiceModel("m", REFUND));
        tester.start(ToolChoiceTesterTest.class, "done");
        tester.finish();

        assertThatThrownBy(() -> tester.prompt("a").result()).isInstanceOf(IllegalStateException.class)
                .hasMessage("no current test method: use ToolChoiceTester in a Spring test, where "
                        + "ToolChoiceTestExecutionListener names the approved file");
    }

    @Test
    void record_without_a_model_explains_how_to_add_one() {
        ToolChoiceTester tester = new ToolChoiceTester(new ToolChoiceProperties("record", null, null, 3, dir, false),
                () -> CATALOG, () -> null);
        tester.start(ToolChoiceTesterTest.class, "sick");

        assertThatThrownBy(() -> tester.prompt("I am sick.").result()).isInstanceOf(AssertionError.class)
                .hasMessage("record needs a model: no ChatModel or ChoiceModel bean in the test context. "
                        + "Add one with @Import or a @TestConfiguration, or a Spring AI model starter on the test classpath");
    }

    @Test
    void the_model_is_looked_up_once() {
        int[] lookups = {0};
        ScriptedChoiceModel model = new ScriptedChoiceModel("m", REFUND);
        ToolChoiceTester tester = new ToolChoiceTester(new ToolChoiceProperties("record", null, null, 1, dir, false),
                () -> CATALOG, () -> {
                    lookups[0]++;
                    return model;
                });
        tester.start(ToolChoiceTesterTest.class, "sick");

        tester.prompt("a").result();
        tester.prompt("b").result();

        assertThat(lookups[0]).isEqualTo(1);
    }

    @Test
    void the_request_reads_as_its_prompt() {
        assertThat(tester("record", new ScriptedChoiceModel("m", REFUND)).prompt("I am sick.").toString())
                .isEqualTo("prompt \"I am sick.\"");
    }

    @Test
    void one_trial_is_enough() {
        ToolChoiceTester tester = tester("record", new ScriptedChoiceModel("m", REFUND));
        tester.start(ToolChoiceTesterTest.class, "one");

        assertThat(tester.prompt("a").trials(1).result().choices()).hasSize(1);
    }

    @Test
    void trials_below_one_are_refused() {
        assertThatThrownBy(() -> tester("record", new ScriptedChoiceModel("m", REFUND)).prompt("a").trials(0))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("trials must be at least 1, got 0");
    }
}
