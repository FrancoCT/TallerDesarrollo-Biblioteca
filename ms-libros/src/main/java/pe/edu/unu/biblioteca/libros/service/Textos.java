package pe.edu.unu.biblioteca.libros.service;

import pe.edu.unu.biblioteca.libros.exception.DatoInvalidoException;

// Normaliza textos (recorta y une espacios repetidos) y vuelve a validar longitudes después de normalizar
final class Textos {

    private Textos() { }

    static String normalizar(String valor) {
        return valor == null ? null : valor.strip().replaceAll("\\s+", " ");
    }

    static String requerido(String valor, String campo, int min, int max) {
        String texto = normalizar(valor);
        if (texto == null || texto.length() < Math.max(min, 1) || texto.length() > max) {
            throw new DatoInvalidoException("TEXTO_INVALIDO", min > 1
                    ? "El campo " + campo + " debe tener entre " + min + " y " + max + " caracteres"
                    : "El campo " + campo + " es obligatorio y admite hasta " + max + " caracteres");
        }
        return texto;
    }

    // Vacío o solo espacios -> null
    static String opcional(String valor, String campo, int max) {
        String texto = normalizar(valor);
        if (texto == null || texto.isEmpty()) {
            return null;
        }
        if (texto.length() > max) {
            throw new DatoInvalidoException("TEXTO_INVALIDO", "El campo " + campo + " admite hasta " + max + " caracteres");
        }
        return texto;
    }
}
