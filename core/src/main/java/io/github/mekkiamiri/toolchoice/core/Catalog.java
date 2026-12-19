package io.github.mekkiamiri.toolchoice.core;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public record Catalog(List<ToolDescriptor> tools) {

    public Catalog {
        Set<String> names = new HashSet<>();
        for (ToolDescriptor tool : tools) {
            if (!names.add(tool.name())) {
                throw new IllegalArgumentException("tool '" + tool.name() + "' declared twice in the catalog");
            }
        }
        tools = tools.stream().sorted(Comparator.comparing(ToolDescriptor::name)).toList();
    }

    public List<String> names() {
        return tools.stream().map(ToolDescriptor::name).toList();
    }

    public Optional<ToolDescriptor> tool(String name) {
        return tools.stream().filter(tool -> tool.name().equals(name)).findFirst();
    }

    public CatalogFingerprint fingerprint() {
        return CatalogFingerprint.of(this);
    }
}
