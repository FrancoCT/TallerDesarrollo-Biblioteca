package pe.edu.unu.biblioteca.usuarios.dto;

import jakarta.validation.constraints.NotNull;

public record EstadoRequest(@NotNull(message = "Indique si el usuario queda activo (true) o inactivo (false)") Boolean activo) { }
