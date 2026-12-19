package io.github.mekkiamiri.toolchoice.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;

public record CatalogFingerprint(String sha256, SortedMap<String, String> tools) {

    private static final char FIELD_SEPARATOR = '\u001F';
    private static final char TOOL_SEPARATOR = '\u001E';

    public CatalogFingerprint(String sha256, Map<String, String> tools) {
        this(sha256, tools == null ? null : new TreeMap<>(tools));
    }

    public CatalogFingerprint {
        if (sha256 == null || !sha256.matches("[0-9a-fA-F]{64}")) {
            throw new IllegalArgumentException("invalid sha256: " + sha256);
        }
        sha256 = sha256.toLowerCase(Locale.ROOT);
        tools = Collections.unmodifiableSortedMap(tools == null ? new TreeMap<>() : new TreeMap<>(tools));
    }

    public static CatalogFingerprint of(Catalog catalog) {
        StringBuilder all = new StringBuilder();
        TreeMap<String, String> perTool = new TreeMap<>();
        for (ToolDescriptor tool : catalog.tools()) {
            String definition = tool.name() + FIELD_SEPARATOR + tool.description() + FIELD_SEPARATOR + tool.inputSchema();
            all.append(definition).append(TOOL_SEPARATOR);
            perTool.put(tool.name(), Hashing.sha256(definition));
        }
        return new CatalogFingerprint(Hashing.sha256(all.toString()), perTool);
    }

    public boolean matches(CatalogFingerprint other) {
        return sha256.equals(other.sha256);
    }

    public List<String> changesSince(CatalogFingerprint recorded) {
        List<String> changes = new ArrayList<>();
        TreeSet<String> names = new TreeSet<>(tools.keySet());
        names.addAll(recorded.tools.keySet());
        for (String name : names) {
            String now = tools.get(name);
            String before = recorded.tools.get(name);
            if (now == null) {
                changes.add("tool '" + name + "' disappeared");
            } else if (before == null) {
                changes.add("tool '" + name + "' appeared");
            } else if (!now.equals(before)) {
                changes.add("definition of '" + name + "' changed (description or input schema)");
            }
        }
        if (changes.isEmpty() && !matches(recorded)) {
            changes.add("catalog changed (no per-tool fingerprint recorded)");
        }
        return changes;
    }

    public String shortSha() {
        return sha256.substring(0, 12);
    }

    @Override
    public String toString() {
        return shortSha();
    }
}
