package io.github.mekkiamiri.toolchoice.spring.club;

import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ClubChatModel {

    @Bean
    public ChatModel anthropicChatModel() {
        AnthropicChatOptions.Builder options = AnthropicChatOptions.builder().model(ClubMcpServer.MODEL).maxTokens(1024);
        if (blank(System.getenv("ANTHROPIC_API_KEY")) && blank(System.getenv("ANTHROPIC_AUTH_TOKEN"))) {
            options.apiKey("replay-only");
        }
        return AnthropicChatModel.builder().options(options.build()).build();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
