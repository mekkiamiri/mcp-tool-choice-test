package io.github.mekkiamiri.toolchoice.core;

import java.util.Locale;

public enum CassetteMode {
    REPLAY(false, false),
    AUTO(true, true),
    RECORD(true, true),
    LIVE(true, false);

    private final boolean mayCallModel;
    private final boolean writes;

    CassetteMode(boolean mayCallModel, boolean writes) {
        this.mayCallModel = mayCallModel;
        this.writes = writes;
    }

    public static CassetteMode parse(String value) {
        String read = value.strip().toUpperCase(Locale.ROOT);
        for (CassetteMode mode : values()) {
            if (mode.name().equals(read)) {
                return mode;
            }
        }
        throw new IllegalArgumentException("unknown tool choice mode '" + value + "' (replay, auto, record or live)");
    }

    public boolean mayCallModel() {
        return mayCallModel;
    }

    public boolean writes() {
        return writes;
    }
}
