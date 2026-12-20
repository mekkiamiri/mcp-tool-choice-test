package io.github.mekkiamiri.toolchoice.spring;

import java.io.IOException;
import java.util.Set;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.boot.test.context.filter.annotation.StandardAnnotationCustomizableTypeExcludeFilter;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.classreading.MetadataReaderFactory;

final class McpToolChoiceTypeExcludeFilter extends StandardAnnotationCustomizableTypeExcludeFilter<McpToolChoiceTest> {

    private static final Set<Class<?>> KNOWN_INCLUDES = Set.of(ToolCallback.class, ToolCallbackProvider.class);

    private final Set<Class<?>> tools;

    McpToolChoiceTypeExcludeFilter(Class<?> testClass) {
        super(testClass);
        this.tools = Set.of(getAnnotation().getValue("tools", Class[].class).orElse(new Class<?>[0]));
    }

    @Override
    protected Set<Class<?>> getKnownIncludes() {
        return tools.isEmpty() ? KNOWN_INCLUDES : Set.of();
    }

    @Override
    protected Set<Class<?>> getComponentIncludes() {
        return tools;
    }

    @Override
    protected boolean defaultInclude(MetadataReader reader, MetadataReaderFactory factory) throws IOException {
        if (super.defaultInclude(reader, factory)) {
            return true;
        }
        AnnotationMetadata metadata = reader.getAnnotationMetadata();
        return tools.isEmpty() && (metadata.hasAnnotatedMethods(McpTool.class.getName())
                || metadata.hasAnnotatedMethods(Tool.class.getName()));
    }
}
