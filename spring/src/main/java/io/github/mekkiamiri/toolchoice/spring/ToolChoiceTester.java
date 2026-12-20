package io.github.mekkiamiri.toolchoice.spring;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import io.github.mekkiamiri.toolchoice.core.ApprovedChoices;
import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ChoiceModel;
import io.github.mekkiamiri.toolchoice.core.Hashing;
import io.github.mekkiamiri.toolchoice.core.ToolSource;
import io.github.mekkiamiri.toolchoice.core.Usage;

public final class ToolChoiceTester {

    private static final class Current {

        private final String name;
        private int entries;
        private ApprovedChoices recorded;
        private ApprovedChoices received;

        Current(Class<?> testClass, String method) {
            this.name = testClass.getSimpleName() + "." + method;
        }
    }

    private final ToolChoiceProperties properties;
    private final ToolSource tools;
    private final Supplier<ChoiceModel> models;
    private final ThreadLocal<Current> current = new ThreadLocal<>();
    private ChoiceModel model;
    private boolean looked;

    public ToolChoiceTester(ToolChoiceProperties properties, ToolSource tools, Supplier<ChoiceModel> models) {
        this.properties = properties;
        this.tools = tools;
        this.models = models;
    }

    public ToolChoiceRequest prompt(String prompt) {
        return new ToolChoiceRequest(this, prompt);
    }

    void start(Class<?> testClass, String method) {
        current.set(new Current(testClass, method));
    }

    void finish() {
        current.remove();
    }

    ToolChoiceResult run(String prompt, String system, Integer trials) {
        Current test = current.get();
        if (test == null) {
            throw new IllegalStateException("no current test method: use ToolChoiceTester in a Spring test, where "
                    + "ToolChoiceTestExecutionListener names the approved file");
        }
        String key = String.valueOf(++test.entries);
        String systemPrompt = system == null ? properties.system() : system;
        int count = trials == null ? properties.trials() : trials;
        Catalog catalog = tools.catalog();
        Path approved = properties.dir().resolve(test.name + ".approved.json");
        Path received = properties.dir().resolve(test.name + ".received.json");
        String caseId = test.name + " #" + key;
        if (properties.recording()) {
            return record(test, key, caseId, prompt, systemPrompt, count, catalog, approved, received);
        }
        Optional<ApprovedChoices> file = ApprovedChoices.read(approved);
        String modelId = properties.model() != null ? properties.model()
                : Optional.ofNullable(model()).map(ChoiceModel::modelId)
                        .orElseGet(() -> file.map(ApprovedChoices::model).orElse(ChatModelChoiceModel.UNKNOWN_MODEL));
        List<String> changes = file.map(choices -> choices.changesFor(key, catalog, systemPrompt, modelId, prompt, count))
                .orElse(List.of("no approved entry"));
        if (!changes.isEmpty()) {
            ApprovedChoices base = test.received == null ? ApprovedChoices.of(modelId, systemPrompt, catalog) : test.received;
            test.received = base.with(key, new ApprovedChoices.Entry(prompt, List.of(), Usage.UNKNOWN));
            test.received.write(received);
            throw new AssertionError("approved choices do not match for case '" + caseId + "': " + String.join("; ", changes)
                    + "\napproved file: " + approved + "\nreceived file: " + received
                    + "\nrun with toolchoice.mode=record, review the diff, commit");
        }
        if (test.received == null && "1".equals(key)) {
            delete(received);
        }
        return new ToolChoiceResult(caseId, prompt, file.get().entries().get(key).choices(), properties.mode(), modelId,
                catalog.fingerprint(), Usage.UNKNOWN, approved);
    }

    private ToolChoiceResult record(Current test, String key, String caseId, String prompt, String systemPrompt, int count,
            Catalog catalog, Path approved, Path received) {
        ChoiceModel chooser = requireModel();
        if (test.recorded != null && !test.recorded.system().equals(Hashing.sha256(systemPrompt))) {
            throw new IllegalStateException("one approved file per test method holds one system prompt: split '" + test.name
                    + "' into one method per system prompt");
        }
        List<Choice> choices = new ArrayList<>();
        Usage usage = Usage.UNKNOWN;
        for (int i = 0; i < count; i++) {
            choices.add(chooser.choose(catalog, systemPrompt, prompt));
            usage = usage.plus(chooser.lastUsage());
        }
        ApprovedChoices base = test.recorded == null ? ApprovedChoices.of(chooser.modelId(), systemPrompt, catalog)
                : test.recorded;
        test.recorded = base.with(key, new ApprovedChoices.Entry(prompt, choices, usage));
        test.recorded.write(approved);
        delete(received);
        return new ToolChoiceResult(caseId, prompt, choices, properties.mode(), chooser.modelId(), catalog.fingerprint(),
                usage, approved);
    }

    private static void delete(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot delete " + file, e);
        }
    }

    private synchronized ChoiceModel model() {
        if (!looked) {
            model = models.get();
            looked = true;
        }
        return model;
    }

    private ChoiceModel requireModel() {
        ChoiceModel found = model();
        if (found == null) {
            throw new AssertionError("record needs a model: no ChatModel or ChoiceModel bean in the test context. "
                    + "Add one with @Import or a @TestConfiguration, or a Spring AI model starter on the test classpath");
        }
        return found;
    }
}
