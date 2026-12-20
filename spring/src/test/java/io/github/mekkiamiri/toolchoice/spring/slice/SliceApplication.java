package io.github.mekkiamiri.toolchoice.spring.slice;

import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication(proxyBeanMethods = false)
public class SliceApplication {

    static class Faq {

        @Tool(name = "faq", description = "Answers a frequent question.")
        String faq(String question) {
            return question;
        }
    }

    @Bean
    ToolCallback faq() {
        return ToolCallbacks.from(new Faq())[0];
    }
}
