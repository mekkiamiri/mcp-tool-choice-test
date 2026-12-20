package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.github.mekkiamiri.toolchoice.contract.McpContract;
import io.github.mekkiamiri.toolchoice.spring.club.ClubMcpServer;
import io.modelcontextprotocol.modern.McpSchema;
import io.modelcontextprotocol.modern.server.McpRequestContext;
import io.modelcontextprotocol.modern.server.feature.McpAsyncPrompt;
import io.modelcontextprotocol.modern.server.feature.McpAsyncPromptRepository;
import io.modelcontextprotocol.modern.server.feature.McpAsyncResource;
import io.modelcontextprotocol.modern.server.feature.McpAsyncResourceRepository;
import io.modelcontextprotocol.modern.server.feature.McpSyncResource;
import io.modelcontextprotocol.modern.server.feature.McpSyncResourceRepository;
import io.modelcontextprotocol.modern.server.feature.PromptsPage;
import io.modelcontextprotocol.modern.server.feature.ResourceTemplatesPage;
import io.modelcontextprotocol.modern.server.feature.ResourcesPage;
import reactor.core.publisher.Mono;

class ContextContractSourceTest {

    @Test
    void the_club_contract_read_from_the_context_is_byte_identical_to_the_one_read_over_http() throws Exception {
        new ApplicationContextRunner().withConfiguration(ContextToolSourceTest.MCP_SERVER)
                .withUserConfiguration(ClubMcpServer.class).withPropertyValues("spring.ai.mcp.server.protocol=MODERN")
                .run(context -> assertThat(new ContextContractSource(context).contract().toJson())
                        .isEqualTo(Files.readString(Path.of("src/test/resources/tool-choice/mcp-contract.approved.json"))));
    }

    @Test
    void a_section_without_repository_bean_is_absent() {
        new ApplicationContextRunner().run(context -> assertThat(new ContextContractSource(context).contract())
                .isEqualTo(McpContract.parse("{}")));
    }

    static McpSchema.Resource resource(String uri) {
        return McpSchema.Resource.builder(uri, uri.substring(uri.lastIndexOf('/') + 1)).build();
    }

    record PagedResources() implements McpSyncResourceRepository {

        @Override
        public ResourcesPage list(McpRequestContext context, String cursor) {
            return cursor == null ? new ResourcesPage(List.of(resource("club://a")), "2", null, null)
                    : ResourcesPage.of(List.of(resource("club://b")));
        }

        @Override
        public ResourceTemplatesPage listTemplates(McpRequestContext context, String cursor) {
            return cursor == null ? new ResourceTemplatesPage(List.of(McpSchema.ResourceTemplate.builder("club://t/{id}", "t")
                    .build()), "2", null, null)
                    : ResourceTemplatesPage.of(List.of(McpSchema.ResourceTemplate.builder("club://u/{id}", "u").build()));
        }

        @Override
        public McpSyncResource find(McpRequestContext context, String uri) {
            return null;
        }
    }

    record AsyncPrompts() implements McpAsyncPromptRepository {

        @Override
        public Mono<PromptsPage> list(McpRequestContext context, String cursor) {
            return Mono.just(cursor == null ? new PromptsPage(List.of(McpSchema.Prompt.builder("b").build()), "2", null, null)
                    : PromptsPage.of(List.of(McpSchema.Prompt.builder("a").build())));
        }

        @Override
        public Mono<McpAsyncPrompt> find(McpRequestContext context, String name) {
            return Mono.empty();
        }
    }

    record AsyncResources() implements McpAsyncResourceRepository {

        @Override
        public Mono<ResourcesPage> list(McpRequestContext context, String cursor) {
            return Mono.just(ResourcesPage.of(List.of(resource("club://z"))));
        }

        @Override
        public Mono<McpAsyncResource> find(McpRequestContext context, String uri) {
            return Mono.empty();
        }
    }

    @Test
    void sync_and_async_tool_repositories_are_read_page_after_page() {
        new ApplicationContextRunner()
                .withBean(io.modelcontextprotocol.modern.server.feature.McpSyncToolRepository.class,
                        () -> new ContextToolSourceTest.PagedRepository(List.of(
                                List.of(ContextToolSourceTest.tool("a")), List.of(ContextToolSourceTest.tool("b")))))
                .withBean(io.modelcontextprotocol.modern.server.feature.McpAsyncToolRepository.class,
                        () -> new ContextToolSourceTest.AsyncRepository(List.of(ContextToolSourceTest.tool("x"),
                                ContextToolSourceTest.tool("y"))))
                .run(context -> assertThat(new ContextContractSource(context).contract().catalog().names())
                        .containsExactly("a", "b", "x", "y"));
    }

    @Test
    void a_thousand_pages_are_read_and_one_more_is_refused() {
        new ApplicationContextRunner()
                .withBean(io.modelcontextprotocol.modern.server.feature.McpSyncToolRepository.class,
                        () -> ContextToolSourceTest.pages(1000))
                .run(context -> assertThat(new ContextContractSource(context).contract().catalog().names()).hasSize(1000));
        new ApplicationContextRunner()
                .withBean(io.modelcontextprotocol.modern.server.feature.McpSyncToolRepository.class,
                        () -> ContextToolSourceTest.pages(1001))
                .run(context -> org.assertj.core.api.Assertions.assertThatIllegalStateException()
                        .isThrownBy(() -> new ContextContractSource(context).contract())
                        .withMessage("a repository returned more than 1000 pages"));
    }

    @Test
    void resources_and_templates_are_read_page_after_page() {
        new ApplicationContextRunner().withBean(McpSyncResourceRepository.class, PagedResources::new)
                .run(context -> {
                    McpContract contract = new ContextContractSource(context).contract();
                    assertThat(contract.section("resources")).get().asList().hasSize(2);
                    assertThat(contract.section("resourceTemplates")).get().asList().hasSize(2);
                    assertThat(contract.section("tools")).isEmpty();
                    assertThat(contract.section("prompts")).isEmpty();
                });
    }

    @Test
    void async_prompt_and_resource_repositories_are_read() {
        new ApplicationContextRunner().withBean(McpAsyncPromptRepository.class, AsyncPrompts::new)
                .withBean(McpAsyncResourceRepository.class, AsyncResources::new)
                .run(context -> {
                    McpContract contract = new ContextContractSource(context).contract();
                    assertThat(contract).isEqualTo(McpContract.of(Map.of(
                            "prompts", List.of(Map.of("name", "a"), Map.of("name", "b")),
                            "resources", List.of(Map.of("uri", "club://z", "name", "z")),
                            "resourceTemplates", List.of())));
                });
    }
}
