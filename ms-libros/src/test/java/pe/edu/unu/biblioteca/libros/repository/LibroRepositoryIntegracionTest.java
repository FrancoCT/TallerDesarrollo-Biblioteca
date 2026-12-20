package pe.edu.unu.biblioteca.libros.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.libros.entity.Libro;

import static org.assertj.core.api.Assertions.assertThat;

// Contra la BD de Docker (02_datos_prueba.sql). @Transactional: rollback al final, la BD queda intacta.
@SpringBootTest
@Transactional
class LibroRepositoryIntegracionTest {

    @Autowired LibroRepository libroRepository;
    @Autowired CategoriaRepository categoriaRepository;

    private short disponible(int id) {
        return libroRepository.findById(id).orElseThrow().getStockDisponible();
    }

    @Test
    void hayOchoLibrosYCincoCategorias() {
        assertThat(libroRepository.count()).isEqualTo(8);
        assertThat(categoriaRepository.count()).isEqualTo(5);
    }

    @Test
    void buscaPorIsbnConSuCategoria() {
        Libro libro = libroRepository.findByIsbn("9786071503145").orElseThrow();
        assertThat(libro.getCodigo()).isEqualTo(1);
        assertThat(libro.getCategoria().getNombre()).isEqualTo("Ingeniería de Software");
        assertThat(libro.getStockTotal()).isEqualTo((short) 3);
        assertThat(libro.getStockDisponible()).isEqualTo((short) 1);
        assertThat(libro.getEstado()).isTrue();
    }

    @Test
    void noDescuentaSiNoHayStock() {             // RN03: libro 6 (stock total 2) sin disponibles
        // Los datos de prueba lo dejan en 0, pero la tarea horaria de ms-prestamos vence la reserva R-000002
        // y repone 1: primero se agota (dentro de la transacción, con rollback) para no depender de la hora
        for (int i = 0; i < 2 && libroRepository.descontarUno(6) == 1; i++) { }
        assertThat(disponible(6)).isEqualTo((short) 0);

        assertThat(libroRepository.descontarUno(6)).isZero();
        assertThat(disponible(6)).isEqualTo((short) 0);
    }

    @Test
    void noDescuentaUnLibroDadoDeBaja() {        // RN03: libro 7 tiene estado 0
        assertThat(libroRepository.descontarUno(7)).isZero();
        assertThat(disponible(7)).isEqualTo((short) 1);
    }

    @Test
    void descuentaYReponeSinSuperarElTotal() {   // libro 5: 3 de 3
        assertThat(libroRepository.descontarUno(5)).isEqualTo(1);
        assertThat(disponible(5)).isEqualTo((short) 2);

        assertThat(libroRepository.reponerUno(5)).isEqualTo(1);
        assertThat(disponible(5)).isEqualTo((short) 3);

        // Ya está completo: no supera el total
        assertThat(libroRepository.reponerUno(5)).isZero();
        assertThat(disponible(5)).isEqualTo((short) 3);
    }
}
