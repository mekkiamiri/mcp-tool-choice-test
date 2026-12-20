package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class SpiTest {

    @Test
    void a_tool_source_gives_a_catalog_and_a_choice_model_reports_unknown_usage_by_default() {
        Catalog catalog = new Catalog(List.of(new ToolDescriptor("faq", "FAQ.", "{}")));
        ToolSource source = () -> catalog;
        ChoiceModel model = new ChoiceModel() {
            @Override
            public Choice choose(Catalog tools, String system, String user) {
                return Choice.tool(tools.names().getFirst(), java.util.Map.of());
            }

            @Override
            public String modelId() {
                return "scripted";
            }
        };

        assertThat(model.choose(source.catalog(), "", "?")).isEqualTo(Choice.tool("faq", java.util.Map.of()));
        assertThat(model.lastUsage()).isEqualTo(Usage.UNKNOWN);
    }
}
