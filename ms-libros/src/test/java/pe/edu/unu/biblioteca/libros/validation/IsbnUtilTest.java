package pe.edu.unu.biblioteca.libros.validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class IsbnUtilTest {

    // Los 8 ISBN de 02_datos_prueba.sql y el que usan las pruebas de registro
    @ParameterizedTest
    @ValueSource(strings = {"9786071503145", "9780132350884", "9780201633610", "9780134685991",
            "9780137081073", "9780321125217", "9780262046305", "9780134757599", "9780596009205"})
    void sonValidos(String isbn) {
        assertThat(IsbnUtil.esValido(isbn)).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "9786071503146",    // CP-08: dígito verificador incorrecto
            "97860715031X5",    // con letras
            "978607150314",     // 12 dígitos
            "97860715031455",   // 14 dígitos
            "",
            " 9786071503145"})
    void sonInvalidos(String isbn) {
        assertThat(IsbnUtil.esValido(isbn)).isFalse();
    }

    @Test
    void elVerificadorPuedeSerCero() {   // 9+21+8+2 = 40, múltiplo de 10 -> verificador 0
        assertThat(IsbnUtil.esValido("9780000000200")).isTrue();
        assertThat(IsbnUtil.esValido("9780000000201")).isFalse();
    }
}
