package pe.edu.unu.biblioteca.notificaciones.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import pe.edu.unu.biblioteca.notificaciones.dto.EventoRecibido;
import pe.edu.unu.biblioteca.notificaciones.entity.TipoEvento;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class PlantillaCorreoTest {

    final PlantillaCorreo plantilla = new PlantillaCorreo();

    static EventoRecibido evento(TipoEvento tipo, Integer diasRetraso) {
        return new EventoRecibido("5f0c6c1e-1d2b-4c3a-9e8f-0a1b2c3d4e5f", tipo.name(), LocalDateTime.now(), 2,
                "ana.rios@gmail.com", "Ana Ríos", 15, "R-000007", "Clean Code",
                LocalDate.of(2026, 11, 13), diasRetraso, LocalDate.of(2026, 11, 20),
                LocalDateTime.of(2026, 11, 1, 16, 30), "482913", 15);
    }

    @Test
    void prestamoRegistrado() {
        PlantillaCorreo.Correo c = plantilla.armar(TipoEvento.PRESTAMO_REGISTRADO, evento(TipoEvento.PRESTAMO_REGISTRADO, null));
        assertThat(c.asunto()).isEqualTo("Comprobante de préstamo N.º 15");
        assertThat(c.mensaje()).startsWith("Hola Ana Ríos: registraste el préstamo de \"Clean Code\".")
                .contains("Fecha de vencimiento: 13/11/2026");
    }

    @Test
    void prestamoPorVencer() {
        PlantillaCorreo.Correo c = plantilla.armar(TipoEvento.PRESTAMO_POR_VENCER, evento(TipoEvento.PRESTAMO_POR_VENCER, null));
        assertThat(c.asunto()).isEqualTo("Tu préstamo vence mañana");
        assertThat(c.mensaje()).contains("\"Clean Code\" vence el 13/11/2026");
    }

    @Test
    void devolucionSinRetraso() {
        PlantillaCorreo.Correo c = plantilla.armar(TipoEvento.DEVOLUCION_REGISTRADA, evento(TipoEvento.DEVOLUCION_REGISTRADA, 0));
        assertThat(c.asunto()).isEqualTo("Devolución registrada – préstamo N.º 15");
        assertThat(c.mensaje()).contains("gracias por devolver \"Clean Code\".").doesNotContain("retraso");
    }

    @Test
    void devolucionConRetraso() {
        PlantillaCorreo.Correo c = plantilla.armar(TipoEvento.DEVOLUCION_REGISTRADA, evento(TipoEvento.DEVOLUCION_REGISTRADA, 3));
        assertThat(c.mensaje()).endsWith("Se registró con 3 día(s) de retraso.");
    }

    @Test
    void sancionGenerada() {
        PlantillaCorreo.Correo c = plantilla.armar(TipoEvento.SANCION_GENERADA, evento(TipoEvento.SANCION_GENERADA, 2));
        assertThat(c.asunto()).isEqualTo("Aviso de sanción");
        assertThat(c.mensaje()).contains("con 2 día(s) de retraso").contains("desde el 20/11/2026");
    }

    @Test
    void reservaRegistrada() {
        PlantillaCorreo.Correo c = plantilla.armar(TipoEvento.RESERVA_REGISTRADA, evento(TipoEvento.RESERVA_REGISTRADA, null));
        assertThat(c.asunto()).isEqualTo("Solicitud R-000007 registrada");
        assertThat(c.mensaje()).contains("hasta el 01/11/2026 16:30 mostrando el código R-000007 y tu carné o DNI");
    }

    @Test
    void reservaVencida() {
        PlantillaCorreo.Correo c = plantilla.armar(TipoEvento.RESERVA_VENCIDA, evento(TipoEvento.RESERVA_VENCIDA, null));
        assertThat(c.asunto()).isEqualTo("Tu solicitud R-000007 venció");
        assertThat(c.mensaje()).contains("no recogiste \"Clean Code\" a tiempo; el ejemplar fue liberado.");
    }

    // Título y nombre enormes: nunca se supera el tamaño de las columnas
    @ParameterizedTest
    @EnumSource(TipoEvento.class)
    void respetaLosTamanosMaximos(TipoEvento tipo) {
        String largo = "x".repeat(700);
        EventoRecibido e = new EventoRecibido("5f0c6c1e-1d2b-4c3a-9e8f-0a1b2c3d4e5f", tipo.name(), null, 2,
                "ana.rios@gmail.com", largo, 15, "R-" + largo, largo, null, 1, null, null, null, null);
        PlantillaCorreo.Correo c = plantilla.armar(tipo, e);
        assertThat(c.asunto()).hasSizeLessThanOrEqualTo(PlantillaCorreo.MAX_ASUNTO);
        assertThat(c.mensaje()).hasSizeLessThanOrEqualTo(PlantillaCorreo.MAX_MENSAJE);
    }

    @Test
    void codigoDeVerificacion() {
        PlantillaCorreo.Correo c = plantilla.armar(TipoEvento.CODIGO_VERIFICACION, evento(TipoEvento.CODIGO_VERIFICACION, null));
        assertThat(c.asunto()).contains("activar la cuenta").endsWith("482913");
        assertThat(c.mensaje()).startsWith("Hola Ana Ríos: tu código de verificación es 482913.")
                .contains("vence en 15 minutos");
    }

    @Test
    void codigoDeRecuperacion() {
        PlantillaCorreo.Correo c = plantilla.armar(TipoEvento.CODIGO_RECUPERACION, evento(TipoEvento.CODIGO_RECUPERACION, null));
        assertThat(c.asunto()).isEqualTo("Código para restablecer tu contraseña");
        assertThat(c.mensaje()).contains("482913").contains("tu contraseña no cambia");
    }

    @Test
    void codigoDeActivacionDeBibliotecario() {
        EventoRecibido e = new EventoRecibido("5f0c6c1e-1d2b-4c3a-9e8f-0a1b2c3d4e5f", "CODIGO_ACTIVACION", LocalDateTime.now(), 12,
                "marco.quispe@unu.edu.pe", "Marco Quispe Lazo", null, null, null, null, null, null, null, "864200", 1440);
        PlantillaCorreo.Correo c = plantilla.armar(TipoEvento.CODIGO_ACTIVACION, e);
        assertThat(c.asunto()).isEqualTo("Tu cuenta de bibliotecario en la Biblioteca UNU");
        assertThat(c.mensaje()).contains("te dio de alta como bibliotecario").contains("864200").endsWith("Vence en 24 horas.");
    }
}
