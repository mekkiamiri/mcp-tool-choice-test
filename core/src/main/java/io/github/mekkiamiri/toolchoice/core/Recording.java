package io.github.mekkiamiri.toolchoice.core;

import java.time.LocalDate;
import java.util.List;

public record Recording(String prompt, LocalDate recordedAt, String model, CatalogFingerprint catalog, String systemPromptSha256,
        List<Choice> choices, Usage usage) {

    public Recording {
        choices = List.copyOf(choices);
        usage = usage == null ? Usage.UNKNOWN : usage;
    }
}
