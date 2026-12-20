package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.mekkiamiri.toolchoice.core.ToolSource;

@SpringBootTest(classes = AutoConfigureToolChoiceTest.Tools.class, properties = {"toolchoice.trials=2", "toolchoice.ci=false"})
@AutoConfigureToolChoice
class AutoConfigureToolChoiceTest {

    static class Faq {

        @Tool(name = "faq", description = "Answers a frequent question.")
        String faq(String question) {
            return question;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Tools {

        @Bean
        ToolCallback faq() {
            return ToolCallbacks.from(new Faq())[0];
        }
    }

    @Autowired
    ToolChoiceProperties properties;

    @Autowired
    ToolSource tools;

    @Test
    void a_spring_boot_test_gets_the_properties_and_the_tool_source() {
        assertThat(properties.trials()).isEqualTo(2);
        assertThat(tools.catalog().names()).containsExactly("faq");
    }
}
