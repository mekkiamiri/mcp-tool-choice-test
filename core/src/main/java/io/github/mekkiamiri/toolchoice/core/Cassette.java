package io.github.mekkiamiri.toolchoice.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;

import io.github.mekkiamiri.toolchoice.core.ToolChoiceCassetteException.Code;

public record Cassette(SortedMap<String, Recording> cases) {

    private static final String RECORD = "Run with -Dtoolchoice.mode=record, review and commit.";

    public Cassette {
        cases = Collections.unmodifiableSortedMap(new TreeMap<>(cases));
    }

    public static Cassette empty() {
        return new Cassette(new TreeMap<>());
    }

    public Cassette with(String caseId, Recording recording) {
        TreeMap<String, Recording> next = new TreeMap<>(cases);
        next.put(caseId, recording);
        return new Cassette(next);
    }

    public List<Choice> replay(String caseId, String prompt, String model, CatalogFingerprint catalog,
            String systemPromptSha256, int trials) {
        Optional<ToolChoiceCassetteException> problem = problem(caseId, prompt, model, catalog, systemPromptSha256,
                trials);
        if (problem.isPresent()) {
            throw problem.get();
        }
        return cases.get(caseId).choices().subList(0, trials);
    }

    public Optional<ToolChoiceCassetteException> problem(String caseId, String prompt, String model,
            CatalogFingerprint catalog, String systemPromptSha256, int trials) {
        Recording recording = cases.get(caseId);
        if (recording == null) {
            return Optional.of(new ToolChoiceCassetteException(Code.MISSING_RECORDING, caseId, List.of(),
                    "no recording for case '" + caseId + "': run with -Dtoolchoice.mode=auto on a workstation, "
                            + "review the cassette and commit it"));
        }
        if (!recording.prompt().equals(prompt)) {
            return Optional.of(new ToolChoiceCassetteException(Code.PROMPT_CHANGED, caseId, List.of(),
                    "the prompt of case '" + caseId + "' changed since it was recorded: recorded \"" + recording.prompt()
                            + "\", now \"" + prompt + "\". " + RECORD));
        }
        List<String> changes = new ArrayList<>();
        if (!recording.model().equals(model)) {
            changes.add("model changed: recorded '" + recording.model() + "', now '" + model + "'");
        }
        if (!recording.catalog().matches(catalog)) {
            changes.addAll(catalog.changesSince(recording.catalog()));
        }
        if (!recording.systemPromptSha256().equals(systemPromptSha256)) {
            changes.add("system prompt changed");
        }
        if (!changes.isEmpty()) {
            return Optional.of(new ToolChoiceCassetteException(Code.STALE_CASSETTE, caseId, changes,
                    "stale cassette for case '" + caseId + "': " + String.join("; ", changes)
                            + ". Run with -Dtoolchoice.mode=record, review the diff and commit it. "
                            + "Any change, even a neutral one, makes a recording stale."));
        }
        if (recording.choices().size() < trials) {
            return Optional.of(new ToolChoiceCassetteException(Code.NOT_ENOUGH_TRIALS, caseId, List.of(),
                    "case '" + caseId + "' has " + recording.choices().size() + " recorded choices, the test asks for "
                            + trials + ": run with -Dtoolchoice.mode=record, review and commit."));
        }
        return Optional.empty();
    }
}
