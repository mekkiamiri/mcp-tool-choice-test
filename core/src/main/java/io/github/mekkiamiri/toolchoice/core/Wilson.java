package io.github.mekkiamiri.toolchoice.core;

import java.util.Locale;

public final class Wilson {

    private static final double Z_95 = 1.959963984540054;

    private Wilson() {
    }

    public static Interval interval95(long successes, long trials) {
        if (trials < 1 || successes < 0 || successes > trials) {
            throw new IllegalArgumentException("impossible count: " + successes + " out of " + trials);
        }
        double n = trials;
        double p = successes / n;
        double z2 = Z_95 * Z_95;
        double denominator = 1 + z2 / n;
        double centre = (p + z2 / (2 * n)) / denominator;
        double margin = Z_95 * Math.sqrt(p * (1 - p) / n + z2 / (4 * n * n)) / denominator;
        return new Interval(Math.max(0, centre - margin), Math.min(1, centre + margin));
    }

    public record Interval(double low, double high) {

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%.2f – %.2f", low, high);
        }
    }
}
