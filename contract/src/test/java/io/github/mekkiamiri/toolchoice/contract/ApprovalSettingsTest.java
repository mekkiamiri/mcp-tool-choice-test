package io.github.mekkiamiri.toolchoice.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.Test;

class ApprovalSettingsTest {

    static Properties properties(String... pairs) {
        Properties properties = new Properties();
        for (int i = 0; i < pairs.length; i += 2) {
            properties.setProperty(pairs[i], pairs[i + 1]);
        }
        return properties;
    }

    @Test
    void by_default_contracts_live_in_test_resources_nothing_is_approved_and_ci_is_off() {
        assertThat(ApprovalSettings.from(properties(), Map.of()))
                .isEqualTo(new ApprovalSettings(Path.of("src/test/resources"), false, false));
    }

    @Test
    void approval_and_directory_come_from_system_properties() {
        assertThat(ApprovalSettings.from(properties("mcpcontract.approve", "true", "mcpcontract.dir", "contracts"), Map.of()))
                .isEqualTo(new ApprovalSettings(Path.of("contracts"), true, false));
        assertThat(ApprovalSettings.from(properties("mcpcontract.approve", "yes"), Map.of()).approve()).isFalse();
    }

    @Test
    void ci_is_detected_from_the_environment() {
        assertThat(ApprovalSettings.from(properties(), Map.of("CI", "true")).ci()).isTrue();
        assertThat(ApprovalSettings.from(properties(), Map.of("CI", "TRUE")).ci()).isTrue();
        assertThat(ApprovalSettings.from(properties(), Map.of("GITHUB_ACTIONS", "true")).ci()).isTrue();
        assertThat(ApprovalSettings.from(properties(), Map.of("CI", "false", "GITHUB_ACTIONS", "false")).ci()).isFalse();
    }

    @Test
    void an_explicit_ci_property_wins_over_the_environment() {
        assertThat(ApprovalSettings.from(properties("mcpcontract.ci", "false"), Map.of("CI", "true")).ci()).isFalse();
        assertThat(ApprovalSettings.from(properties("mcpcontract.ci", "true"), Map.of()).ci()).isTrue();
    }

    @Test
    void the_current_settings_read_the_jvm() {
        assertThat(ApprovalSettings.current().directory())
                .isEqualTo(Path.of(System.getProperty("mcpcontract.dir", "src/test/resources")));
    }

    @Test
    void a_relative_contract_resolves_against_the_directory_and_an_absolute_one_stays() {
        ApprovalSettings settings = new ApprovalSettings(Path.of("src/test/resources"), false, false);

        assertThat(settings.resolve(Path.of("mcp-contract.json"))).isEqualTo(Path.of("src/test/resources/mcp-contract.json"));
        assertThat(settings.resolve(Path.of("/tmp/x/mcp-contract.json"))).isEqualTo(Path.of("/tmp/x/mcp-contract.json"));
    }

    @Test
    void the_received_file_sits_next_to_the_approved_one() {
        assertThat(ApprovalSettings.received(Path.of("a/mcp-contract.json"))).isEqualTo(Path.of("a/mcp-contract.received.json"));
        assertThat(ApprovalSettings.received(Path.of("a/contract"))).isEqualTo(Path.of("a/contract.received.json"));
        assertThat(ApprovalSettings.received(Path.of("contract.json"))).isEqualTo(Path.of("contract.received.json"));
    }
}
