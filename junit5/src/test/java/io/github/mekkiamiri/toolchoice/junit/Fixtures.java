package io.github.mekkiamiri.toolchoice.junit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.github.mekkiamiri.toolchoice.core.ChoiceEngine;
import io.github.mekkiamiri.toolchoice.core.ChoiceRecorder;

final class Fixtures {

    static final List<Object> SEEN = new ArrayList<>();

    private Fixtures() {
    }

    @Tag("fixture")
    @ToolChoiceTest(system = "You are the ticketing assistant.")
    static class PlaysThree {

        @ToolChoiceEngine("fake")
        ChoiceEngine engine = ScriptedEngine.INSTANCE;

        @Test
        void sick_supporter(ToolChoice choice) {
            ChoiceRecorder.Outcome outcome = choice.forPrompt("I am sick. Ticket B-2026-0042.").play(3);
            SEEN.add(outcome);
            SEEN.add(choice);
            choice.forCase("again", "Hello").play(1);
            SEEN.add(choice.usage());
        }
    }

    @Tag("fixture")
    @ToolChoiceTest
    static class Ids {

        @ToolChoiceEngine
        ChoiceEngine engine = ScriptedEngine.INSTANCE;

        @Test
        void several_prompts(ToolChoice choice) {
            SEEN.add(choice.forPrompt("one").caseId());
            SEEN.add(choice.forPrompt("two").caseId());
            SEEN.add(choice.forPrompt("three").caseId());
            SEEN.add(choice.forCase("explicit-id", "four").caseId());
            SEEN.add(choice.forCase("explicit-id", "four").prompt());
        }
    }

    @Tag("fixture")
    @ToolChoiceTest(server = "http://127.0.0.1:1/declared", cassettes = "target/declared", mode = "live")
    static class Declared {

        @ToolChoiceEngine
        ChoiceEngine engine = ScriptedEngine.INSTANCE;

        @Test
        void reads_settings(ToolChoice choice) {
            SEEN.add(choice);
        }
    }

    @Tag("fixture")
    @ToolChoiceTest
    static class NoEngine {

        @Test
        void needs_an_engine(ToolChoice choice) {
            choice.forPrompt("x").play(1);
        }
    }

    @Tag("fixture")
    @ToolChoiceTest
    static class TwoEngines {

        @ToolChoiceEngine("a")
        ChoiceEngine a = ScriptedEngine.INSTANCE;

        @ToolChoiceEngine("b")
        ChoiceEngine b = ScriptedEngine.INSTANCE;

        @Test
        void needs_one_engine(ToolChoice choice) {
            choice.forPrompt("x").play(1);
        }
    }

    @Tag("fixture")
    @ToolChoiceTest
    static class NullEngine {

        @ToolChoiceEngine
        ChoiceEngine engine;

        @Test
        void needs_an_injected_engine(ToolChoice choice) {
            choice.forPrompt("x").play(1);
        }
    }

    @Tag("fixture")
    static class WithoutAnnotation {

        @Test
        @org.junit.jupiter.api.extension.ExtendWith(ToolChoiceExtension.class)
        void needs_the_annotation(ToolChoice choice) {
            assertThat(choice).isNotNull();
        }
    }

    @Tag("fixture")
    @ToolChoiceTest
    static class OtherParameter {

        @ToolChoiceEngine
        ChoiceEngine engine = ScriptedEngine.INSTANCE;

        @Test
        void unsupported(String text) {
            assertThat(text).isNotNull();
        }
    }
}
