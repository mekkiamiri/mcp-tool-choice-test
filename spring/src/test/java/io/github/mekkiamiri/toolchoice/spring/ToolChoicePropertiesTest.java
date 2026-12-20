package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;

class ToolChoicePropertiesTest {

    @Test
    void the_defaults_replay_five_trials_from_the_test_resources() {
        ToolChoiceProperties properties = new ToolChoiceProperties(null, null, null, null, null, false);

        assertThat(properties.mode()).isEqualTo("replay");
        assertThat(properties.recording()).isFalse();
        assertThat(properties.model()).isNull();
        assertThat(properties.system()).isEmpty();
        assertThat(properties.trials()).isEqualTo(5);
        assertThat(properties.dir()).isEqualTo(Path.of("src/test/resources/tool-choice"));
        assertThat(properties.ci()).isFalse();
    }

    @Test
    void record_is_a_recording_mode_and_the_case_does_not_matter() {
        assertThat(new ToolChoiceProperties("record", "m", "s", 3, Path.of("x"), false).recording()).isTrue();
        assertThat(new ToolChoiceProperties("RECORD", null, null, null, null, false).mode()).isEqualTo("record");
        assertThat(new ToolChoiceProperties("Replay", null, null, null, null, false).recording()).isFalse();
    }

    @Test
    void an_unknown_mode_is_refused_with_the_two_known_ones() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ToolChoiceProperties("auto", null, null, null, null, false))
                .withMessage("unknown toolchoice.mode 'auto': use replay or record");
    }

    @Test
    void record_is_refused_under_ci() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ToolChoiceProperties("record", null, null, null, null, true))
                .withMessage("record is refused under CI: approved files are written on a workstation, reviewed and committed");
    }

    @Test
    void trials_below_one_are_refused() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ToolChoiceProperties(null, null, null, 0, null, false))
                .withMessage("toolchoice.trials must be at least 1, got 0");
        assertThat(new ToolChoiceProperties(null, null, null, 1, null, false).trials()).isEqualTo(1);
    }

    @Test
    void replay_is_allowed_under_ci() {
        assertThat(new ToolChoiceProperties("replay", null, null, null, null, true).ci()).isTrue();
    }

    @Test
    void ci_defaults_to_the_ci_variables() {
        assertThat(ToolChoiceProperties.ci(Map.of())).isFalse();
        assertThat(ToolChoiceProperties.ci(Map.of("CI", "true"))).isTrue();
        assertThat(ToolChoiceProperties.ci(Map.of("CI", "TRUE"))).isTrue();
        assertThat(ToolChoiceProperties.ci(Map.of("CI", "false"))).isFalse();
        assertThat(ToolChoiceProperties.ci(Map.of("GITHUB_ACTIONS", "true"))).isTrue();
        assertThat(ToolChoiceProperties.ci(Map.of("GITHUB_ACTIONS", "no"))).isFalse();
        assertThat(new ToolChoiceProperties(null, null, null, null, null, null).ci())
                .isEqualTo(ToolChoiceProperties.ci(System.getenv()));
    }
}
