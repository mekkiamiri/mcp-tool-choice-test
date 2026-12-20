package io.github.mekkiamiri.toolchoice.spring;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import io.github.mekkiamiri.toolchoice.core.ChoiceModel;
import io.github.mekkiamiri.toolchoice.core.ToolSource;

@AutoConfiguration
@EnableConfigurationProperties(ToolChoiceProperties.class)
public class ToolChoiceAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    ToolSource toolChoiceToolSource(ListableBeanFactory beans) {
        return new ContextToolSource(beans);
    }

    @Bean
    @ConditionalOnMissingBean
    McpContractTester mcpContractTester(ToolChoiceProperties properties, ListableBeanFactory beans) {
        return new McpContractTester(properties, new ContextContractSource(beans)::contract);
    }

    @Bean
    @ConditionalOnMissingBean
    ToolChoiceTester toolChoiceTester(ToolChoiceProperties properties, ToolSource tools, ObjectProvider<ChoiceModel> models,
            ObjectProvider<ChatModel> chatModels) {
        return new ToolChoiceTester(properties, tools, () -> models.getIfAvailable(() -> {
            ChatModel chatModel = chatModels.getIfAvailable();
            return chatModel == null ? null : new ChatModelChoiceModel(chatModel, properties.model());
        }));
    }
}
