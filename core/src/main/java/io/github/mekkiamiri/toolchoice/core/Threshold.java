package io.github.mekkiamiri.toolchoice.core;

public record Threshold(int atLeast, int trials) {

    public Threshold {
        if (trials < 1 || atLeast < 1 || atLeast > trials) {
            throw new IllegalArgumentException("impossible threshold: at least " + atLeast + " out of " + trials);
        }
    }

    public boolean isMetBy(long conforming) {
        return conforming >= atLeast;
    }

    @Override
    public String toString() {
        return "at least " + atLeast + " out of " + trials;
    }
}
