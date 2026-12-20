package pe.edu.unu.biblioteca.libros.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class IsbnValidoValidator implements ConstraintValidator<IsbnValido, String> {

    @Override
    public boolean isValid(String valor, ConstraintValidatorContext contexto) {
        // Vacío o nulo lo reporta @NotBlank (así no salen dos errores para el mismo campo)
        if (valor == null || valor.isBlank()) {
            return true;
        }
        return IsbnUtil.esValido(valor.strip());
    }
}
