package pe.edu.unu.biblioteca.usuarios.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

// Contraseña inicial aleatoria: 10 caracteres, con al menos una letra y un número (matriz de validaciones)
@Component
public class GeneradorPassword {

    private static final String LETRAS = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ";   // sin l, I, O ambiguas
    private static final String NUMEROS = "23456789";                                          // sin 0 y 1
    private final SecureRandom random = new SecureRandom();

    public String generar() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            sb.append(LETRAS.charAt(random.nextInt(LETRAS.length())));
        }
        for (int i = 0; i < 3; i++) {
            sb.append(NUMEROS.charAt(random.nextInt(NUMEROS.length())));
        }
        return sb.toString();
    }
}
