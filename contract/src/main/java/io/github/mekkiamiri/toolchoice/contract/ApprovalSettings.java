package io.github.mekkiamiri.toolchoice.contract;

import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;

public record ApprovalSettings(Path directory, boolean approve, boolean ci) {

    public static ApprovalSettings current() {
        return from(System.getProperties(), System.getenv());
    }

    public static ApprovalSettings from(Properties properties, Map<String, String> environment) {
        String ci = properties.getProperty("mcpcontract.ci");
        return new ApprovalSettings(Path.of(properties.getProperty("mcpcontract.dir", "src/test/resources")),
                Boolean.parseBoolean(properties.getProperty("mcpcontract.approve")),
                ci != null ? Boolean.parseBoolean(ci)
                        : "true".equalsIgnoreCase(environment.get("CI"))
                                || "true".equalsIgnoreCase(environment.get("GITHUB_ACTIONS")));
    }

    public Path resolve(Path contract) {
        return contract.isAbsolute() ? contract : directory.resolve(contract);
    }

    public static Path received(Path approved) {
        String name = approved.getFileName().toString();
        String base = name.endsWith(".json") ? name.substring(0, name.length() - ".json".length()) : name;
        return approved.resolveSibling(base + ".received.json");
    }
}
