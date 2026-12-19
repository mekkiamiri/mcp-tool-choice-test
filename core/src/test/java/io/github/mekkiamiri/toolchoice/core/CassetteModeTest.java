package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Map;

import org.junit.jupiter.api.Test;

class CassetteModeTest {

    @Test
    void a_mode_is_read_whatever_its_case_and_spaces() {
        assertThat(CassetteMode.parse(" Record ")).isEqualTo(CassetteMode.RECORD);
        assertThat(CassetteMode.parse("replay")).isEqualTo(CassetteMode.REPLAY);
        assertThat(CassetteMode.parse("AUTO")).isEqualTo(CassetteMode.AUTO);
        assertThat(CassetteMode.parse("live")).isEqualTo(CassetteMode.LIVE);
    }

    @Test
    void a_misspelled_mode_fails_instead_of_guessing() {
        assertThatIllegalArgumentException().isThrownBy(() -> CassetteMode.parse("recrod"))
                .withMessage("unknown tool choice mode 'recrod' (replay, auto, record or live)");
    }

    @Test
    void each_mode_says_whether_it_may_call_the_model_and_write() {
        assertThat(CassetteMode.REPLAY.mayCallModel()).isFalse();
        assertThat(CassetteMode.REPLAY.writes()).isFalse();
        assertThat(CassetteMode.AUTO.mayCallModel()).isTrue();
        assertThat(CassetteMode.AUTO.writes()).isTrue();
        assertThat(CassetteMode.RECORD.mayCallModel()).isTrue();
        assertThat(CassetteMode.RECORD.writes()).isTrue();
        assertThat(CassetteMode.LIVE.mayCallModel()).isTrue();
        assertThat(CassetteMode.LIVE.writes()).isFalse();
    }

    @Test
    void the_system_property_wins_over_everything() {
        assertThat(EffectiveMode.resolve(new ModeSources("live", "record", "auto", true)).mode())
                .isEqualTo(CassetteMode.LIVE);
    }

    @Test
    void the_environment_wins_over_the_declared_mode() {
        assertThat(EffectiveMode.resolve(new ModeSources(" ", "live", "record", false)).mode())
                .isEqualTo(CassetteMode.LIVE);
    }

    @Test
    void the_declared_mode_wins_over_the_defaults() {
        assertThat(EffectiveMode.resolve(new ModeSources(null, "", "record", false)).mode())
                .isEqualTo(CassetteMode.RECORD);
        assertThat(EffectiveMode.resolve(new ModeSources(null, null, "live", true)).mode())
                .isEqualTo(CassetteMode.LIVE);
    }

    @Test
    void without_any_choice_ci_replays_and_a_workstation_auto_records() {
        EffectiveMode ci = EffectiveMode.resolve(new ModeSources(null, null, null, true));
        EffectiveMode local = EffectiveMode.resolve(new ModeSources(null, null, "", false));

        assertThat(ci.mode()).isEqualTo(CassetteMode.REPLAY);
        assertThat(ci.downgrade()).isEmpty();
        assertThat(local.mode()).isEqualTo(CassetteMode.AUTO);
    }

    @Test
    void ci_never_writes_so_auto_and_record_are_downgraded_with_a_reason() {
        EffectiveMode record = EffectiveMode.resolve(new ModeSources("record", null, null, true));
        EffectiveMode auto = EffectiveMode.resolve(new ModeSources(null, null, "auto", true));

        assertThat(record.mode()).isEqualTo(CassetteMode.REPLAY);
        assertThat(record.requested()).isEqualTo(CassetteMode.RECORD);
        assertThat(record.downgrade()).contains("CI detected: RECORD downgraded to REPLAY, a CI run never writes a cassette");
        assertThat(record).hasToString("REPLAY (RECORD requested, downgraded in CI)");
        assertThat(auto.mode()).isEqualTo(CassetteMode.REPLAY);
    }

    @Test
    void outside_ci_the_requested_mode_is_kept() {
        EffectiveMode record = EffectiveMode.resolve(new ModeSources("record", null, null, false));

        assertThat(record.mode()).isEqualTo(CassetteMode.RECORD);
        assertThat(record.downgrade()).isEmpty();
        assertThat(record).hasToString("RECORD");
    }

    @Test
    void ci_is_detected_from_ci_or_github_actions() {
        assertThat(ModeSources.from(null, "", Map.of("CI", "true")).ci()).isTrue();
        assertThat(ModeSources.from(null, "", Map.of("GITHUB_ACTIONS", "TRUE")).ci()).isTrue();
        assertThat(ModeSources.from(null, "", Map.of("CI", "false")).ci()).isFalse();
        assertThat(ModeSources.from(null, "", Map.of()).ci()).isFalse();
    }

    @Test
    void the_environment_mode_comes_from_toolchoice_mode() {
        ModeSources sources = ModeSources.from("live", "record", Map.of("TOOLCHOICE_MODE", "auto"));

        assertThat(sources).isEqualTo(new ModeSources("live", "auto", "record", false));
    }
}
