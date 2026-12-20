package pe.edu.unu.biblioteca.prestamos.simulado;

import pe.edu.unu.biblioteca.prestamos.client.UsuarioClient;
import pe.edu.unu.biblioteca.prestamos.client.dto.UsuarioDto;

import java.util.Map;

// ms-usuarios simulado (mismos ids que 02_datos_prueba.sql)
public class UsuarioClientSimulado implements UsuarioClient {

    private final Map<Integer, UsuarioDto> usuarios = Map.of(
            1, new UsuarioDto(1, "2010000001", "70000001", "Rosa", "Vela", "rosa.vela@gmail.com", "BIBLIOTECARIO", true),
            2, new UsuarioDto(2, "2021000002", "70000002", "Ana", "Ríos", "ana.rios@gmail.com", "ALUMNO", true),
            3, new UsuarioDto(3, "2020000003", "70000003", "Luis", "Paz", "luis.paz@gmail.com", "DOCENTE", true),
            4, new UsuarioDto(4, "2021000004", "70000004", "Carlos", "Soto", "carlos.soto@gmail.com", "ALUMNO", true),
            5, new UsuarioDto(5, "2021000005", "70000005", "María", "León", "maria.leon@gmail.com", "ALUMNO", true),
            6, new UsuarioDto(6, "2021000006", "70000006", "Jorge", "Ruiz", "jorge.ruiz@gmail.com", "ALUMNO", true),
            7, new UsuarioDto(7, "2020000007", "70000007", "Elena", "Cruz", "elena.cruz@gmail.com", "DOCENTE", true));

    @Override
    public UsuarioDto obtenerPorCodigo(String codigoUniversitario) {
        return usuarios.values().stream()
                .filter(u -> u.codigoUniversitario().equals(codigoUniversitario))
                .findFirst()
                .orElseThrow(() -> ErroresFeignSimulados.error(404, "Usuario no encontrado"));
    }

    @Override
    public UsuarioDto obtenerPorId(Integer usuCodigo) {
        UsuarioDto u = usuarios.get(usuCodigo);
        if (u == null) {
            throw ErroresFeignSimulados.error(404, "Usuario no encontrado");
        }
        return u;
    }
}
