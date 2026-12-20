package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.core.type.classreading.MetadataReaderFactory;
import org.springframework.core.type.classreading.SimpleMetadataReaderFactory;

import io.github.mekkiamiri.toolchoice.spring.slice.BillingService;
import io.github.mekkiamiri.toolchoice.spring.slice.ProvidedTools;
import io.github.mekkiamiri.toolchoice.spring.slice.RefundTools;
import io.github.mekkiamiri.toolchoice.spring.slice.ScheduleTools;

class McpToolChoiceTypeExcludeFilterTest {

    @McpToolChoiceTest
    static class AllTools {
    }

    @McpToolChoiceTest(tools = RefundTools.class)
    static class OnlyRefunds {
    }

    final MetadataReaderFactory factory = new SimpleMetadataReaderFactory();

    boolean excludes(Class<?> test, Class<?> component) throws Exception {
        return new McpToolChoiceTypeExcludeFilter(test).match(factory.getMetadataReader(component.getName()), factory);
    }

    @Test
    void by_default_tool_components_are_kept_and_other_components_excluded() throws Exception {
        assertThat(excludes(AllTools.class, RefundTools.class)).isFalse();
        assertThat(excludes(AllTools.class, ScheduleTools.class)).isFalse();
        assertThat(excludes(AllTools.class, ProvidedTools.class)).isFalse();
        assertThat(excludes(AllTools.class, BillingService.class)).isTrue();
    }

    @Test
    void the_tools_attribute_keeps_only_the_listed_classes() throws Exception {
        assertThat(excludes(OnlyRefunds.class, RefundTools.class)).isFalse();
        assertThat(excludes(OnlyRefunds.class, ScheduleTools.class)).isTrue();
        assertThat(excludes(OnlyRefunds.class, ProvidedTools.class)).isTrue();
        assertThat(excludes(OnlyRefunds.class, BillingService.class)).isTrue();
    }
}
