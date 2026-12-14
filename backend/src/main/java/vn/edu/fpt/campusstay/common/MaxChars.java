package vn.edu.fpt.campusstay.common;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** At most {@code value} characters as a person sees them (an emoji is one), the way the app's maxLength counts. */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = MaxCharsValidator.class)
public @interface MaxChars {

    int value();

    String message() default "Tối đa {value} ký tự";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
