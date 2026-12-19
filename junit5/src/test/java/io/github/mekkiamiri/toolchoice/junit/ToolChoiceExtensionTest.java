package io.github.mekkiamiri.toolchoice.junit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;
import static org.junit.platform.testkit.engine.EventConditions.event;
import static org.junit.platform.testkit.engine.EventConditions.finishedWithFailure;
import static org.junit.platform.testkit.engine.TestExecutionResultConditions.instanceOf;
import static org.junit.platform.testkit.engine.TestExecutionResultConditions.message;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.testkit.engine.EngineTestKit;
import org.junit.platform.testkit.engine.Events;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.CassetteMode;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ChoiceRecorder;
import io.github.mekkiamiri.toolchoice.core.ToolChoiceCassetteException;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import io.github.mekkiamiri.toolchoice.mcp.WitnessServer;

class ToolChoiceExtensionTest {

    static final Catalog V1 = new Catalog(List.of(new ToolDescriptor("refund_ticket", "Refunds a ticket.", "{}"),
            new ToolDescriptor("ticket_info", "Shows a ticket.", "{}")));
    static final Catalog V3 = new Catalog(List.of(new ToolDescriptor("refund_ticket", "Refunds a ticket. FAQ first.", "{}"),
            new ToolDescriptor("ticket_info", "Shows a ticket.", "{}")));
    static final Choice REFUND = Choice.tool("refund_ticket", Map.of("ticket", "B-2026-0042"));
    static final Choice NONE = Choice.none("See the FAQ.");

    @TempDir
    Path cassettes;
    WitnessServer server;

    @BeforeEach
    void start() {
        Fixtures.SEEN.clear();
        ScriptedEngine.reset("claude-haiku-5-5");
        server = WitnessServer.serve(V1);
    }

    @AfterEach
    void stop() {
        server.close();
    }

    Events run(Class<?> fixture, String mode, URI endpoint) {
        return EngineTestKit.engine("junit-jupiter")
                .configurationParameter("toolchoice.server", endpoint.toString())
                .configurationParameter("toolchoice.cassettes", cassettes.toString())
                .configurationParameter("toolchoice.mode", mode)
                .configurationParameter("toolchoice.ci", "false")
                .selectors(selectClass(fixture)).execute().testEvents();
    }

    Events run(Class<?> fixture, String mode) {
        return run(fixture, mode, server.url());
    }

    @Test
    void record_plays_the_prompt_n_times_and_writes_the_cassette_named_after_the_class_and_label() throws Exception {
        ScriptedEngine engine = ScriptedEngine.reset("claude-haiku-5-5", REFUND, REFUND, NONE, NONE);

        run(Fixtures.PlaysThree.class, "record").assertStatistics(stats -> stats.succeeded(1));

        ChoiceRecorder.Outcome outcome = (ChoiceRecorder.Outcome) Fixtures.SEEN.getFirst();
        assertThat(outcome.choices()).containsExactly(REFUND, REFUND, NONE);
        assertThat(engine.prompts()).containsExactly("I am sick. Ticket B-2026-0042.", "I am sick. Ticket B-2026-0042.",
                "I am sick. Ticket B-2026-0042.", "Hello");
        assertThat(Fixtures.SEEN.get(2)).isEqualTo(new io.github.mekkiamiri.toolchoice.core.Usage(4000, 200));
        Path cassette = cassettes.resolve("PlaysThree.fake.json");
        assertThat(Files.readString(cassette)).contains("\"sick_supporter\"").contains("claude-haiku-5-5");
        ToolChoice choice = (ToolChoice) Fixtures.SEEN.get(1);
        assertThat(choice.cassette()).isEqualTo(cassette);
        assertThat(choice.mode().mode()).isEqualTo(CassetteMode.RECORD);
        assertThat(choice.catalog()).isEqualTo(V1);
        assertThat(choice.engine()).isSameAs(engine);
        assertThat(choice.systemPrompt()).isEqualTo("You are the ticketing assistant.");
    }

    @Test
    void replay_returns_the_recorded_choices_without_calling_the_model() {
        ScriptedEngine.reset("claude-haiku-5-5", REFUND, NONE, REFUND, NONE);
        run(Fixtures.PlaysThree.class, "record");
        Fixtures.SEEN.clear();
        ScriptedEngine engine = ScriptedEngine.reset("claude-haiku-5-5");

        run(Fixtures.PlaysThree.class, "replay").assertStatistics(stats -> stats.succeeded(1));

        assertThat(((ChoiceRecorder.Outcome) Fixtures.SEEN.getFirst()).choices()).containsExactly(REFUND, NONE, REFUND);
        assertThat(engine.prompts()).isEmpty();
        assertThat(Fixtures.SEEN.get(2)).isEqualTo(io.github.mekkiamiri.toolchoice.core.Usage.UNKNOWN);
    }

    @Test
    void a_changed_description_makes_the_replay_fail_with_the_tool_name_and_writes_the_received_file() {
        ScriptedEngine.reset("claude-haiku-5-5", REFUND, REFUND, REFUND, NONE);
        run(Fixtures.PlaysThree.class, "record");

        try (WitnessServer v3 = WitnessServer.serve(V3)) {
            run(Fixtures.PlaysThree.class, "replay", v3.url()).assertThatEvents().haveExactly(1,
                    event(finishedWithFailure(instanceOf(ToolChoiceCassetteException.class),
                            message(m -> m.startsWith("[STALE_CASSETTE]")
                                    && m.contains("definition of 'refund_ticket' changed")))));
        }
        assertThat(cassettes.resolve("PlaysThree.fake.received.json")).exists();
    }

    @Test
    void ci_downgrades_record_to_replay_so_nothing_is_written() {
        ScriptedEngine engine = ScriptedEngine.reset("claude-haiku-5-5", REFUND, REFUND, REFUND);

        EngineTestKit.engine("junit-jupiter")
                .configurationParameter("toolchoice.server", server.url().toString())
                .configurationParameter("toolchoice.cassettes", cassettes.toString())
                .configurationParameter("toolchoice.mode", "record")
                .configurationParameter("toolchoice.ci", "true")
                .selectors(selectClass(Fixtures.PlaysThree.class)).execute().testEvents()
                .assertThatEvents().haveExactly(1, event(finishedWithFailure(
                        message(m -> m.startsWith("[MISSING_RECORDING]")))));

        assertThat(engine.prompts()).isEmpty();
        assertThat(cassettes.resolve("PlaysThree.fake.json")).doesNotExist();
    }

    @Test
    void each_prompt_of_a_method_gets_its_own_case_id() {
        run(Fixtures.Ids.class, "live").assertStatistics(stats -> stats.succeeded(1));

        assertThat(Fixtures.SEEN).containsExactly("several_prompts", "several_prompts#2", "several_prompts#3",
                "explicit-id", "four");
    }

    @Test
    void without_label_the_cassette_is_named_after_the_model_with_safe_characters() {
        assertThat(ToolChoice.fileLabel("vendor/model:1 beta")).isEqualTo("vendor_model_1_beta");
        assertThat(ToolChoice.fileLabel("claude-haiku-5.5")).isEqualTo("claude-haiku-5.5");
    }

    @Test
    void the_annotation_provides_server_cassettes_and_mode_when_nothing_overrides_them() {
        EngineTestKit.engine("junit-jupiter").configurationParameter("toolchoice.ci", "false")
                .selectors(selectClass(Fixtures.Declared.class)).execute().testEvents()
                .assertStatistics(stats -> stats.succeeded(1));

        ToolChoice choice = (ToolChoice) Fixtures.SEEN.getFirst();
        assertThat(choice.server()).isEqualTo(URI.create("http://127.0.0.1:1/declared"));
        assertThat(choice.cassette()).isEqualTo(Path.of("target/declared/Declared.claude-haiku-5-5.json"));
        assertThat(choice.mode().mode()).isEqualTo(CassetteMode.LIVE);
        assertThat(choice.systemPrompt()).isEmpty();
    }

    @Test
    void a_missing_server_is_reported_with_the_two_ways_to_set_it() {
        EngineTestKit.engine("junit-jupiter").configurationParameter("toolchoice.ci", "false")
                .selectors(selectClass(Fixtures.Ids.class)).execute().testEvents()
                .assertThatEvents().haveExactly(1, event(finishedWithFailure(
                        message(m -> m.endsWith("no MCP server: set @ToolChoiceTest(server = \"…\") or -Dtoolchoice.server")))));
    }

    @Test
    void a_class_without_engine_field_is_refused() {
        run(Fixtures.NoEngine.class, "live").assertThatEvents().haveExactly(1, event(finishedWithFailure(
                message(m -> m.endsWith("no @ToolChoiceEngine field in " + Fixtures.NoEngine.class.getName()
                        + ": add one that holds a ChoiceEngine or a framework model (for example a Spring AI ChatModel)")))));
    }

    @Test
    void a_class_with_two_engine_fields_is_refused_until_v2() {
        run(Fixtures.TwoEngines.class, "live").assertThatEvents().haveExactly(1, event(finishedWithFailure(
                message(m -> m.endsWith("2 @ToolChoiceEngine fields in " + Fixtures.TwoEngines.class.getName()
                        + ": one engine per test class in this version")))));
    }

    @Test
    void a_null_engine_field_is_refused_with_a_hint_about_injection() {
        run(Fixtures.NullEngine.class, "live").assertThatEvents().haveExactly(1, event(finishedWithFailure(
                message(m -> m.endsWith("the @ToolChoiceEngine field is null: is it injected before the test runs?")))));
    }

    @Test
    void a_class_without_tool_choice_test_is_refused() {
        run(Fixtures.WithoutAnnotation.class, "live").assertThatEvents().haveExactly(1, event(finishedWithFailure(
                message(m -> m.endsWith("@ToolChoiceTest is missing on " + Fixtures.WithoutAnnotation.class.getName())))));
    }

    @Test
    void other_parameters_are_left_to_other_resolvers() {
        run(Fixtures.OtherParameter.class, "live").assertThatEvents().haveExactly(1, event(finishedWithFailure(
                message(m -> m.contains("No ParameterResolver registered")))));
    }
}
