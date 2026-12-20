package pe.edu.unu.biblioteca.libros.validation;

// CP-08: ISBN-13 con 13 dígitos y dígito verificador correcto (la misma regla que el CHECK ck_lib_isbn)
public final class IsbnUtil {

    private IsbnUtil() { }

    public static boolean esValido(String isbn) {
        if (isbn == null || !isbn.matches("\\d{13}")) {
            return false;
        }
        // Pesos 1 y 3 alternados sobre los 12 primeros dígitos
        int suma = 0;
        for (int i = 0; i < 12; i++) {
            int digito = isbn.charAt(i) - '0';
            suma += (i % 2 == 0) ? digito : 3 * digito;
        }
        int verificador = (10 - suma % 10) % 10;
        return verificador == isbn.charAt(12) - '0';
    }
}
