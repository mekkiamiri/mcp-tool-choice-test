package io.github.mekkiamiri.toolchoice.spring.club;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import io.github.mekkiamiri.toolchoice.core.Usage;
import io.github.mekkiamiri.toolchoice.spring.McpToolChoiceTest;
import io.github.mekkiamiri.toolchoice.spring.ToolChoiceResult;
import io.github.mekkiamiri.toolchoice.spring.ToolChoiceTester;

@Tag("model")
@McpToolChoiceTest(properties = {"toolchoice.system=" + ClubMcpServer.SYSTEM, "toolchoice.mode=record",
        "toolchoice.dir=target/model-run", "toolchoice.ci=false"})
@Import(ClubChatModel.class)
class ClubToolChoiceModelTest {

    static final double INPUT_USD_PER_MILLION = 0.10;
    static final double OUTPUT_USD_PER_MILLION = 0.50;

    @Autowired
    ToolChoiceTester toolChoice;

    @Test
    void the_real_model_refunds_a_sick_supporter() {
        ToolChoiceResult result = toolChoice.prompt(ClubToolChoiceTest.SICK).trials(5).result();
        print(result.usage());

        assertThat(result).calls("refund_ticket").withArgument("ticket", "B-2026-0042").atLeast(4);
    }

    @Test
    void the_real_model_answers_a_greeting_without_tool() {
        ToolChoiceResult result = toolChoice.prompt("Hello!").trials(2).result();
        print(result.usage());

        assertThat(result).callsNoTool().atLeast(2);
    }

    static void print(Usage usage) {
        double cost = (usage.inputTokens() * INPUT_USD_PER_MILLION + usage.outputTokens() * OUTPUT_USD_PER_MILLION)
                / 1_000_000;
        System.out.println(String.format(Locale.ROOT, "MODEL-USAGE %d in / %d out, about %.5f USD at list price",
                usage.inputTokens(), usage.outputTokens(), cost));
    }
}
