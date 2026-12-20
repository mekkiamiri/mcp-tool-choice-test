package io.github.mekkiamiri.toolchoice.spring.slice;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

import io.github.mekkiamiri.toolchoice.spring.McpToolChoiceTest;

@McpToolChoiceTest(useDefaultFilters = false,
        includeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = BillingService.class),
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = RefundTools.class),
        properties = "spring.ai.mcp.server.protocol=MODERN")
class McpToolChoiceTestFiltersTest {

    @Autowired
    ApplicationContext context;

    @Test
    void include_and_exclude_filters_replace_the_default_ones() {
        assertThat(context.getBeansOfType(BillingService.class)).hasSize(1);
        assertThat(context.getBeansOfType(RefundTools.class)).isEmpty();
        assertThat(context.getBeansOfType(ScheduleTools.class)).isEmpty();
    }
}
