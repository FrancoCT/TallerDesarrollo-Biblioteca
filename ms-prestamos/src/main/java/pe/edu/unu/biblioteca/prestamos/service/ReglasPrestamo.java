package pe.edu.unu.biblioteca.prestamos.service;

import pe.edu.unu.biblioteca.prestamos.client.dto.UsuarioDto;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;

import java.time.LocalDateTime;

// Constantes y cálculos de las reglas RN01 y RN02
public final class ReglasPrestamo {

    private ReglasPrestamo() { }

    // RN01
    public static int limitePrestamos(UsuarioDto lector) {
        return "DOCENTE".equals(lector.tipo()) ? 5 : 3;
    }

    // RN02
    public static int diasPlazo(UsuarioDto lector) {
        return "DOCENTE".equals(lector.tipo()) ? 14 : 7;
    }

    // Crea un préstamo ACTIVO con su fecha de vencimiento (fecha ya truncada a segundos)
    public static Prestamo nuevoPrestamo(UsuarioDto lector, Integer libCodigo, Integer usuCodigoBibliotecario,
                                         LocalDateTime fecha) {
        Prestamo p = new Prestamo();
        p.setUsuCodigo(lector.usuCodigo());
        p.setLibCodigo(libCodigo);
        p.setUsuCodigoBibliotecario(usuCodigoBibliotecario);
        p.setFechaPrestamo(fecha);
        p.setFechaVencimiento(fecha.toLocalDate().plusDays(diasPlazo(lector)));
        p.setDiasRetraso((short) 0);
        p.setEstado(EstadoPrestamo.ACTIVO);
        return p;
    }
}
