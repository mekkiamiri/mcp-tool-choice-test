package io.github.mekkiamiri.toolchoice.springai;

import org.springframework.ai.chat.model.ChatModel;

import io.github.mekkiamiri.toolchoice.core.ChoiceEngine;
import io.github.mekkiamiri.toolchoice.core.ChoiceEngineProvider;

public final class SpringAiChoiceEngineProvider implements ChoiceEngineProvider {

    @Override
    public boolean supports(Object candidate) {
        return candidate instanceof ChatModel;
    }

    @Override
    public ChoiceEngine create(Object candidate) {
        return new SpringAiChoiceEngine((ChatModel) candidate);
    }
}
