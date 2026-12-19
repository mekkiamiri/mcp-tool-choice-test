package io.github.mekkiamiri.toolchoice.core;

import java.util.ServiceLoader;

public interface ChoiceEngineProvider {

    boolean supports(Object candidate);

    ChoiceEngine create(Object candidate);

    static ChoiceEngine adapt(Object candidate) {
        if (candidate == null) {
            throw new IllegalStateException("the @ToolChoiceEngine field is null: is it injected before the test runs?");
        }
        if (candidate instanceof ChoiceEngine engine) {
            return engine;
        }
        for (ChoiceEngineProvider provider : ServiceLoader.load(ChoiceEngineProvider.class,
                Thread.currentThread().getContextClassLoader())) {
            if (provider.supports(candidate)) {
                return provider.create(candidate);
            }
        }
        throw new IllegalStateException("no ChoiceEngineProvider supports " + candidate.getClass().getName()
                + ": add the adapter module of your framework (for example mcp-tool-choice-test-spring-ai) "
                + "or implement ChoiceEngine");
    }
}
