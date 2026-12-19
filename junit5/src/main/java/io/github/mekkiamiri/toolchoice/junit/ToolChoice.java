package io.github.mekkiamiri.toolchoice.junit;

import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.github.mekkiamiri.toolchoice.core.CassetteFile;
import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.ChoiceEngine;
import io.github.mekkiamiri.toolchoice.core.ChoiceRecorder;
import io.github.mekkiamiri.toolchoice.core.EffectiveMode;
import io.github.mekkiamiri.toolchoice.core.Usage;
import io.github.mekkiamiri.toolchoice.core.Verdict;

public final class ToolChoice {

    record Settings(URI server, String systemPrompt, Path cassettes, EffectiveMode mode) {
    }

    private final Settings settings;
    private final String testClass;
    private final String testMethod;
    private final Supplier<Catalog> catalog;
    private final ChoiceEngine engine;
    private final String label;
    private final Consumer<Map<String, String>> publisher;
    private final Map<String, Integer> uses = new HashMap<>();
    private ChoiceRecorder recorder;
    private Usage usage = Usage.UNKNOWN;

    ToolChoice(Settings settings, String testClass, String testMethod, Supplier<Catalog> catalog, ChoiceEngine engine,
            String label, Consumer<Map<String, String>> publisher) {
        this.settings = settings;
        this.testClass = testClass;
        this.testMethod = testMethod;
        this.catalog = catalog;
        this.engine = engine;
        this.label = label.isBlank() ? engine.modelId() : label;
        this.publisher = publisher;
    }

    public PromptUnderTest forPrompt(String prompt) {
        int use = uses.merge(testMethod, 1, Integer::sum);
        return forCase(use == 1 ? testMethod : testMethod + "#" + use, prompt);
    }

    public PromptUnderTest forCase(String caseId, String prompt) {
        return new PromptUnderTest(caseId, prompt, this);
    }

    public URI server() {
        return settings.server();
    }

    public String systemPrompt() {
        return settings.systemPrompt();
    }

    public EffectiveMode mode() {
        return settings.mode();
    }

    public Catalog catalog() {
        return catalog.get();
    }

    public ChoiceEngine engine() {
        return engine;
    }

    public synchronized Usage usage() {
        return usage;
    }

    synchronized ChoiceRecorder.Outcome play(String caseId, String prompt, int trials) {
        ChoiceRecorder.Outcome outcome = recorder().play(caseId, prompt, trials);
        usage = usage.plus(outcome.usage());
        return outcome;
    }

    public Path cassette() {
        return settings.cassettes().resolve(testClass + "." + fileLabel(label) + ".json");
    }

    static String fileLabel(String label) {
        return label.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    ChoiceRecorder recorder() {
        if (recorder == null) {
            recorder = new ChoiceRecorder(settings.mode(), new CassetteFile(cassette()), catalog(), settings.systemPrompt(),
                    engine, Clock.systemDefaultZone());
        }
        return recorder;
    }

    String context(ChoiceRecorder.Outcome outcome) {
        String source = switch (outcome.source()) {
            case REPLAYED -> "choices replayed from " + cassette();
            case RECORDED -> "choices recorded to " + cassette();
            case LIVE -> "choices from the model, nothing written";
        };
        return "mode " + mode() + ", " + source + ", model " + engine.modelId() + ", catalog "
                + catalog().fingerprint().shortSha() + ", execution attempts " + engine.executionAttempts() + ", tokens "
                + outcome.usage().inputTokens() + " in / " + outcome.usage().outputTokens() + " out";
    }

    void report(PromptUnderTest prompt, Verdict verdict, ChoiceRecorder.Outcome outcome) {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("toolchoice.case", prompt.caseId());
        entries.put("toolchoice.verdict", (verdict.passed() ? "PASSED " : "FAILED ") + verdict.summary());
        entries.put("toolchoice.mode", mode().toString());
        entries.put("toolchoice.source", outcome.source().name());
        entries.put("toolchoice.model", engine.modelId());
        entries.put("toolchoice.catalog", catalog().fingerprint().sha256());
        entries.put("toolchoice.cassette", cassette().toString());
        entries.put("toolchoice.executionAttempts", String.valueOf(engine.executionAttempts()));
        entries.put("toolchoice.inputTokens", String.valueOf(outcome.usage().inputTokens()));
        entries.put("toolchoice.outputTokens", String.valueOf(outcome.usage().outputTokens()));
        publisher.accept(entries);
    }
}
