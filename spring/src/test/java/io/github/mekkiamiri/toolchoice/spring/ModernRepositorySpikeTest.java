package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerJsonMapperAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerModernAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.ModernToolCallbackConverterAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.annotations.McpServerAnnotationScannerAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.annotations.ModernServerSpecificationFactoryAutoConfiguration;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.modelcontextprotocol.modern.McpSchema;
import io.modelcontextprotocol.modern.server.feature.McpSyncToolRepository;
import io.modelcontextprotocol.modern.server.feature.McpSyncTool;
import io.modelcontextprotocol.modern.server.feature.ToolsPage;

class ModernRepositorySpikeTest {

    static class Annotated {

        @McpTool(name = "annotated_tool", description = "An annotated tool.")
        String run(@McpToolParam(description = "A value.") String value) {
            return value;
        }
    }

    static class Callback {

        @Tool(name = "callback_tool", description = "A callback tool.")
        String run(String value) {
            return value;
        }
    }

    static class Provided {

        @Tool(name = "provided_tool", description = "A provided tool.")
        String run(String value) {
            return value;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Beans {

        @Bean
        Annotated annotated() {
            return new Annotated();
        }

        @Bean
        ToolCallback callback() {
            return ToolCallbacks.from(new Callback())[0];
        }

        @Bean
        ToolCallbackProvider provider() {
            return MethodToolCallbackProvider.builder().toolObjects(new Provided()).build();
        }

        @Bean
        List<McpSyncTool> listed() {
            return List.of(McpSyncTool.of(McpSchema.Tool.builder("listed_tool", Map.<String, Object>of("type", "object"))
                    .description("A listed tool.").build(), (context, request) -> null));
        }
    }

    final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(McpServerJsonMapperAutoConfiguration.class,
                    McpServerAutoConfiguration.class, McpServerModernAutoConfiguration.class,
                    ModernToolCallbackConverterAutoConfiguration.class,
                    McpServerAnnotationScannerAutoConfiguration.class,
                    ModernServerSpecificationFactoryAutoConfiguration.class))
            .withUserConfiguration(Beans.class)
            .withPropertyValues("spring.ai.mcp.server.protocol=MODERN", "spring.ai.mcp.server.name=spike",
                    "spring.ai.mcp.server.version=1.0.0");

    @Test
    void the_repository_lists_the_three_kinds_of_tools_without_web_transport_or_stdio() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            McpSyncToolRepository repository = context.getBean(McpSyncToolRepository.class);
            ToolsPage page = repository.list(null, null);
            assertThat(page.tools()).extracting(tool -> tool.name()).containsExactlyInAnyOrder("annotated_tool", "listed_tool", "callback_tool", "provided_tool");
            assertThat(page.nextCursor()).isNull();
        });
    }
}
