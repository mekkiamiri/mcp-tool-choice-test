package io.github.mekkiamiri.toolchoice.springai;

import static io.github.mekkiamiri.toolchoice.junit.ToolChoiceAssertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;
import static org.junit.platform.testkit.engine.EventConditions.event;
import static org.junit.platform.testkit.engine.EventConditions.finishedWithFailure;
import static org.junit.platform.testkit.engine.TestExecutionResultConditions.instanceOf;
import static org.junit.platform.testkit.engine.TestExecutionResultConditions.message;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.testkit.engine.EngineTestKit;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import io.github.mekkiamiri.toolchoice.core.ToolChoiceCassetteException;
import io.github.mekkiamiri.toolchoice.junit.ToolChoice;
import io.github.mekkiamiri.toolchoice.junit.ToolChoiceEngine;
import io.github.mekkiamiri.toolchoice.junit.ToolChoiceTest;
import io.github.mekkiamiri.toolchoice.springai.club.ClubMcpServer;

class StaleCassetteTest {

    static final String FAQ = "Refunds a ticket that the supporter bought. Before any refund, the supporter must "
            + "read the FAQ: most requests are answered there.";

    @Tag("fixture")
    @SpringBootTest(classes = ClubMcpServer.class, webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
            properties = {"server.port=47422", "club.refund-description=" + FAQ})
    @ToolChoiceTest(system = ClubMcpServer.SYSTEM, mode = "replay")
    static class StaleFixture {

        @Autowired
        @ToolChoiceEngine("haiku")
        ChatModel chatModel;

        @Test
        void a_sick_supporter_is_refunded(ToolChoice choice) {
            assertThat(choice.forPrompt(ClubToolChoiceTest.SICK)).calls("refund_ticket").atLeast(4).outOf(5);
        }
    }

    @TempDir
    Path cassettes;

    @Test
    void a_new_sentence_in_a_tool_description_makes_the_replay_fail_and_names_the_tool() throws Exception {
        Files.copy(Path.of("src/test/resources/tool-choice/ClubToolChoiceTest.haiku.json"),
                cassettes.resolve("StaleFixture.haiku.json"));

        EngineTestKit.engine("junit-jupiter")
                .configurationParameter("toolchoice.server", "http://localhost:47422/mcp")
                .configurationParameter("toolchoice.cassettes", cassettes.toString())
                .configurationParameter("toolchoice.ci", "false")
                .selectors(selectClass(StaleFixture.class)).execute().testEvents()
                .assertThatEvents().haveExactly(1, event(finishedWithFailure(
                        instanceOf(ToolChoiceCassetteException.class),
                        message(m -> m.startsWith("[STALE_CASSETTE] stale cassette for case 'a_sick_supporter_is_refunded': "
                                + "definition of 'refund_ticket' changed (description or input schema).")))));

        org.assertj.core.api.Assertions.assertThat(Files.readString(cassettes.resolve("StaleFixture.haiku.received.json")))
                .contains("most requests are answered there");
    }
}
