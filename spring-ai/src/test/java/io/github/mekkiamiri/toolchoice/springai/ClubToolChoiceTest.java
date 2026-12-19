package io.github.mekkiamiri.toolchoice.springai;

import static io.github.mekkiamiri.toolchoice.junit.ToolChoiceAssertions.assertThat;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import io.github.mekkiamiri.toolchoice.junit.ToolChoice;
import io.github.mekkiamiri.toolchoice.junit.ToolChoiceEngine;
import io.github.mekkiamiri.toolchoice.junit.ToolChoiceTest;
import io.github.mekkiamiri.toolchoice.springai.club.ClubMcpServer;

@SpringBootTest(classes = ClubMcpServer.class, webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = "server.port=47421")
@ToolChoiceTest(server = "http://localhost:47421/mcp", system = ClubMcpServer.SYSTEM, mode = "replay")
class ClubToolChoiceTest {

    static final String SICK = "I am sick and cannot come on Saturday. My ticket is B-2026-0042.";

    @Autowired
    @ToolChoiceEngine("haiku")
    ChatModel chatModel;

    @Test
    void a_sick_supporter_is_refunded(ToolChoice choice) {
        assertThat(choice.forPrompt(SICK))
                .calls("refund_ticket")
                .withArgument("ticket", "B-2026-0042")
                .atLeast(4).outOf(5);
    }

    @Test
    void a_greeting_calls_no_tool(ToolChoice choice) {
        assertThat(choice.forPrompt("Hello!")).callsNoTool().atLeast(3).outOf(3);
    }

    @Test
    void a_kick_off_question_asks_the_schedule(ToolChoice choice) {
        assertThat(choice.forPrompt("What time does Saturday's home match start?"))
                .callsOneOf("match_schedule", "ticket_info").atLeast(2).outOf(3);
    }

    @AfterAll
    static void no_tool_of_the_real_server_was_executed() {
        org.assertj.core.api.Assertions.assertThat(ClubMcpServer.EXECUTIONS).hasValue(0);
    }
}
