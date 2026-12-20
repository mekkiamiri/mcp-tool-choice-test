package io.github.mekkiamiri.toolchoice.spring;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ChoiceModel;
import io.github.mekkiamiri.toolchoice.core.ToolSource;
import io.github.mekkiamiri.toolchoice.core.Usage;

public final class ToolChoiceTester {

    private record Current(Class<?> testClass, String method, int[] entries) {

        String name() {
            return testClass.getSimpleName() + "." + method;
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
        current.set(new Current(testClass, method, new int[1]));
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
        int entry = ++test.entries()[0];
        String systemPrompt = system == null ? properties.system() : system;
        int count = trials == null ? properties.trials() : trials;
        Catalog catalog = tools.catalog();
        Path approved = properties.dir().resolve(test.name() + ".approved.json");
        ChoiceModel chooser = requireModel();
        List<Choice> choices = new ArrayList<>();
        Usage usage = Usage.UNKNOWN;
        for (int i = 0; i < count; i++) {
            choices.add(chooser.choose(catalog, systemPrompt, prompt));
            usage = usage.plus(chooser.lastUsage());
        }
        return new ToolChoiceResult(test.name() + " #" + entry, prompt, choices, properties.mode(), chooser.modelId(),
                catalog.fingerprint(), usage, approved);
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
