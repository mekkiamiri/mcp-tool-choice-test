package io.github.mekkiamiri.toolchoice.spring;

import org.assertj.core.api.AssertProvider;

public final class ToolChoiceRequest implements AssertProvider<ToolChoiceAssert> {

    private final ToolChoiceTester tester;
    private final String prompt;
    private String system;
    private Integer trials;

    ToolChoiceRequest(ToolChoiceTester tester, String prompt) {
        this.tester = tester;
        this.prompt = prompt;
    }

    public ToolChoiceRequest system(String system) {
        this.system = system;
        return this;
    }

    public ToolChoiceRequest trials(int trials) {
        if (trials < 1) {
            throw new IllegalArgumentException("trials must be at least 1, got " + trials);
        }
        this.trials = trials;
        return this;
    }

    public ToolChoiceResult result() {
        return tester.run(prompt, system, trials);
    }

    @Override
    public ToolChoiceAssert assertThat() {
        return new ToolChoiceAssert(result());
    }

    @Override
    public String toString() {
        return "prompt \"" + prompt + "\"";
    }
}
