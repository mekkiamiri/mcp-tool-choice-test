package io.github.mekkiamiri.toolchoice.spring;

import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import io.github.mekkiamiri.toolchoice.core.ToolSource;

@AutoConfiguration
@EnableConfigurationProperties(ToolChoiceProperties.class)
public class ToolChoiceAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    ToolSource toolChoiceToolSource(ListableBeanFactory beans) {
        return new ContextToolSource(beans);
    }
}
