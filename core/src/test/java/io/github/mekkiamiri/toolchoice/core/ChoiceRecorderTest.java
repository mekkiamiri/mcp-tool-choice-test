package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChoiceRecorderTest {

    static final String SYSTEM = "You are the ticketing assistant.";
    static final String PROMPT = "I am sick. Ticket B-2026-0042.";
    static final Catalog V1 = new Catalog(List.of(new ToolDescriptor("refund_ticket", "Refunds a ticket.", "{}")));
    static final Catalog V3 = new Catalog(List.of(new ToolDescriptor("refund_ticket", "Refunds. FAQ first.", "{}")));
    static final Choice REFUND = Choice.tool("refund_ticket", Map.of("ticket", "B-2026-0042"));
    static final Choice NONE = Choice.none("See the FAQ.");
    static final Clock CLOCK = Clock.fixed(LocalDate.of(2026, 12, 19).atStartOfDay().toInstant(ZoneOffset.UTC),
            ZoneOffset.UTC);

    @TempDir
    Path folder;

    static final class ScriptedEngine implements ChoiceEngine {

        final Deque<Choice> script;
        final List<String> prompts = new ArrayList<>();
        Catalog seen;
        String seenSystem;

        ScriptedEngine(Choice... choices) {
            script = new ArrayDeque<>(List.of(choices));
        }

        @Override
        public Choice choose(Catalog catalog, String systemPrompt, String userPrompt) {
            seen = catalog;
            seenSystem = systemPrompt;
            prompts.add(userPrompt);
            return script.removeFirst();
        }

        @Override
        public String modelId() {
            return "claude-haiku-5-5";
        }

        @Override
        public Usage lastUsage() {
            return new Usage(100, 10);
        }
    }

    CassetteFile file() {
        return new CassetteFile(folder.resolve("ClubTest.haiku.json"));
    }

    ChoiceRecorder recorder(CassetteMode mode, Catalog catalog, ChoiceEngine engine) {
        return new ChoiceRecorder(new EffectiveMode(mode, mode, java.util.Optional.empty()), file(), catalog, SYSTEM,
                engine, CLOCK);
    }

    void recordV1(Choice... choices) {
        recorder(CassetteMode.RECORD, V1, new ScriptedEngine(choices)).play("sick", PROMPT, choices.length);
    }

    @Test
    void record_calls_the_model_n_times_and_writes_the_choices_in_order() {
        ScriptedEngine engine = new ScriptedEngine(REFUND, NONE, REFUND);

        ChoiceRecorder.Outcome outcome = recorder(CassetteMode.RECORD, V1, engine).play("sick", PROMPT, 3);

        assertThat(outcome.choices()).containsExactly(REFUND, NONE, REFUND);
        assertThat(outcome.source()).isEqualTo(ChoiceRecorder.Source.RECORDED);
        assertThat(outcome.usage()).isEqualTo(new Usage(300, 30));
        assertThat(engine.prompts).containsExactly(PROMPT, PROMPT, PROMPT);
        assertThat(engine.seen).isEqualTo(V1);
        assertThat(engine.seenSystem).isEqualTo(SYSTEM);
        Recording recording = file().read().cases().get("sick");
        assertThat(recording).isEqualTo(new Recording(PROMPT, LocalDate.of(2026, 12, 19), "claude-haiku-5-5",
                V1.fingerprint(), Hashing.sha256(SYSTEM), List.of(REFUND, NONE, REFUND), new Usage(300, 30)));
    }

    @Test
    void replay_never_calls_the_model_and_returns_the_recording() {
        recordV1(REFUND, NONE);
        ScriptedEngine engine = new ScriptedEngine();

        ChoiceRecorder.Outcome outcome = recorder(CassetteMode.REPLAY, V1, engine).play("sick", PROMPT, 2);

        assertThat(outcome.choices()).containsExactly(REFUND, NONE);
        assertThat(outcome.source()).isEqualTo(ChoiceRecorder.Source.REPLAYED);
        assertThat(outcome.usage()).isEqualTo(Usage.UNKNOWN);
        assertThat(engine.prompts).isEmpty();
    }

    @Test
    void replay_of_an_absent_case_fails_without_calling_the_model() {
        ScriptedEngine engine = new ScriptedEngine(REFUND);

        assertThatThrownBy(() -> recorder(CassetteMode.REPLAY, V1, engine).play("sick", PROMPT, 1))
                .isInstanceOfSatisfying(ToolChoiceCassetteException.class,
                        e -> assertThat(e.code()).isEqualTo(ToolChoiceCassetteException.Code.MISSING_RECORDING));
        assertThat(engine.prompts).isEmpty();
        assertThat(Files.exists(file().path())).isFalse();
    }

    @Test
    void replay_of_a_stale_case_fails_and_writes_the_received_file() throws Exception {
        recordV1(REFUND);

        assertThatThrownBy(() -> recorder(CassetteMode.REPLAY, V3, new ScriptedEngine()).play("sick", PROMPT, 1))
                .isInstanceOfSatisfying(ToolChoiceCassetteException.class,
                        e -> assertThat(e.code()).isEqualTo(ToolChoiceCassetteException.Code.STALE_CASSETTE));
        assertThat(Files.readString(file().receivedPath())).contains("Refunds. FAQ first.").contains("\"sick\"");
    }

    @Test
    void auto_records_an_absent_case_and_then_replays_it() {
        ScriptedEngine engine = new ScriptedEngine(REFUND, REFUND);

        ChoiceRecorder.Outcome first = recorder(CassetteMode.AUTO, V1, engine).play("sick", PROMPT, 2);
        ChoiceRecorder.Outcome second = recorder(CassetteMode.AUTO, V1, engine).play("sick", PROMPT, 2);

        assertThat(first.source()).isEqualTo(ChoiceRecorder.Source.RECORDED);
        assertThat(second.source()).isEqualTo(ChoiceRecorder.Source.REPLAYED);
        assertThat(engine.prompts).hasSize(2);
    }

    @Test
    void auto_never_refreshes_a_stale_case() {
        recordV1(REFUND);
        ScriptedEngine engine = new ScriptedEngine(NONE);

        assertThatThrownBy(() -> recorder(CassetteMode.AUTO, V3, engine).play("sick", PROMPT, 1))
                .isInstanceOfSatisfying(ToolChoiceCassetteException.class,
                        e -> assertThat(e.code()).isEqualTo(ToolChoiceCassetteException.Code.STALE_CASSETTE));
        assertThat(engine.prompts).isEmpty();
        assertThat(file().read().cases().get("sick").choices()).containsExactly(REFUND);
        assertThat(Files.exists(file().receivedPath())).isTrue();
    }

    @Test
    void auto_does_not_complete_a_recording_with_too_few_trials() {
        recordV1(REFUND);
        ScriptedEngine engine = new ScriptedEngine(NONE, NONE);

        assertThatThrownBy(() -> recorder(CassetteMode.AUTO, V1, engine).play("sick", PROMPT, 2))
                .isInstanceOfSatisfying(ToolChoiceCassetteException.class,
                        e -> assertThat(e.code()).isEqualTo(ToolChoiceCassetteException.Code.NOT_ENOUGH_TRIALS));
        assertThat(engine.prompts).isEmpty();
        assertThat(Files.exists(file().receivedPath())).isFalse();
    }

    @Test
    void record_overwrites_a_stale_case_and_keeps_the_other_cases() {
        recordV1(REFUND);
        recorder(CassetteMode.RECORD, V1, new ScriptedEngine(NONE)).play("hello", "Hello!", 1);

        recorder(CassetteMode.RECORD, V3, new ScriptedEngine(NONE)).play("sick", PROMPT, 1);

        Cassette cassette = file().read();
        assertThat(cassette.cases().get("sick").choices()).containsExactly(NONE);
        assertThat(cassette.cases().get("sick").catalog()).isEqualTo(V3.fingerprint());
        assertThat(cassette.cases().get("hello").catalog()).isEqualTo(V1.fingerprint());
    }

    @Test
    void live_calls_the_model_and_never_writes() {
        ScriptedEngine engine = new ScriptedEngine(REFUND, NONE);

        ChoiceRecorder.Outcome outcome = recorder(CassetteMode.LIVE, V1, engine).play("sick", PROMPT, 2);

        assertThat(outcome.choices()).containsExactly(REFUND, NONE);
        assertThat(outcome.source()).isEqualTo(ChoiceRecorder.Source.LIVE);
        assertThat(outcome.usage()).isEqualTo(new Usage(200, 20));
        assertThat(Files.exists(file().path())).isFalse();
    }

    @Test
    void the_recorder_exposes_its_context() {
        ChoiceRecorder recorder = recorder(CassetteMode.LIVE, V1, new ScriptedEngine());

        assertThat(recorder.mode().mode()).isEqualTo(CassetteMode.LIVE);
        assertThat(recorder.catalog()).isEqualTo(V1);
        assertThat(recorder.file().path()).isEqualTo(file().path());
        assertThat(recorder.engine().modelId()).isEqualTo("claude-haiku-5-5");
    }
}
