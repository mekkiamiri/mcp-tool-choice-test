package io.github.mekkiamiri.toolchoice.junit;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ChoiceEngine;
import io.github.mekkiamiri.toolchoice.core.Usage;

public final class ScriptedEngine implements ChoiceEngine {

    public static final ScriptedEngine INSTANCE = new ScriptedEngine();

    private final Deque<Choice> script = new ArrayDeque<>();
    private final List<String> prompts = new ArrayList<>();
    private String model = "claude-haiku-5-5";
    private long executionAttempts;

    public static ScriptedEngine reset(String model, Choice... choices) {
        INSTANCE.script.clear();
        INSTANCE.script.addAll(List.of(choices));
        INSTANCE.prompts.clear();
        INSTANCE.model = model;
        INSTANCE.executionAttempts = 0;
        return INSTANCE;
    }

    public ScriptedEngine attempting(long attempts) {
        executionAttempts = attempts;
        return this;
    }

    public List<String> prompts() {
        return List.copyOf(prompts);
    }

    @Override
    public Choice choose(Catalog catalog, String systemPrompt, String userPrompt) {
        prompts.add(userPrompt);
        return script.removeFirst();
    }

    @Override
    public String modelId() {
        return model;
    }

    @Override
    public Usage lastUsage() {
        return new Usage(1000, 50);
    }

    @Override
    public long executionAttempts() {
        return executionAttempts;
    }
}
