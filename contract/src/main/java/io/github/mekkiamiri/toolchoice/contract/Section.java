package io.github.mekkiamiri.toolchoice.contract;

import java.util.List;

record Section(String field, String method, String key, String label) {

    static final List<Section> ALL = List.of(
            new Section("prompts", "prompts/list", "name", "prompt"),
            new Section("resourceTemplates", "resources/templates/list", "uriTemplate", "resource template"),
            new Section("resources", "resources/list", "uri", "resource"),
            new Section("tools", "tools/list", "name", "tool"));
}
