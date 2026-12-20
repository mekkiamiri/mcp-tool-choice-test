package io.github.mekkiamiri.toolchoice.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONCompare;
import org.skyscreamer.jsonassert.JSONCompareMode;

class JsonAssertSpikeTest {

    static final String REFUND = "Refunds a ticket when";
    static final String CHANGED = "Refunds the ticket when";

    static String approved() throws Exception {
        return Files.readString(Path.of("src/test/resources/club-contract.json"));
    }

    static String compare(String changed, JSONCompareMode mode) throws Exception {
        return JSONCompare.compareJSON(approved(), changed, mode).getMessage();
    }

    @Test
    void strict_mode_names_array_positions_not_tool_names() throws Exception {
        String message = compare(approved().replace(REFUND, CHANGED), JSONCompareMode.STRICT);

        assertThat(message).contains("tools[1].description").doesNotContain("refund_ticket");
    }

    @Test
    void lenient_modes_key_arrays_by_the_first_unique_field_which_is_the_description() throws Exception {
        String message = compare(approved().replace(REFUND, CHANGED), JSONCompareMode.NON_EXTENSIBLE);

        assertThat(message).contains("tools[description=" + REFUND).doesNotContain("name=refund_ticket");
    }

    @Test
    void a_prompt_argument_change_is_keyed_by_its_description_too() throws Exception {
        String message = compare(approved().replace("Ticket number, if known.", "Ticket, if known."),
                JSONCompareMode.NON_EXTENSIBLE);

        assertThat(message).contains("prompts[description=").doesNotContain("name=refund_request");
    }

    @Test
    void the_contract_diff_names_the_tool_where_jsonassert_does_not() throws Exception {
        McpContract before = McpContract.parse(approved());
        McpContract after = McpContract.parse(approved().replace(REFUND, CHANGED));

        assertThat(after.differencesFrom(before)).singleElement().asString()
                .startsWith("tool 'refund_ticket': description changed");
    }
}
