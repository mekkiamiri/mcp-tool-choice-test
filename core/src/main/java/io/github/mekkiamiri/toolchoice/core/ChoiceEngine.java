package io.github.mekkiamiri.toolchoice.core;

public interface ChoiceEngine {

    Choice choose(Catalog catalog, String systemPrompt, String userPrompt);

    String modelId();

    default Usage lastUsage() {
        return Usage.UNKNOWN;
    }

    default long executionAttempts() {
        return 0;
    }
}
