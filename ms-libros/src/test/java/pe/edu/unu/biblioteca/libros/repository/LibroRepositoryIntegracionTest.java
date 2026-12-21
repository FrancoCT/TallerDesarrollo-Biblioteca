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
    void laMigracionV2CalculoLosEjemplaresEnUso() {   // en uso = total - disponible de los datos de prueba
        Libro l = libroRepository.findById(1).orElseThrow();
        assertThat(l.getEnUso()).isEqualTo((short) 2);
        assertThat(l.getStockDisponible()).isEqualTo((short) (l.getStockTotal() - l.getEnUso()));
        for (Libro libro : libroRepository.findAll()) {
            assertThat(libro.getStockDisponible() + libro.getEnUso()).as("libro %d", libro.getCodigo())
                    .isGreaterThanOrEqualTo(libro.getStockTotal());
        }
    }

    @Test
    void bloqueaLaFilaParaActualizarYGuardaLosEjemplaresEnUso() {   // con rollback al final
        Libro l = libroRepository.findByIdParaActualizar(5).orElseThrow();
        l.setEnUso((short) 1);
        l.recalcularDisponibles();
        libroRepository.flush();

        assertThat(disponible(5)).isEqualTo((short) 2);
    }
}
