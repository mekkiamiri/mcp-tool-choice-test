package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class ThresholdTest {

    @Test
    void the_threshold_is_met_from_the_required_count() {
        Threshold threshold = new Threshold(4, 5);

        assertThat(threshold.isMetBy(3)).isFalse();
        assertThat(threshold.isMetBy(4)).isTrue();
        assertThat(threshold.isMetBy(5)).isTrue();
        assertThat(threshold).hasToString("at least 4 out of 5");
    }

    @Test
    void impossible_thresholds_are_refused() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Threshold(6, 5))
                .withMessage("impossible threshold: at least 6 out of 5");
        assertThatIllegalArgumentException().isThrownBy(() -> new Threshold(0, 5))
                .withMessage("impossible threshold: at least 0 out of 5");
        assertThatIllegalArgumentException().isThrownBy(() -> new Threshold(1, 0))
                .withMessage("impossible threshold: at least 1 out of 0");
    }

    @Test
    void the_extreme_valid_thresholds_are_accepted() {
        assertThat(new Threshold(1, 1).trials()).isEqualTo(1);
        assertThat(new Threshold(5, 5).atLeast()).isEqualTo(5);
    }
}
