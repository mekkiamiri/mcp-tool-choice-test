package io.github.mekkiamiri.toolchoice.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;

import org.junit.jupiter.api.Test;

class CatalogTest {

    @Test
    void a_tool_schema_is_stored_as_canonical_json_with_sorted_keys() {
        ToolDescriptor tool = new ToolDescriptor("refund_ticket", "Refunds a ticket.",
                "{\"type\":\"object\",\"properties\":{\"b\":{\"type\":\"string\"},\"a\":{\"type\":\"string\"}}}");

        assertThat(tool.inputSchema())
                .isEqualTo("{\"properties\":{\"a\":{\"type\":\"string\"},\"b\":{\"type\":\"string\"}},\"type\":\"object\"}");
    }

    @Test
    void arrays_keep_their_order_and_nested_objects_are_sorted() {
        ToolDescriptor tool = new ToolDescriptor("t", "d", "{\"required\":[\"z\",\"a\"],\"x\":[{\"b\":1,\"a\":2}]}");

        assertThat(tool.inputSchema()).isEqualTo("{\"required\":[\"z\",\"a\"],\"x\":[{\"a\":2,\"b\":1}]}");
    }

    @Test
    void a_missing_description_or_schema_gets_a_neutral_value() {
        ToolDescriptor tool = new ToolDescriptor("t", null, null);

        assertThat(tool.description()).isEmpty();
        assertThat(tool.inputSchema()).isEqualTo("{}");
        assertThat(new ToolDescriptor("t", "d", "  ").inputSchema()).isEqualTo("{}");
    }

    @Test
    void a_tool_needs_a_name() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ToolDescriptor(" ", "d", "{}"))
                .withMessage("a tool needs a name");
        assertThatIllegalArgumentException().isThrownBy(() -> new ToolDescriptor(null, "d", "{}"))
                .withMessage("a tool needs a name");
    }

    @Test
    void an_invalid_schema_is_refused_with_the_tool_name() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ToolDescriptor("t", "d", "{oops"))
                .withMessageStartingWith("invalid input schema for tool 't'");
    }

    @Test
    void the_catalog_sorts_tools_by_name_and_finds_them() {
        ToolDescriptor b = new ToolDescriptor("b_tool", "B", "{}");
        ToolDescriptor a = new ToolDescriptor("a_tool", "A", "{}");

        Catalog catalog = new Catalog(List.of(b, a));

        assertThat(catalog.tools()).containsExactly(a, b);
        assertThat(catalog.names()).containsExactly("a_tool", "b_tool");
        assertThat(catalog.tool("b_tool")).contains(b);
        assertThat(catalog.tool("c_tool")).isEmpty();
    }

    @Test
    void the_catalog_refuses_two_tools_with_the_same_name() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Catalog(List.of(new ToolDescriptor("t", "1", "{}"),
                new ToolDescriptor("t", "2", "{}")))).withMessage("tool 't' declared twice in the catalog");
    }

    @Test
    void the_catalog_is_immutable() {
        Catalog catalog = new Catalog(new java.util.ArrayList<>(List.of(new ToolDescriptor("t", "d", "{}"))));

        assertThat(catalog.tools()).isUnmodifiable();
    }
}
