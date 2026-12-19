package io.github.mekkiamiri.toolchoice.core;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

public record Verdict(String caseId, String prompt, Expectation expectation, Threshold threshold, List<Choice> choices) {

    private static final String NO_TOOL = "no tool";

    public Verdict {
        choices = List.copyOf(choices);
    }

    public static Verdict of(String caseId, String prompt, Expectation expectation, Threshold threshold,
            List<Choice> choices) {
        if (choices.size() != threshold.trials()) {
            throw new IllegalArgumentException(threshold.trials() + " trials expected, " + choices.size()
                    + " choices received");
        }
        return new Verdict(caseId, prompt, expectation, threshold, choices);
    }

    public long conforming() {
        return choices.stream().filter(expectation::matches).count();
    }

    public boolean passed() {
        return threshold.isMetBy(conforming());
    }

    public Wilson.Interval wilson() {
        return Wilson.interval95(conforming(), choices.size());
    }

    public Map<String, Long> distribution() {
        Map<String, Long> counts = new TreeMap<>(choices.stream()
                .collect(Collectors.groupingBy(choice -> choice.isNoTool() ? NO_TOOL : choice.tool(), Collectors.counting())));
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
    }

    public String summary() {
        return expectation + ": " + conforming() + " out of " + choices.size() + " (" + threshold + "), Wilson 95%: "
                + wilson();
    }

    public String message() {
        StringBuilder text = new StringBuilder("tool choice below threshold for case '").append(caseId).append("': \"")
                .append(prompt).append("\"\n")
                .append("expected: ").append(expectation).append(", ").append(threshold).append('\n')
                .append("actual  : ").append(conforming()).append(" out of ").append(choices.size())
                .append(" (Wilson 95%: ").append(wilson()).append(")\n")
                .append("choices : ").append(distribution().entrySet().stream()
                        .map(e -> e.getKey() + " ×" + e.getValue()).collect(Collectors.joining(", ")));
        for (int i = 0; i < choices.size(); i++) {
            text.append("\n  ").append(i + 1).append(". ").append(choices.get(i));
        }
        return text.toString();
    }
}
