package io.github.mekkiamiri.toolchoice.junit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.extension.ExtendWith;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
@ExtendWith(ToolChoiceExtension.class)
public @interface ToolChoiceTest {

    String server() default "";

    String system() default "";

    String cassettes() default "src/test/resources/tool-choice";

    String mode() default "";
}
