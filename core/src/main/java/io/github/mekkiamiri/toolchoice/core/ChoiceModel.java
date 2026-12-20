package io.github.mekkiamiri.toolchoice.core;

public interface ChoiceModel {

    Choice choose(Catalog catalog, String system, String user);

    String modelId();

    default Usage lastUsage() {
        return Usage.UNKNOWN;
    }
}
