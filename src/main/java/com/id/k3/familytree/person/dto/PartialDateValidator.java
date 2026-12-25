package com.id.k3.familytree.person.dto;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.person.PartialDate;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Jakarta Bean Validation validator for {@link ValidPartialDate}.
 */
public class PartialDateValidator implements ConstraintValidator<ValidPartialDate, String> {

    private String fieldName;

    @Override
    public void initialize(ValidPartialDate constraintAnnotation) {
        this.fieldName = constraintAnnotation.fieldName();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true;
        }
        try {
            boolean inFuture = PartialDate.parseOptional(value, fieldName)
                    .map(partialDate -> partialDate.isInFuture(LocalDate.now(ZoneId.systemDefault())))
                    .orElse(false);
            if (inFuture) {
                setMessage(context, fieldName + " cannot be in the future");
                return false;
            }
            return true;
        } catch (DomainValidationException ex) {
            setMessage(context, ex.getMessage());
            return false;
        }
    }

    private void setMessage(ConstraintValidatorContext context, String message) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message).addConstraintViolation();
    }
}
