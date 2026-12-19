package io.github.mekkiamiri.toolchoice.core;

import java.util.Map;

public record ModeSources(String systemProperty, String environment, String declared, boolean ci) {

    public static ModeSources from(String systemProperty, String declared, Map<String, String> environment) {
        boolean ci = "true".equalsIgnoreCase(environment.get("CI"))
                || "true".equalsIgnoreCase(environment.get("GITHUB_ACTIONS"));
        return new ModeSources(systemProperty, environment.get("TOOLCHOICE_MODE"), declared, ci);
    }
}
