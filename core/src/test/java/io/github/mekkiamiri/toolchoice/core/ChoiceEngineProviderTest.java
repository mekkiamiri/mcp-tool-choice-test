package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import org.junit.jupiter.api.Test;

class ChoiceEngineProviderTest {

    record FakeModel(String name) {
    }

    public static final class FakeModelProvider implements ChoiceEngineProvider {

        @Override
        public boolean supports(Object candidate) {
            return candidate instanceof FakeModel;
        }

        @Override
        public ChoiceEngine create(Object candidate) {
            String name = ((FakeModel) candidate).name();
            return new ChoiceEngine() {
                @Override
                public Choice choose(Catalog catalog, String systemPrompt, String userPrompt) {
                    return Choice.none(name);
                }

                @Override
                public String modelId() {
                    return name;
                }
            };
        }
    }

    @Test
    void an_engine_is_used_as_it_is() {
        ChoiceEngine engine = new FakeModelProvider().create(new FakeModel("m"));

        assertThat(ChoiceEngineProvider.adapt(engine)).isSameAs(engine);
    }

    @Test
    void another_object_is_adapted_by_the_provider_found_by_the_service_loader() {
        ChoiceEngine engine = ChoiceEngineProvider.adapt(new FakeModel("small"));

        assertThat(engine.modelId()).isEqualTo("small");
        assertThat(engine.lastUsage()).isEqualTo(Usage.UNKNOWN);
        assertThat(engine.executionAttempts()).isZero();
    }

    @Test
    void an_object_no_provider_supports_is_refused_with_its_type() {
        assertThatIllegalStateException().isThrownBy(() -> ChoiceEngineProvider.adapt("not a model"))
                .withMessage("no ChoiceEngineProvider supports java.lang.String: add the adapter module of your "
                        + "framework (for example mcp-tool-choice-test-spring-ai) or implement ChoiceEngine");
        assertThatIllegalStateException().isThrownBy(() -> ChoiceEngineProvider.adapt(null))
                .withMessage("the @ToolChoiceEngine field is null: is it injected before the test runs?");
    }
}
