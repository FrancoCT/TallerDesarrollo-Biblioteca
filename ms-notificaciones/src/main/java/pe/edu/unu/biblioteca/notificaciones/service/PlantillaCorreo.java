package pe.edu.unu.biblioteca.notificaciones.service;

import org.springframework.stereotype.Component;
import pe.edu.unu.biblioteca.notificaciones.dto.EventoRecibido;
import pe.edu.unu.biblioteca.notificaciones.entity.TipoEvento;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

// Asunto y mensaje del correo según el tipo de evento (RF11). Respeta los tamaños de la tabla.
@Component
public class PlantillaCorreo {

    public static final int MAX_ASUNTO = 150;
    public static final int MAX_MENSAJE = 500;

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public record Correo(String asunto, String mensaje) {
    }

    public Correo armar(TipoEvento tipo, EventoRecibido e) {
        String hola = "Hola " + texto(e.nombreLector()) + ": ";
        String titulo = "\"" + texto(e.tituloLibro()) + "\"";
        Correo correo = switch (tipo) {
            case PRESTAMO_REGISTRADO -> new Correo(
                    "Comprobante de préstamo N.º " + e.preCodigo(),
                    hola + "registraste el préstamo de " + titulo + ". Fecha de vencimiento: "
                            + fecha(e.fechaVencimiento()) + ". Devuélvelo a tiempo para evitar sanciones.");
            case PRESTAMO_POR_VENCER -> new Correo(
                    "Tu préstamo vence mañana",
                    hola + "el préstamo de " + titulo + " vence el " + fecha(e.fechaVencimiento())
                            + ". Devuélvelo a tiempo para evitar sanciones.");
            case DEVOLUCION_REGISTRADA -> new Correo(
                    "Devolución registrada – préstamo N.º " + e.preCodigo(),
                    hola + "gracias por devolver " + titulo + "."
                            + (dias(e) > 0 ? " Se registró con " + dias(e) + " día(s) de retraso." : ""));
            case SANCION_GENERADA -> new Correo(
                    "Aviso de sanción",
                    hola + "devolviste " + titulo + " con " + dias(e) + " día(s) de retraso. "
                            + "Podrás recibir préstamos desde el " + fecha(e.fechaFinSancion()) + ".");
            case RESERVA_REGISTRADA -> new Correo(
                    "Solicitud " + e.resNumero() + " registrada",
                    hola + "solicitaste " + titulo + ". Recógelo en la biblioteca hasta el "
                            + fechaHora(e.fechaLimiteReserva()) + " mostrando el código " + e.resNumero()
                            + " y tu carné o DNI. El plazo del préstamo empieza cuando lo recoges.");
            case RESERVA_VENCIDA -> new Correo(
                    "Tu solicitud " + e.resNumero() + " venció",
                    hola + "no recogiste " + titulo + " a tiempo; el ejemplar fue liberado.");
            case CODIGO_VERIFICACION -> new Correo(
                    "Tu código para activar la cuenta de la Biblioteca UNU: " + e.codigo(),
                    hola + "tu código de verificación es " + e.codigo() + ". Ingrésalo en el portal para activar tu "
                            + "cuenta; vence en " + minutos(e) + " minutos. Si no fuiste tú, ignora este correo.");
            case CODIGO_RECUPERACION -> new Correo(
                    "Código para restablecer tu contraseña",
                    hola + "tu código para restablecer la contraseña es " + e.codigo() + ". Vence en " + minutos(e)
                            + " minutos. Si no lo pediste, ignora este correo: tu contraseña no cambia.");
            case CODIGO_ACTIVACION -> new Correo(
                    "Tu cuenta de bibliotecario en la Biblioteca UNU",
                    hola + "la biblioteca te dio de alta como bibliotecario. Para crear tu contraseña entra al portal, "
                            + "enlace \"Activa tu cuenta\" de la pantalla de ingreso, con tu código y este código: " + e.codigo()
                            + ". Vence en " + horas(e) + ".");
        };
        return new Correo(recortar(correo.asunto(), MAX_ASUNTO), recortar(correo.mensaje(), MAX_MENSAJE));
    }

    private static String horas(EventoRecibido e) {
        int m = minutos(e);
        return m % 60 == 0 ? (m / 60) + " horas" : m + " minutos";
    }

    private static int minutos(EventoRecibido e) {
        return e.minutosVigencia() == null ? 15 : e.minutosVigencia();
    }

    private static int dias(EventoRecibido e) {
        return e.diasRetraso() == null ? 0 : e.diasRetraso();
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.trim();
    }

    private static String fecha(LocalDate f) {
        return f == null ? "-" : f.format(FECHA);
    }

    private static String fechaHora(LocalDateTime f) {
        return f == null ? "-" : f.format(FECHA_HORA);
    }

    private static String recortar(String valor, int maximo) {
        return valor.length() > maximo ? valor.substring(0, maximo) : valor;
    }
}
