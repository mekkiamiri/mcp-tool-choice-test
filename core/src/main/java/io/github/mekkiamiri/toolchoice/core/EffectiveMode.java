package io.github.mekkiamiri.toolchoice.core;

import java.util.Optional;
import java.util.stream.Stream;

public record EffectiveMode(CassetteMode mode, CassetteMode requested, Optional<String> downgrade) {

    public static EffectiveMode resolve(ModeSources sources) {
        CassetteMode requested = Stream.of(sources.systemProperty(), sources.environment(), sources.declared())
                .filter(value -> value != null && !value.isBlank())
                .findFirst()
                .map(CassetteMode::parse)
                .orElse(sources.ci() ? CassetteMode.REPLAY : CassetteMode.AUTO);
        if (sources.ci() && requested.writes()) {
            return new EffectiveMode(CassetteMode.REPLAY, requested, Optional.of("CI detected: " + requested
                    + " downgraded to REPLAY, a CI run never writes a cassette"));
        }
        return new EffectiveMode(requested, requested, Optional.empty());
    }

    @Override
    public String toString() {
        return downgrade.isPresent() ? mode + " (" + requested + " requested, downgraded in CI)" : mode.name();
    }
}
