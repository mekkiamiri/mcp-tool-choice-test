package io.github.mekkiamiri.toolchoice.junit;

import java.lang.reflect.Field;
import java.net.URI;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.platform.commons.support.AnnotationSupport;
import org.junit.platform.commons.support.HierarchyTraversalMode;
import org.junit.platform.commons.support.ReflectionSupport;

import io.github.mekkiamiri.toolchoice.core.Catalog;
import io.github.mekkiamiri.toolchoice.core.ChoiceEngine;
import io.github.mekkiamiri.toolchoice.core.ChoiceEngineProvider;
import io.github.mekkiamiri.toolchoice.core.EffectiveMode;
import io.github.mekkiamiri.toolchoice.core.ModeSources;
import io.github.mekkiamiri.toolchoice.mcp.McpCatalogReader;

public final class ToolChoiceExtension implements ParameterResolver {

    private static final ExtensionContext.Namespace NAMESPACE = ExtensionContext.Namespace.create(ToolChoiceExtension.class);

    @Override
    public boolean supportsParameter(ParameterContext parameter, ExtensionContext context) {
        return parameter.getParameter().getType() == ToolChoice.class;
    }

    @Override
    public Object resolveParameter(ParameterContext parameter, ExtensionContext context) {
        Class<?> testClass = context.getRequiredTestClass();
        ToolChoiceTest annotation = AnnotationSupport.findAnnotation(testClass, ToolChoiceTest.class)
                .orElseThrow(() -> new IllegalStateException("@ToolChoiceTest is missing on " + testClass.getName()));
        ToolChoice.Settings settings = settings(context, annotation);
        Field field = engineField(testClass);
        ChoiceEngine engine = ChoiceEngineProvider.adapt(ReflectionSupport.tryToReadFieldValue(field,
                context.getRequiredTestInstance()).getOrThrow(IllegalStateException::new));
        ExtensionContext classContext = classContext(context);
        return new ToolChoice(settings, testClass.getSimpleName(), context.getRequiredTestMethod().getName(),
                () -> classContext.getStore(NAMESPACE).computeIfAbsent("catalog " + settings.server(),
                        key -> new McpCatalogReader(settings.server()).read(), Catalog.class),
                engine, field.getAnnotation(ToolChoiceEngine.class).value(), context::publishReportEntry);
    }

    private static ToolChoice.Settings settings(ExtensionContext context, ToolChoiceTest annotation) {
        String server = context.getConfigurationParameter("toolchoice.server").orElse(annotation.server()).strip();
        if (server.isEmpty()) {
            throw new IllegalStateException("no MCP server: set @ToolChoiceTest(server = \"…\") or -Dtoolchoice.server");
        }
        Map<String, String> environment = new HashMap<>(System.getenv());
        context.getConfigurationParameter("toolchoice.ci").ifPresent(ci -> {
            environment.put("CI", ci);
            environment.remove("GITHUB_ACTIONS");
        });
        EffectiveMode mode = EffectiveMode.resolve(ModeSources.from(
                context.getConfigurationParameter("toolchoice.mode").orElse(null), annotation.mode(), environment));
        Path cassettes = Path.of(context.getConfigurationParameter("toolchoice.cassettes").orElse(annotation.cassettes()));
        return new ToolChoice.Settings(URI.create(server), annotation.system(), cassettes, mode);
    }

    private static Field engineField(Class<?> testClass) {
        List<Field> fields = AnnotationSupport.findAnnotatedFields(testClass, ToolChoiceEngine.class,
                field -> true, HierarchyTraversalMode.TOP_DOWN);
        if (fields.isEmpty()) {
            throw new IllegalStateException("no @ToolChoiceEngine field in " + testClass.getName()
                    + ": add one that holds a ChoiceEngine or a framework model (for example a Spring AI ChatModel)");
        }
        if (fields.size() > 1) {
            throw new IllegalStateException(fields.size() + " @ToolChoiceEngine fields in " + testClass.getName()
                    + ": one engine per test class in this version");
        }
        return fields.getFirst();
    }

    private static ExtensionContext classContext(ExtensionContext context) {
        ExtensionContext current = context;
        while (current.getTestMethod().isPresent()) {
            current = current.getParent().orElseThrow();
        }
        return current;
    }
}
