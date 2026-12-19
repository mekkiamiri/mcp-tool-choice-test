package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class WilsonTest {

    @Test
    void four_out_of_five_gives_the_published_95_percent_interval() {
        Wilson.Interval interval = Wilson.interval95(4, 5);

        assertThat(interval.low()).isCloseTo(0.3755, within(1e-4));
        assertThat(interval.high()).isCloseTo(0.9638, within(1e-4));
        assertThat(interval).hasToString("0.38 – 0.96");
    }

    @Test
    void zero_out_of_five_starts_at_zero() {
        Wilson.Interval interval = Wilson.interval95(0, 5);

        assertThat(interval.low()).isCloseTo(0.0, within(1e-12));
        assertThat(interval.high()).isCloseTo(0.4345, within(1e-4));
    }

    @Test
    void five_out_of_five_ends_at_one() {
        Wilson.Interval interval = Wilson.interval95(5, 5);

        assertThat(interval.low()).isCloseTo(0.5655, within(1e-4));
        assertThat(interval.high()).isCloseTo(1.0, within(1e-12));
    }

    @Test
    void fourteen_out_of_fourteen_is_the_first_to_show_more_than_80_percent() {
        assertThat(Wilson.interval95(14, 14).low()).isCloseTo(0.7847, within(1e-4));
        assertThat(Wilson.interval95(30, 50).low()).isCloseTo(0.4618, within(1e-4));
        assertThat(Wilson.interval95(30, 50).high()).isCloseTo(0.7239, within(1e-4));
    }

    @Test
    void a_single_trial_is_a_valid_sample() {
        assertThat(Wilson.interval95(1, 1).high()).isCloseTo(1.0, within(1e-12));
        assertThat(Wilson.interval95(1, 1).low()).isCloseTo(0.2065, within(1e-4));
    }

    @Test
    void impossible_counts_are_refused() {
        assertThatIllegalArgumentException().isThrownBy(() -> Wilson.interval95(6, 5))
                .withMessage("impossible count: 6 out of 5");
        assertThatIllegalArgumentException().isThrownBy(() -> Wilson.interval95(-1, 5))
                .withMessage("impossible count: -1 out of 5");
        assertThatIllegalArgumentException().isThrownBy(() -> Wilson.interval95(0, 0))
                .withMessage("impossible count: 0 out of 0");
    }
}
