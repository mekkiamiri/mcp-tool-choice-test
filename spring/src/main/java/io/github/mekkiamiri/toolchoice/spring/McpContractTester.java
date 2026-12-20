package io.github.mekkiamiri.toolchoice.spring;

import java.util.function.Supplier;

import org.assertj.core.api.AssertProvider;

import io.github.mekkiamiri.toolchoice.contract.McpContract;

public final class McpContractTester implements AssertProvider<McpContractTesterAssert> {

    private final ToolChoiceProperties properties;
    private final Supplier<McpContract> source;

    public McpContractTester(ToolChoiceProperties properties, Supplier<McpContract> source) {
        this.properties = properties;
        this.source = source;
    }

    public McpContract contract() {
        return source.get();
    }

    @Override
    public McpContractTesterAssert assertThat() {
        return new McpContractTesterAssert(contract(), properties);
    }
}
