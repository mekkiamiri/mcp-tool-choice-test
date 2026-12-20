package io.github.mekkiamiri.toolchoice.spring.slice;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

@Component
public class ScheduleTools {

    @Tool(name = "match_schedule", description = "Gives the schedule.")
    public String schedule(String team) {
        return team;
    }
}
