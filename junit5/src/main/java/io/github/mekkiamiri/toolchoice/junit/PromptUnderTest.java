package io.github.mekkiamiri.toolchoice.junit;

import io.github.mekkiamiri.toolchoice.core.ChoiceRecorder;

public final class PromptUnderTest {

    private final String caseId;
    private final String prompt;
    private final ToolChoice toolChoice;

    PromptUnderTest(String caseId, String prompt, ToolChoice toolChoice) {
        this.caseId = caseId;
        this.prompt = prompt;
        this.toolChoice = toolChoice;
    }

    public String caseId() {
        return caseId;
    }

    public String prompt() {
        return prompt;
    }

    public ToolChoice toolChoice() {
        return toolChoice;
    }

    public ChoiceRecorder.Outcome play(int trials) {
        return toolChoice.recorder().play(caseId, prompt, trials);
    }

    @Override
    public String toString() {
        return caseId + ": \"" + prompt + "\"";
    }
}
