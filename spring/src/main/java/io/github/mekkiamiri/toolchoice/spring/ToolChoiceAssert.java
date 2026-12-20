package io.github.mekkiamiri.toolchoice.spring;

import org.assertj.core.api.AbstractAssert;

import io.github.mekkiamiri.toolchoice.core.Expectation;
import io.github.mekkiamiri.toolchoice.core.Threshold;
import io.github.mekkiamiri.toolchoice.core.Verdict;

public final class ToolChoiceAssert extends AbstractAssert<ToolChoiceAssert, ToolChoiceResult> {

    private Expectation expectation;

    ToolChoiceAssert(ToolChoiceResult result) {
        super(result, ToolChoiceAssert.class);
    }

    public ToolChoiceAssert calls(String tool) {
        expectation = Expectation.calls(tool);
        return this;
    }

    public ToolChoiceAssert callsOneOf(String... tools) {
        expectation = Expectation.callsOneOf(tools);
        return this;
    }

    public ToolChoiceAssert callsNoTool() {
        expectation = Expectation.callsNoTool();
        return this;
    }

    public ToolChoiceAssert withArgument(String name, Object value) {
        if (!(expectation instanceof Expectation.CallsTool callsTool)) {
            throw new IllegalStateException("withArgument(…) needs calls(tool) first");
        }
        expectation = callsTool.withArgument(name, value);
        return this;
    }

    public ToolChoiceAssert atLeast(int conforming) {
        if (expectation == null) {
            throw new IllegalStateException("declare calls(…), callsOneOf(…) or callsNoTool() before atLeast(…)");
        }
        Threshold threshold = new Threshold(conforming, actual.choices().size());
        Verdict verdict = Verdict.of(actual.caseId(), actual.prompt(), expectation, threshold, actual.choices());
        if (!verdict.passed()) {
            failWithMessage("%s", verdict.message() + "\n" + actual.context());
        }
        return this;
    }
}
