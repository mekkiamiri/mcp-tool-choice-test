package io.github.mekkiamiri.toolchoice.spring.club;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import io.github.mekkiamiri.toolchoice.spring.McpToolChoiceTest;
import io.github.mekkiamiri.toolchoice.spring.ToolChoiceTester;

@McpToolChoiceTest(properties = "toolchoice.system=" + ClubMcpServer.SYSTEM)
class ClubToolChoiceTest {

    static final String SICK = "I am sick and cannot come on Saturday. My ticket is B-2026-0042.";

    @Autowired
    ToolChoiceTester toolChoice;

    @Test
    void a_sick_supporter_is_refunded() {
        assertThat(toolChoice.prompt(SICK).trials(5))
                .calls("refund_ticket").withArgument("ticket", "B-2026-0042").atLeast(4);
    }

    @Test
    void a_greeting_calls_no_tool() {
        assertThat(toolChoice.prompt("Hello!").trials(3)).callsNoTool().atLeast(3);
    }

    @Test
    void a_kick_off_question_asks_the_schedule() {
        assertThat(toolChoice.prompt("What time does Saturday's home match start?").trials(3))
                .callsOneOf("match_schedule", "ticket_info").atLeast(2);
    }

    @AfterAll
    static void no_tool_of_the_club_was_executed() {
        assertThat(ClubMcpServer.EXECUTIONS).hasValue(0);
    }
}
