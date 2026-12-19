package io.github.mekkiamiri.toolchoice.core;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeSet;

public sealed interface Expectation {

    boolean matches(Choice choice);

    static CallsTool calls(String tool) {
        return new CallsTool(tool, Map.of());
    }

    static Expectation callsOneOf(String... tools) {
        if (tools.length == 0) {
            throw new IllegalArgumentException("callsOneOf needs at least one tool name");
        }
        return new CallsOneOf(new TreeSet<>(Arrays.asList(tools)));
    }

    static Expectation callsNoTool() {
        return new CallsNoTool();
    }

    private static String requireName(String tool) {
        if (tool == null || tool.isBlank()) {
            throw new IllegalArgumentException("expected tool name is empty");
        }
        return tool;
    }

    record CallsTool(String tool, Map<String, Object> arguments) implements Expectation {

        public CallsTool {
            requireName(tool);
            arguments = Collections.unmodifiableMap(new LinkedHashMap<>(arguments));
        }

        public CallsTool withArgument(String name, Object value) {
            Map<String, Object> next = new LinkedHashMap<>(arguments);
            next.put(name, value);
            return new CallsTool(tool, next);
        }

        @Override
        public boolean matches(Choice choice) {
            return tool.equals(choice.tool()) && arguments.entrySet().stream()
                    .allMatch(expected -> choice.arguments().containsKey(expected.getKey())
                            && sameValue(expected.getValue(), choice.arguments().get(expected.getKey())));
        }

        static boolean sameValue(Object expected, Object actual) {
            if (expected instanceof Number e && actual instanceof Number a) {
                return new BigDecimal(e.toString()).compareTo(new BigDecimal(a.toString())) == 0;
            }
            if (expected == null || actual == null) {
                return expected == actual;
            }
            return Objects.equals(String.valueOf(expected), String.valueOf(actual));
        }

        @Override
        public String toString() {
            return arguments.isEmpty() ? tool + "(…)" : Choice.call(tool, arguments);
        }
    }

    record CallsOneOf(SortedSet<String> tools) implements Expectation {

        public CallsOneOf {
            tools.forEach(Expectation::requireName);
            tools = Collections.unmodifiableSortedSet(new TreeSet<>(tools));
        }

        @Override
        public boolean matches(Choice choice) {
            return !choice.isNoTool() && tools.contains(choice.tool());
        }

        @Override
        public String toString() {
            return "one of " + tools;
        }
    }

    record CallsNoTool() implements Expectation {

        @Override
        public boolean matches(Choice choice) {
            return choice.isNoTool();
        }

        @Override
        public String toString() {
            return "no tool";
        }
    }
}
