package io.github.mekkiamiri.toolchoice.junit;

import org.assertj.core.api.AbstractAssert;

import io.github.mekkiamiri.toolchoice.core.ChoiceRecorder;
import io.github.mekkiamiri.toolchoice.core.Expectation;
import io.github.mekkiamiri.toolchoice.core.Threshold;
import io.github.mekkiamiri.toolchoice.core.Verdict;

public final class ToolChoiceAssert extends AbstractAssert<ToolChoiceAssert, PromptUnderTest> {

    private Expectation expectation;

    ToolChoiceAssert(PromptUnderTest prompt) {
        super(prompt, ToolChoiceAssert.class);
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

    public Trials atLeast(int conforming) {
        if (expectation == null) {
            throw new IllegalStateException("declare calls(…), callsOneOf(…) or callsNoTool() before atLeast(…)");
        }
        return new Trials(expectation, conforming);
    }

    public final class Trials {

        private final Expectation frozen;
        private final int conforming;

        private Trials(Expectation frozen, int conforming) {
            this.frozen = frozen;
            this.conforming = conforming;
        }

        public Verdict outOf(int trials) {
            Threshold threshold = new Threshold(conforming, trials);
            ChoiceRecorder.Outcome outcome = actual.play(trials);
            Verdict verdict = Verdict.of(actual.caseId(), actual.prompt(), frozen, threshold, outcome.choices());
            ToolChoice toolChoice = actual.toolChoice();
            toolChoice.report(actual, verdict, outcome);
            long attempts = toolChoice.engine().executionAttempts();
            if (attempts > 0) {
                failWithMessage("%s", "the engine let " + attempts + " tool execution through to the witness: a tool "
                        + "choice test must never execute a tool\n" + toolChoice.context(outcome));
            }
            if (!verdict.passed()) {
                failWithMessage("%s", verdict.message() + "\n" + toolChoice.context(outcome));
            }
            return verdict;
        }
    }
}
