package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UsageTest {

    @Test
    void usages_add_up_input_and_output_tokens() {
        assertThat(new Usage(100, 10).plus(new Usage(5, 2))).isEqualTo(new Usage(105, 12));
        assertThat(Usage.UNKNOWN.plus(new Usage(3, 4))).isEqualTo(new Usage(3, 4));
    }
}
