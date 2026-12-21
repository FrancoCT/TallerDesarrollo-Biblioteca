package pe.edu.unu.biblioteca.prestamos.service;

import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;

// Constantes de las reglas RN01, RN02 y RN09
public final class ReglasPrestamo {

    // RN09: horas que tiene el lector para recoger el libro que solicitó
    public static final int HORAS_PARA_RECOGER = 48;

    private ReglasPrestamo() { }

    // RN01
    public static int limitePrestamos(LectorDto lector) {
        return "DOCENTE".equals(lector.tipo()) ? 5 : 3;
    }

    // RN02
    public static int diasPlazo(LectorDto lector) {
        return "DOCENTE".equals(lector.tipo()) ? 14 : 7;
    }
}
