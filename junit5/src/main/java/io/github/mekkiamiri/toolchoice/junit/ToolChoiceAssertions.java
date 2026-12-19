package io.github.mekkiamiri.toolchoice.junit;

public final class ToolChoiceAssertions {

    private ToolChoiceAssertions() {
    }

    public static ToolChoiceAssert assertThat(PromptUnderTest prompt) {
        return new ToolChoiceAssert(prompt);
    }
}
