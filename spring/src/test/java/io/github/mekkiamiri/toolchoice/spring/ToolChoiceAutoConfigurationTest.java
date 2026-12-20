package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;
import io.github.mekkiamiri.toolchoice.core.ToolSource;

class ToolChoiceAutoConfigurationTest {

    static class Faq {

        @Tool(name = "faq", description = "Answers a frequent question.")
        String faq(String question) {
            return question;
        }
    }

    final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ToolChoiceAutoConfiguration.class))
            .withPropertyValues("toolchoice.ci=false");

    @Test
    void the_properties_are_bound_from_any_property_source() {
        runner.withPropertyValues("toolchoice.mode=record", "toolchoice.model=claude-haiku-5-5",
                "toolchoice.system=You are the ticket office assistant.", "toolchoice.trials=3", "toolchoice.dir=target/tc")
                .run(context -> {
                    ToolChoiceProperties properties = context.getBean(ToolChoiceProperties.class);
                    assertThat(properties.recording()).isTrue();
                    assertThat(properties.model()).isEqualTo("claude-haiku-5-5");
                    assertThat(properties.system()).isEqualTo("You are the ticket office assistant.");
                    assertThat(properties.trials()).isEqualTo(3);
                    assertThat(properties.dir()).isEqualTo(Path.of("target/tc"));
                });
    }

    @Test
    void an_unknown_mode_fails_the_context() {
        runner.withPropertyValues("toolchoice.mode=live").run(context -> assertThat(context).hasFailed()
                .getFailure().rootCause().hasMessage("unknown toolchoice.mode 'live': use replay or record"));
    }

    @Test
    void record_under_ci_fails_the_context() {
        runner.withPropertyValues("toolchoice.mode=record", "toolchoice.ci=true").run(context -> assertThat(context)
                .hasFailed().getFailure().rootCause().hasMessageStartingWith("record is refused under CI"));
    }

    @Test
    void the_tool_source_reads_the_context() {
        runner.withBean("faq", ToolCallback.class, () -> ToolCallbacks.from(new Faq())[0])
                .run(context -> assertThat(context.getBean(ToolSource.class).catalog().names()).containsExactly("faq"));
    }

    @Test
    void a_tool_source_of_the_application_wins() {
        ToolSource own = () -> new Catalog(List.of(new ToolDescriptor("own", "Own.", "{}")));
        runner.withBean(ToolSource.class, () -> own)
                .run(context -> assertThat(context.getBean(ToolSource.class)).isSameAs(own));
    }

    @Test
    void the_annotation_imports_the_auto_configuration_listed_in_its_imports_file() throws Exception {
        List<String> imports = new String(getClass().getClassLoader()
                .getResourceAsStream("META-INF/spring/" + AutoConfigureToolChoice.class.getName() + ".imports")
                .readAllBytes()).lines().toList();

        assertThat(imports).containsExactly(ToolChoiceAutoConfiguration.class.getName());
    }
}
