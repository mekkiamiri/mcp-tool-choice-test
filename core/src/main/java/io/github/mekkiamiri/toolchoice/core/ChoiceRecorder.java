package io.github.mekkiamiri.toolchoice.core;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.github.mekkiamiri.toolchoice.core.ToolChoiceCassetteException.Code;

public final class ChoiceRecorder {

    public enum Source {
        REPLAYED,
        RECORDED,
        LIVE
    }

    public record Outcome(List<Choice> choices, Source source, Usage usage) {

        public Outcome {
            choices = List.copyOf(choices);
        }
    }

    private final EffectiveMode mode;
    private final CassetteFile file;
    private final Catalog catalog;
    private final String systemPrompt;
    private final String systemPromptSha256;
    private final ChoiceEngine engine;
    private final Clock clock;

    public ChoiceRecorder(EffectiveMode mode, CassetteFile file, Catalog catalog, String systemPrompt, ChoiceEngine engine,
            Clock clock) {
        this.mode = mode;
        this.file = file;
        this.catalog = catalog;
        this.systemPrompt = systemPrompt;
        this.systemPromptSha256 = Hashing.sha256(systemPrompt);
        this.engine = engine;
        this.clock = clock;
    }

    public Outcome play(String caseId, String prompt, int trials) {
        CassetteMode current = mode.mode();
        if (current == CassetteMode.LIVE) {
            return call(prompt, trials, Source.LIVE);
        }
        if (current == CassetteMode.RECORD) {
            return record(caseId, prompt, trials);
        }
        Cassette cassette = file.read();
        Optional<ToolChoiceCassetteException> problem = cassette.problem(caseId, prompt, engine.modelId(),
                catalog.fingerprint(), systemPromptSha256, trials);
        if (problem.isEmpty()) {
            return new Outcome(cassette.cases().get(caseId).choices().subList(0, trials), Source.REPLAYED, Usage.UNKNOWN);
        }
        ToolChoiceCassetteException refusal = problem.get();
        if (current == CassetteMode.AUTO && refusal.code() == Code.MISSING_RECORDING) {
            return record(caseId, prompt, trials);
        }
        if (refusal.code() == Code.STALE_CASSETTE) {
            file.writeReceived(catalog, systemPromptSha256, caseId, refusal.changes());
        }
        throw refusal;
    }

    public EffectiveMode mode() {
        return mode;
    }

    public CassetteFile file() {
        return file;
    }

    public Catalog catalog() {
        return catalog;
    }

    public ChoiceEngine engine() {
        return engine;
    }

    private Outcome record(String caseId, String prompt, int trials) {
        Outcome outcome = call(prompt, trials, Source.RECORDED);
        file.write(file.read().with(caseId, new Recording(prompt, LocalDate.now(clock), engine.modelId(),
                catalog.fingerprint(), systemPromptSha256, outcome.choices(), outcome.usage())));
        return outcome;
    }

    private Outcome call(String prompt, int trials, Source source) {
        List<Choice> choices = new ArrayList<>();
        Usage usage = Usage.UNKNOWN;
        for (int i = 0; i < trials; i++) {
            choices.add(engine.choose(catalog, systemPrompt, prompt));
            usage = usage.plus(engine.lastUsage());
        }
        return new Outcome(choices, source, usage);
    }
}
