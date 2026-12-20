package io.github.mekkiamiri.toolchoice.spring;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.beans.factory.ListableBeanFactory;

import io.github.mekkiamiri.toolchoice.contract.McpContract;
import io.modelcontextprotocol.modern.server.feature.McpAsyncPromptRepository;
import io.modelcontextprotocol.modern.server.feature.McpAsyncResourceRepository;
import io.modelcontextprotocol.modern.server.feature.McpAsyncToolRepository;
import io.modelcontextprotocol.modern.server.feature.McpSyncPromptRepository;
import io.modelcontextprotocol.modern.server.feature.McpSyncResourceRepository;
import io.modelcontextprotocol.modern.server.feature.McpSyncToolRepository;

public final class ContextContractSource {

    private record Page(List<?> items, String nextCursor) {
    }

    private final ListableBeanFactory beans;

    public ContextContractSource(ListableBeanFactory beans) {
        this.beans = beans;
    }

    public McpContract contract() {
        Map<String, List<?>> sections = new LinkedHashMap<>();
        section(sections, "tools", McpSyncToolRepository.class, McpAsyncToolRepository.class,
                repository -> cursor -> {
                    var page = repository.list(null, cursor);
                    return new Page(page.tools(), page.nextCursor());
                },
                repository -> cursor -> {
                    var page = repository.list(null, cursor).block();
                    return new Page(page.tools(), page.nextCursor());
                });
        section(sections, "prompts", McpSyncPromptRepository.class, McpAsyncPromptRepository.class,
                repository -> cursor -> {
                    var page = repository.list(null, cursor);
                    return new Page(page.prompts(), page.nextCursor());
                },
                repository -> cursor -> {
                    var page = repository.list(null, cursor).block();
                    return new Page(page.prompts(), page.nextCursor());
                });
        section(sections, "resources", McpSyncResourceRepository.class, McpAsyncResourceRepository.class,
                repository -> cursor -> {
                    var page = repository.list(null, cursor);
                    return new Page(page.resources(), page.nextCursor());
                },
                repository -> cursor -> {
                    var page = repository.list(null, cursor).block();
                    return new Page(page.resources(), page.nextCursor());
                });
        section(sections, "resourceTemplates", McpSyncResourceRepository.class, McpAsyncResourceRepository.class,
                repository -> cursor -> {
                    var page = repository.listTemplates(null, cursor);
                    return new Page(page.resourceTemplates(), page.nextCursor());
                },
                repository -> cursor -> {
                    var page = repository.listTemplates(null, cursor).block();
                    return new Page(page.resourceTemplates(), page.nextCursor());
                });
        return McpContract.of(sections);
    }

    private <S, A> void section(Map<String, List<?>> sections, String field, Class<S> syncType, Class<A> asyncType,
            Function<S, Function<String, Page>> sync, Function<A, Function<String, Page>> async) {
        Map<String, S> syncBeans = beans.getBeansOfType(syncType);
        Map<String, A> asyncBeans = beans.getBeansOfType(asyncType);
        if (syncBeans.isEmpty() && asyncBeans.isEmpty()) {
            return;
        }
        List<Object> items = new ArrayList<>();
        syncBeans.values().forEach(repository -> items.addAll(pages(sync.apply(repository))));
        asyncBeans.values().forEach(repository -> items.addAll(pages(async.apply(repository))));
        sections.put(field, items);
    }

    private static List<?> pages(Function<String, Page> list) {
        List<Object> items = new ArrayList<>();
        String cursor = null;
        for (int page = 0; page < ContextToolSource.MAX_PAGES; page++) {
            Page current = list.apply(cursor);
            items.addAll(current.items());
            cursor = current.nextCursor();
            if (cursor == null) {
                return items;
            }
        }
        throw new IllegalStateException("a repository returned more than " + ContextToolSource.MAX_PAGES + " pages");
    }
}
