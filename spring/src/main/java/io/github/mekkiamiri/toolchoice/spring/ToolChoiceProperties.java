package io.github.mekkiamiri.toolchoice.spring;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("toolchoice")
public final class ToolChoiceProperties {

    static final String DEFAULT_MODE = "replay";
    static final String RECORD_MODE = "record";

    private final String mode;
    private final String model;
    private final String system;
    private final int trials;
    private final Path dir;
    private final boolean ci;

    public ToolChoiceProperties(String mode, String model, String system, Integer trials, Path dir, Boolean ci) {
        this.mode = mode == null ? DEFAULT_MODE : mode.toLowerCase(Locale.ROOT);
        if (!DEFAULT_MODE.equals(this.mode) && !RECORD_MODE.equals(this.mode)) {
            throw new IllegalArgumentException("unknown toolchoice.mode '" + mode + "': use replay or record");
        }
        this.model = model;
        this.system = system == null ? "" : system;
        this.trials = trials == null ? 5 : trials;
        if (this.trials < 1) {
            throw new IllegalArgumentException("toolchoice.trials must be at least 1, got " + trials);
        }
        this.dir = dir == null ? Path.of("src/test/resources/tool-choice") : dir;
        this.ci = ci == null ? ci(System.getenv()) : ci;
        if (this.ci && recording()) {
            throw new IllegalArgumentException(
                    "record is refused under CI: approved files are written on a workstation, reviewed and committed");
        }
    }

    static boolean ci(Map<String, String> environment) {
        return "true".equalsIgnoreCase(environment.get("CI")) || "true".equalsIgnoreCase(environment.get("GITHUB_ACTIONS"));
    }

    public String mode() {
        return mode;
    }

    public boolean recording() {
        return RECORD_MODE.equals(mode);
    }

    public String model() {
        return model;
    }

    public String system() {
        return system;
    }

    public int trials() {
        return trials;
    }

    public Path dir() {
        return dir;
    }

    public boolean ci() {
        return ci;
    }
}
