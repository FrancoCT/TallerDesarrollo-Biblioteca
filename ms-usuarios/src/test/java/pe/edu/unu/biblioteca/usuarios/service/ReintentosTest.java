package pe.edu.unu.biblioteca.usuarios.service;

import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import pe.edu.unu.biblioteca.usuarios.exception.ReglaNegocioException;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReintentosTest {

    // Dos bibliotecarios se desactivan a la vez: el primer intento pierde por deadlock y el segundo ve el
    // resultado de la otra transacción (ULTIMO_BIBLIOTECARIO) en lugar de devolver un 500
    @Test
    void trasUnInterbloqueoRepiteYDevuelveElErrorDeNegocio() {
        AtomicInteger intentos = new AtomicInteger();

        assertThatThrownBy(() -> Reintentos.alInterbloquear(() -> {
            if (intentos.incrementAndGet() == 1) {
                throw new CannotAcquireLockException("Deadlock found when trying to get lock");
            }
            throw new ReglaNegocioException("ULTIMO_BIBLIOTECARIO", "Debe quedar al menos un bibliotecario activo");
        }))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "ULTIMO_BIBLIOTECARIO");

        assertThat(intentos).hasValue(2);
    }

    @Test
    void sinInterbloqueoNoRepite() {
        AtomicInteger intentos = new AtomicInteger();

        assertThat(Reintentos.alInterbloquear(intentos::incrementAndGet)).isEqualTo(1);
    }

    @Test
    void siSigueInterbloqueadoTrasTresIntentosRelanza() {
        AtomicInteger intentos = new AtomicInteger();

        assertThatThrownBy(() -> Reintentos.alInterbloquear(() -> {
            intentos.incrementAndGet();
            throw new CannotAcquireLockException("Deadlock");
        })).isInstanceOf(CannotAcquireLockException.class);

        assertThat(intentos).hasValue(Reintentos.INTENTOS);
    }
}
