package pe.edu.unu.biblioteca.libros.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// RNF03 (primera capa): el error sale en "campos" con el nombre del atributo (isbn)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = IsbnValidoValidator.class)
public @interface IsbnValido {

    String message() default "ISBN inválido";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
