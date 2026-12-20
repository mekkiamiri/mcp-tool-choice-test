package io.github.mekkiamiri.toolchoice.spring;

import java.util.ArrayList;
import java.util.List;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ChoiceModel;
import io.github.mekkiamiri.toolchoice.core.Usage;

final class ScriptedChoiceModel implements ChoiceModel {

    record Call(Catalog catalog, String system, String user) {
    }

    final List<Call> calls = new ArrayList<>();
    private final String modelId;
    private final List<Choice> script;

    ScriptedChoiceModel(String modelId, Choice... script) {
        this.modelId = modelId;
        this.script = List.of(script);
    }

    @Override
    public Choice choose(Catalog catalog, String system, String user) {
        calls.add(new Call(catalog, system, user));
        return script.get((calls.size() - 1) % script.size());
    }

    @Override
    public String modelId() {
        return modelId;
    }

    @Override
    public Usage lastUsage() {
        return new Usage(100, 10);
    }
}
