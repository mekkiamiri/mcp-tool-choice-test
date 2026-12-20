package io.github.mekkiamiri.toolchoice.spring.club;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import io.github.mekkiamiri.toolchoice.core.ApprovedChoices;
import io.github.mekkiamiri.toolchoice.spring.McpToolChoiceTest;
import io.github.mekkiamiri.toolchoice.spring.ToolChoiceTester;

@McpToolChoiceTest(properties = {"toolchoice.system=" + ClubMcpServer.SYSTEM, "toolchoice.dir=" + StaleApprovalTest.DIR,
        "club.refund-description=" + StaleApprovalTest.FAQ})
class StaleApprovalTest {

    static final String DIR = "target/stale-approval";
    static final String FAQ = ClubMcpServer.REFUND + " Before any refund, the supporter must read the FAQ: "
            + "most requests are answered there.";
    static final Path APPROVED = Path.of(DIR, "StaleApprovalTest.a_sick_supporter_is_refunded.approved.json");
    static final Path RECEIVED = Path.of(DIR, "StaleApprovalTest.a_sick_supporter_is_refunded.received.json");

    @Autowired
    ToolChoiceTester toolChoice;

    @BeforeAll
    static void copy_the_approved_file_of_the_club() throws Exception {
        Files.createDirectories(APPROVED.getParent());
        Files.copy(Path.of("src/test/resources/tool-choice/ClubToolChoiceTest.a_sick_supporter_is_refunded.approved.json"),
                APPROVED, StandardCopyOption.REPLACE_EXISTING);
        Files.deleteIfExists(RECEIVED);
    }

    @Test
    void a_sick_supporter_is_refunded() {
        assertThatThrownBy(() -> assertThat(toolChoice.prompt(ClubToolChoiceTest.SICK).trials(5))
                .calls("refund_ticket").atLeast(4))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining(": tool 'refund_ticket': description or input schema changed\n")
                .hasMessageNotContaining("ticket_info").hasMessageNotContaining("match_schedule")
                .hasMessageEndingWith("run with toolchoice.mode=record, review the diff, commit");

        ApprovedChoices approved = ApprovedChoices.read(APPROVED).orElseThrow();
        ApprovedChoices received = ApprovedChoices.read(RECEIVED).orElseThrow();
        assertThat(received.catalog().tools().get("refund_ticket")).isNotEqualTo(approved.catalog().tools().get("refund_ticket"));
        assertThat(received.catalog().tools().get("ticket_info")).isEqualTo(approved.catalog().tools().get("ticket_info"));
        assertThat(received.entries().get("1").choices()).isEmpty();
    }
}
