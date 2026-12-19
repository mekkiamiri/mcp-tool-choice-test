package io.github.mekkiamiri.toolchoice.core;

public record Usage(long inputTokens, long outputTokens) {

    public static final Usage UNKNOWN = new Usage(0, 0);

    public Usage plus(Usage other) {
        return new Usage(inputTokens + other.inputTokens, outputTokens + other.outputTokens);
    }
}
