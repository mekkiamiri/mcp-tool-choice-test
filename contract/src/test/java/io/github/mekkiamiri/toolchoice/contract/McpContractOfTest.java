package io.github.mekkiamiri.toolchoice.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class McpContractOfTest {

    record Tool(String name, String description) {
    }

    @Test
    void sections_of_objects_become_the_canonical_contract() {
        Map<String, List<?>> sections = new LinkedHashMap<>();
        sections.put("tools", List.of(new Tool("b", "B."), new Tool("a", "A.")));
        sections.put("prompts", List.of(Map.of("name", "welcome")));

        McpContract contract = McpContract.of(sections);

        assertThat(contract).isEqualTo(McpContract.parse(
                "{\"prompts\":[{\"name\":\"welcome\"}],\"tools\":[{\"name\":\"a\",\"description\":\"A.\"},{\"name\":\"b\",\"description\":\"B.\"}]}"));
        assertThat(contract.section("resources")).isEmpty();
    }

    @Test
    void null_fields_are_left_out_at_every_depth() {
        Map<String, Object> annotations = new HashMap<>();
        annotations.put("readOnlyHint", true);
        annotations.put("title", null);
        Map<String, Object> tool = new HashMap<>();
        tool.put("name", "a");
        tool.put("description", null);
        tool.put("annotations", annotations);
        tool.put("icons", List.of(Map.of("src", "x")));

        assertThat(McpContract.of(Map.of("tools", List.of(tool))).toJson()).isEqualTo("""
                {
                  "tools" : [
                    {
                      "annotations" : {
                        "readOnlyHint" : true
                      },
                      "icons" : [
                        {
                          "src" : "x"
                        }
                      ],
                      "name" : "a"
                    }
                  ]
                }
                """);
    }

    @Test
    void an_unknown_section_is_refused() {
        assertThatIllegalArgumentException().isThrownBy(() -> McpContract.of(Map.of("widgets", List.of())))
                .withMessageStartingWith("unknown section 'widgets' in MCP contract");
    }
}
