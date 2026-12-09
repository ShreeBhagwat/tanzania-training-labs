package tz.training.telemetry.ingest;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Custom Bean Validation constraint: rejects NaN and +/-Infinity.
 * Why? Jackson happily turns the JSON string "NaN" into Double.NaN, and one NaN in the
 * database poisons every AVG() and every chart that touches it.
 */
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = FiniteNumber.Validator.class)
public @interface FiniteNumber {
    String message() default "must be a finite number (NaN/Infinity not allowed)";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<FiniteNumber, Double> {
        @Override
        public boolean isValid(Double value, ConstraintValidatorContext ctx) {
            return value == null || Double.isFinite(value); // null is handled by @NotNull
        }
    }
}
