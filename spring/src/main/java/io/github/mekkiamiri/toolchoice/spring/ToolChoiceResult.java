package io.github.mekkiamiri.toolchoice.spring;

import java.nio.file.Path;
import java.util.List;

import org.assertj.core.api.AssertProvider;

import io.github.mekkiamiri.toolchoice.core.CatalogFingerprint;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.Usage;

public record ToolChoiceResult(String caseId, String prompt, List<Choice> choices, String mode, String model,
        CatalogFingerprint catalog, Usage usage, Path approvedFile) implements AssertProvider<ToolChoiceAssert> {

    public ToolChoiceResult {
        choices = List.copyOf(choices);
    }

    @Override
    public ToolChoiceAssert assertThat() {
        return new ToolChoiceAssert(this);
    }

    public String context() {
        return "mode " + mode + ", model " + model + ", catalog " + catalog.shortSha() + ", tokens " + usage.inputTokens()
                + " in / " + usage.outputTokens() + " out, approved file " + approvedFile;
    }
}
