package com.id.k3.familytree.person.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Validates that an optional date string is blank/null or a non-future date in {@code yyyy-MM-dd},
 * {@code yyyy}, or {@code yyyy~} (approximate year) format.
 */
@Documented
@Constraint(validatedBy = PartialDateValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidPartialDate {

    String fieldName() default "Date";

    String message() default "Date must be a valid date in yyyy-MM-dd, yyyy, or yyyy~ format";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
