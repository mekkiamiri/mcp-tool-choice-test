package io.github.mekkiamiri.toolchoice.spring;

import org.springframework.core.Ordered;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.support.AbstractTestExecutionListener;

public final class ToolChoiceTestExecutionListener extends AbstractTestExecutionListener {

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 100;
    }

    @Override
    public void beforeTestMethod(TestContext testContext) {
        tester(testContext).ifAvailable(tester -> tester.start(testContext.getTestClass(),
                testContext.getTestMethod().getName()));
    }

    @Override
    public void afterTestMethod(TestContext testContext) {
        tester(testContext).ifAvailable(ToolChoiceTester::finish);
    }

    private static org.springframework.beans.factory.ObjectProvider<ToolChoiceTester> tester(TestContext testContext) {
        return testContext.getApplicationContext().getBeanProvider(ToolChoiceTester.class);
    }
}
