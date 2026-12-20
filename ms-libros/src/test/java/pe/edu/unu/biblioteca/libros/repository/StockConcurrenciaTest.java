package pe.edu.unu.biblioteca.libros.repository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;
import pe.edu.unu.biblioteca.libros.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.libros.service.LibroService;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

// CP-13 (RN03): dos descuentos simultáneos sobre el último ejemplar.
// Sin @Transactional: cada hilo usa su propia transacción, como dos peticiones reales de ms-prestamos.
@SpringBootTest
class StockConcurrenciaTest {

    private static final int LIBRO = 2;   // Clean Code: 1 de 3 disponible

    @Autowired LibroService libroService;
    @Autowired LibroRepository libroRepository;
    @Autowired TransactionTemplate tx;

    private short disponible() {
        return libroRepository.findById(LIBRO).orElseThrow().getStockDisponible();
    }

    @BeforeEach
    void verificarPrecondicion() {
        assertThat(disponible()).isEqualTo((short) 1);
    }

    @AfterEach
    void restaurar() {
        // Deja el libro 2 otra vez en 1 disponible (BD intacta)
        if (disponible() == 0) {
            tx.executeWithoutResult(s -> libroRepository.reponerUno(LIBRO));
        }
    }

    @Test
    void soloUnoDeDosDescuentosSimultaneosTieneExito() throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<Object>> resultados = new ArrayList<>();
        try {
            for (int i = 0; i < 2; i++) {
                resultados.add(hilos.submit(() -> {
                    salida.await();   // ambos hilos arrancan a la vez
                    try {
                        return libroService.actualizarStock(LIBRO, "DESCONTAR");
                    } catch (ReglaNegocioException e) {
                        return e;
                    }
                }));
            }
            salida.countDown();

            List<Object> respuestas = new ArrayList<>();
            for (Future<Object> f : resultados) {
                respuestas.add(f.get(30, TimeUnit.SECONDS));
            }

            List<ReglaNegocioException> rechazos = respuestas.stream()
                    .filter(ReglaNegocioException.class::isInstance)
                    .map(ReglaNegocioException.class::cast)
                    .toList();
            assertThat(rechazos).hasSize(1);
            assertThat(rechazos.get(0).getCodigo()).isEqualTo("RN03");
            assertThat(disponible()).isEqualTo((short) 0);
        } finally {
            hilos.shutdownNow();
        }
    }
}
