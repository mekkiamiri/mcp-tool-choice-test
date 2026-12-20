package io.github.mekkiamiri.toolchoice.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.Choice;
import io.github.mekkiamiri.toolchoice.core.ToolDescriptor;

class ToolChoiceTestExecutionListenerTest {

    @TempDir
    Path dir;

    static TestContext context(GenericApplicationContext application, Method method) {
        return new TestContext() {
            @Override
            public boolean hasApplicationContext() {
                return true;
            }

            @Override
            public org.springframework.context.ApplicationContext getApplicationContext() {
                return application;
            }

            @Override
            public void publishEvent(java.util.function.Function<TestContext, ? extends org.springframework.context.ApplicationEvent> eventFactory) {
            }

            @Override
            public Class<?> getTestClass() {
                return ToolChoiceTestExecutionListenerTest.class;
            }

            @Override
            public Object getTestInstance() {
                return null;
            }

            @Override
            public Method getTestMethod() {
                return method;
            }

            @Override
            public Throwable getTestException() {
                return null;
            }

            @Override
            public void markApplicationContextDirty(org.springframework.test.annotation.DirtiesContext.HierarchyMode mode) {
            }

            @Override
            public void updateState(Object testInstance, Method testMethod, Throwable testException) {
            }

            @Override
            public void setAttribute(String name, Object value) {
            }

            @Override
            public Object getAttribute(String name) {
                return null;
            }

            @Override
            public Object removeAttribute(String name) {
                return null;
            }

            @Override
            public boolean hasAttribute(String name) {
                return false;
            }

            @Override
            public String[] attributeNames() {
                return new String[0];
            }
        };
    }

    @Test
    void the_listener_starts_and_finishes_the_current_test_of_the_tester() throws Exception {
        ToolChoiceTester tester = new ToolChoiceTester(new ToolChoiceProperties("record", null, null, 1, dir, false),
                () -> new Catalog(List.of(new ToolDescriptor("faq", "FAQ.", "{}"))),
                () -> new ScriptedChoiceModel("m", Choice.none("Hi.")));
        GenericApplicationContext application = new GenericApplicationContext();
        application.registerBean(ToolChoiceTester.class, () -> tester);
        application.refresh();
        TestContext context = context(application,
                getClass().getDeclaredMethod("the_listener_starts_and_finishes_the_current_test_of_the_tester"));
        ToolChoiceTestExecutionListener listener = new ToolChoiceTestExecutionListener();

        listener.beforeTestMethod(context);
        assertThat(tester.prompt("Hello!").result().caseId())
                .isEqualTo("ToolChoiceTestExecutionListenerTest.the_listener_starts_and_finishes_the_current_test_of_the_tester #1");
        listener.afterTestMethod(context);

        assertThatThrownBy(() -> tester.prompt("Hello!").result()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void a_context_without_tester_is_left_alone() throws Exception {
        GenericApplicationContext application = new GenericApplicationContext();
        application.refresh();
        TestContext context = context(application, getClass().getDeclaredMethod("a_context_without_tester_is_left_alone"));

        new ToolChoiceTestExecutionListener().beforeTestMethod(context);
        new ToolChoiceTestExecutionListener().afterTestMethod(context);
    }

    @Test
    void the_listener_runs_after_dependency_injection() {
        assertThat(new ToolChoiceTestExecutionListener().getOrder())
                .isGreaterThan(new DependencyInjectionTestExecutionListener().getOrder());
    }
}
