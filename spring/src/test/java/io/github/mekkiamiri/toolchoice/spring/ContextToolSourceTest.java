package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerJsonMapperAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerModernAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.ModernToolCallbackConverterAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.annotations.McpServerAnnotationScannerAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.annotations.ModernServerSpecificationFactoryAutoConfiguration;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import io.github.mekkiamiri.toolchoice.spring.club.ClubMcpServer;
import io.modelcontextprotocol.modern.McpSchema;
import io.modelcontextprotocol.modern.server.McpRequestContext;
import io.modelcontextprotocol.modern.server.feature.McpAsyncTool;
import io.modelcontextprotocol.modern.server.feature.McpAsyncToolRepository;
import io.modelcontextprotocol.modern.server.feature.McpSyncTool;
import io.modelcontextprotocol.modern.server.feature.McpSyncToolRepository;
import io.modelcontextprotocol.modern.server.feature.ToolsPage;
import reactor.core.publisher.Mono;

class ContextToolSourceTest {

    static final String CLUB_CATALOG = "063bcdc292ba790e7ab596041c9d25bf7ce8f905e918147a4bc6a7e27cd28219";

    static final AutoConfigurations MCP_SERVER = AutoConfigurations.of(McpServerJsonMapperAutoConfiguration.class,
            McpServerAutoConfiguration.class, McpServerModernAutoConfiguration.class,
            ModernToolCallbackConverterAutoConfiguration.class, McpServerAnnotationScannerAutoConfiguration.class,
            ModernServerSpecificationFactoryAutoConfiguration.class);

    static McpSchema.Tool tool(String name) {
        return McpSchema.Tool.builder(name, Map.<String, Object>of("type", "object")).description(name + " tool.").build();
    }

    static class Faq {

        @Tool(name = "faq", description = "Answers a frequent question.")
        String faq(String question) {
            return question;
        }
    }

    static class OtherFaq {

        @Tool(name = "faq", description = "Another FAQ.")
        String faq(String question) {
            return question;
        }
    }

    static class Schedule {

        @Tool(name = "match_schedule", description = "Gives the schedule.")
        String schedule(String team) {
            return team;
        }
    }

    record PagedRepository(List<List<McpSchema.Tool>> pages) implements McpSyncToolRepository {

        @Override
        public ToolsPage list(McpRequestContext context, String cursor) {
            int index = cursor == null ? 0 : Integer.parseInt(cursor);
            String next = index + 1 < pages.size() ? String.valueOf(index + 1) : null;
            return new ToolsPage(pages.get(index), next, null, null);
        }

        @Override
        public McpSyncTool find(McpRequestContext context, String name) {
            return null;
        }
    }

    record AsyncRepository(List<McpSchema.Tool> tools) implements McpAsyncToolRepository {

        @Override
        public Mono<ToolsPage> list(McpRequestContext context, String cursor) {
            return cursor == null ? Mono.just(new ToolsPage(tools.subList(0, 1), "1", null, null))
                    : Mono.just(ToolsPage.of(tools.subList(1, tools.size())));
        }

        @Override
        public Mono<McpAsyncTool> find(McpRequestContext context, String name) {
            return Mono.empty();
        }
    }

    static class FailingRepository implements McpSyncToolRepository {

        @Override
        public ToolsPage list(McpRequestContext context, String cursor) {
            throw new NullPointerException("context");
        }

        @Override
        public McpSyncTool find(McpRequestContext context, String name) {
            return null;
        }
    }

    @Test
    void the_club_tools_read_from_the_modern_repository_have_the_fingerprint_of_the_committed_cassette() {
        new ApplicationContextRunner().withConfiguration(MCP_SERVER).withUserConfiguration(ClubMcpServer.class)
                .withPropertyValues("spring.ai.mcp.server.protocol=MODERN")
                .run(context -> {
                    Catalog catalog = new ContextToolSource(context).catalog();

                    assertThat(catalog.names()).containsExactly("match_schedule", "refund_ticket", "ticket_info");
                    assertThat(catalog.tool("refund_ticket")).map(ToolDescriptor::description).contains(ClubMcpServer.REFUND);
                    assertThat(catalog.fingerprint().sha256()).isEqualTo(CLUB_CATALOG);
                });
    }

    @Test
    void every_page_of_a_custom_repository_is_read() {
        new ApplicationContextRunner()
                .withBean(McpSyncToolRepository.class, () -> new PagedRepository(List.of(List.of(tool("a"), tool("b")),
                        List.of(tool("c")), List.of(tool("d")))))
                .run(context -> assertThat(new ContextToolSource(context).catalog().names())
                        .containsExactly("a", "b", "c", "d"));
    }

    @Test
    void an_async_repository_is_read_page_after_page() {
        new ApplicationContextRunner()
                .withBean(McpAsyncToolRepository.class, () -> new AsyncRepository(List.of(tool("x"), tool("y"), tool("z"))))
                .run(context -> assertThat(new ContextToolSource(context).catalog().names())
                        .containsExactly("x", "y", "z"));
    }

    @Test
    void sync_and_async_repositories_add_up() {
        new ApplicationContextRunner()
                .withBean(McpSyncToolRepository.class, () -> new PagedRepository(List.of(List.of(tool("a")))))
                .withBean(McpAsyncToolRepository.class, () -> new AsyncRepository(List.of(tool("x"), tool("y"))))
                .run(context -> assertThat(new ContextToolSource(context).catalog().names())
                        .containsExactly("a", "x", "y"));
    }

    @Test
    void without_repository_the_tool_callbacks_and_providers_are_converted_like_spring_ai_does() {
        new ApplicationContextRunner()
                .withBean("faq", ToolCallback.class, () -> ToolCallbacks.from(new Faq())[0])
                .withBean(ToolCallbackProvider.class,
                        () -> MethodToolCallbackProvider.builder().toolObjects(new Schedule()).build())
                .run(context -> {
                    Catalog catalog = new ContextToolSource(context).catalog();

                    assertThat(catalog.names()).containsExactly("faq", "match_schedule");
                    assertThat(catalog.tool("faq")).map(ToolDescriptor::description).contains("Answers a frequent question.");
                    assertThat(catalog.tool("faq")).map(ToolDescriptor::inputSchema).get().asString()
                            .contains("\"question\"");
                });
    }

    @Test
    void a_repository_wins_over_the_callbacks() {
        new ApplicationContextRunner()
                .withBean(McpSyncToolRepository.class, () -> new PagedRepository(List.of(List.of(tool("a")))))
                .withBean("faq", ToolCallback.class, () -> ToolCallbacks.from(new Faq())[0])
                .run(context -> assertThat(new ContextToolSource(context).catalog().names()).containsExactly("a"));
    }

    @Test
    void two_tools_with_the_same_name_fail_with_both_sources() {
        new ApplicationContextRunner()
                .withBean("faq", ToolCallback.class, () -> ToolCallbacks.from(new Faq())[0])
                .withBean("otherFaq", ToolCallback.class, () -> ToolCallbacks.from(new OtherFaq())[0])
                .run(context -> assertThatIllegalStateException()
                        .isThrownBy(() -> new ContextToolSource(context).catalog())
                        .withMessage("tool 'faq' is declared twice in the application context (beans 'faq' and 'otherFaq')"));
    }

    @Test
    void an_empty_context_fails_with_what_to_declare() {
        new ApplicationContextRunner().run(context -> assertThatIllegalStateException()
                .isThrownBy(() -> new ContextToolSource(context).catalog())
                .withMessage("no MCP tool in the application context: declare @McpTool methods, ToolCallback or "
                        + "ToolCallbackProvider beans, or List<McpSyncTool> beans with the MCP server starter"));
    }

    @Test
    void a_repository_that_needs_a_request_context_fails_with_its_bean_name() {
        new ApplicationContextRunner()
                .withBean("customTools", McpSyncToolRepository.class, FailingRepository::new)
                .run(context -> assertThatIllegalStateException()
                        .isThrownBy(() -> new ContextToolSource(context).catalog())
                        .withMessage("cannot list the tools of repository bean 'customTools' outside an MCP request: context")
                        .withCauseInstanceOf(NullPointerException.class));
    }

    static McpSyncToolRepository pages(int count) {
        return new McpSyncToolRepository() {
            @Override
            public ToolsPage list(McpRequestContext context, String cursor) {
                int page = cursor == null ? 1 : Integer.parseInt(cursor);
                return new ToolsPage(List.of(tool("t" + page)), page < count ? String.valueOf(page + 1) : null, null, null);
            }

            @Override
            public McpSyncTool find(McpRequestContext context, String name) {
                return null;
            }
        };
    }

    @Test
    void a_thousand_pages_are_read_and_one_more_is_refused() {
        new ApplicationContextRunner().withBean("thousand", McpSyncToolRepository.class, () -> pages(1000))
                .run(context -> assertThat(new ContextToolSource(context).catalog().names()).hasSize(1000));
        new ApplicationContextRunner().withBean("more", McpSyncToolRepository.class, () -> pages(1001))
                .run(context -> assertThatIllegalStateException().isThrownBy(() -> new ContextToolSource(context).catalog())
                        .withMessage("repository bean 'more' returned more than 1000 pages of tools"));
    }

    @Test
    void a_repository_that_never_ends_its_pages_is_stopped() {
        McpSyncToolRepository endless = new McpSyncToolRepository() {
            @Override
            public ToolsPage list(McpRequestContext context, String cursor) {
                return new ToolsPage(List.of(), "again", null, null);
            }

            @Override
            public McpSyncTool find(McpRequestContext context, String name) {
                return null;
            }
        };
        new ApplicationContextRunner().withBean("endless", McpSyncToolRepository.class, () -> endless)
                .run(context -> assertThatIllegalStateException()
                        .isThrownBy(() -> new ContextToolSource(context).catalog())
                        .withMessage("repository bean 'endless' returned more than 1000 pages of tools"));
    }
}
