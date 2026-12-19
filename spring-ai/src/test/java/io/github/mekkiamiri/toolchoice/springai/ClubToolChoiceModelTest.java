package io.github.mekkiamiri.toolchoice.springai;

import static io.github.mekkiamiri.toolchoice.junit.ToolChoiceAssertions.assertThat;

import java.util.Locale;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import io.github.mekkiamiri.toolchoice.core.Usage;
import io.github.mekkiamiri.toolchoice.junit.ToolChoice;
import io.github.mekkiamiri.toolchoice.junit.ToolChoiceEngine;
import io.github.mekkiamiri.toolchoice.junit.ToolChoiceTest;
import io.github.mekkiamiri.toolchoice.springai.club.ClubMcpServer;

@Tag("model")
@SpringBootTest(classes = ClubMcpServer.class, webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = "server.port=47423")
@ToolChoiceTest(server = "http://localhost:47423/mcp", system = ClubMcpServer.SYSTEM, mode = "live")
class ClubToolChoiceModelTest {

    static final double INPUT_USD_PER_MILLION = 0.10;
    static final double OUTPUT_USD_PER_MILLION = 0.50;

    @Autowired
    @ToolChoiceEngine("haiku")
    ChatModel chatModel;

    @Test
    void the_real_model_refunds_a_sick_supporter(ToolChoice choice) {
        try {
            assertThat(choice.forPrompt(ClubToolChoiceTest.SICK))
                    .calls("refund_ticket")
                    .withArgument("ticket", "B-2026-0042")
                    .atLeast(4).outOf(5);
        } finally {
            print(choice.usage());
        }
    }

    @Test
    void the_real_model_answers_a_greeting_without_tool(ToolChoice choice) {
        try {
            assertThat(choice.forPrompt("Hello!")).callsNoTool().atLeast(2).outOf(2);
        } finally {
            print(choice.usage());
        }
    }

    static void print(Usage usage) {
        double cost = (usage.inputTokens() * INPUT_USD_PER_MILLION + usage.outputTokens() * OUTPUT_USD_PER_MILLION)
                / 1_000_000;
        System.out.println(String.format(Locale.ROOT, "MODEL-USAGE %d in / %d out, about %.5f USD at list price",
                usage.inputTokens(), usage.outputTokens(), cost));
    }
}
