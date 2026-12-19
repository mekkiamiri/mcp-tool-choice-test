package io.github.mekkiamiri.toolchoice.contract;

import java.net.URI;

public final class McpContractAssertions {

    private McpContractAssertions() {
    }

    public static McpContractAssert assertThat(McpContract contract) {
        return new McpContractAssert(contract, ApprovalSettings.current());
    }

    public static McpContractAssert assertThat(URI server) {
        return assertThat(McpContract.read(server));
    }
}
