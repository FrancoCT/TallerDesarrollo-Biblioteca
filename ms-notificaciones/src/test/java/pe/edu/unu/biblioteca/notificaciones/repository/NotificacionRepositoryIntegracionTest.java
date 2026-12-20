package pe.edu.unu.biblioteca.notificaciones.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.notificaciones.entity.EstadoNotificacion;
import pe.edu.unu.biblioteca.notificaciones.entity.Notificacion;
import pe.edu.unu.biblioteca.notificaciones.entity.TipoEvento;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Contra la BD real (mysql-notificaciones, puerto 3310), que incluye los 4 registros de prueba.
// El listener de RabbitMQ no arranca: estas pruebas no deben consumir notificaciones.q.
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=false")
@Transactional   // cada prueba hace rollback
class NotificacionRepositoryIntegracionTest {

    @Autowired NotificacionRepository repositorio;

    // Se buscan por su id y no se cuentan las filas: el servicio en Docker agrega notificaciones reales
    // a la misma BD cada vez que se usa el sistema
    @Test
    void estanLosCuatroRegistrosDePrueba() {
        assertThat(java.util.stream.Stream.of("11111111-1111-4111-8111-111111111111", "22222222-2222-4222-8222-222222222222",
                        "33333333-3333-4333-8333-333333333333", "44444444-4444-4444-8444-444444444444")
                .map(repositorio::findByEventoId))
                .allMatch(java.util.Optional::isPresent);
    }

    @Test
    void buscaPorEventoId() {
        Notificacion n = repositorio.findByEventoId("11111111-1111-4111-8111-111111111111").orElseThrow();
        assertThat(n.getEstado()).isEqualTo(EstadoNotificacion.ENVIADO);
        assertThat(n.getTipo()).isEqualTo(TipoEvento.PRESTAMO_REGISTRADO);
        assertThat(n.getIntentos()).isEqualTo(1);
    }

    @Test
    void eventoDeReservaSeGuardaConPreCodigoNulo() {
        Notificacion n = new Notificacion();
        n.setEventoId(UUID.randomUUID().toString());
        n.setUsuCodigo(2);
        n.setResNumero("R-000002");
        n.setTipo(TipoEvento.RESERVA_REGISTRADA);
        n.setCorreo("ana.rios@gmail.com");
        n.setAsunto("Reserva R-000002 registrada");
        n.setMensaje("Hola Ana Ríos: reservaste \"Clean Code\".");
        n.setFechaCreacion(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));

        Notificacion guardada = repositorio.saveAndFlush(n);

        Notificacion leida = repositorio.findByEventoId(guardada.getEventoId()).orElseThrow();
        assertThat(leida.getPreCodigo()).isNull();
        assertThat(leida.getResNumero()).isEqualTo("R-000002");
        assertThat(leida.getEstado()).isEqualTo(EstadoNotificacion.PENDIENTE);
        assertThat(leida.getIntentos()).isZero();
    }

    // Migración V2: la BD acepta las notificaciones de cuenta, sin préstamo ni reserva
    @Test
    void codigoDeVerificacionSeGuardaSinPrestamoNiReserva() {
        Notificacion n = new Notificacion();
        n.setEventoId(UUID.randomUUID().toString());
        n.setUsuCodigo(9);
        n.setTipo(TipoEvento.CODIGO_VERIFICACION);
        n.setCorreo("lucia.mendoza@unu.edu.pe");
        n.setAsunto("Tu código para activar la cuenta");
        n.setMensaje("Hola Lucía: tu código de verificación es ******.");
        n.setFechaCreacion(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));

        Notificacion leida = repositorio.findByEventoId(repositorio.saveAndFlush(n).getEventoId()).orElseThrow();
        assertThat(leida.getTipo()).isEqualTo(TipoEvento.CODIGO_VERIFICACION);
        assertThat(leida.getPreCodigo()).isNull();
        assertThat(leida.getResNumero()).isNull();
    }
}
