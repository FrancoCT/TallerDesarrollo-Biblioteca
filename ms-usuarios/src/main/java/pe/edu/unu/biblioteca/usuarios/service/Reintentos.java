package pe.edu.unu.biblioteca.usuarios.service;

import org.springframework.dao.PessimisticLockingFailureException;

import java.util.function.Supplier;

// P4 (ULTIMO_BIBLIOTECARIO): cuando dos bibliotecarios se desactivan uno al otro a la vez, MySQL puede
// anular una transacción por interbloqueo (deadlock, error 1213). Se repite la operación: en el segundo
// intento ya ve el resultado de la otra y responde 409 ULTIMO_BIBLIOTECARIO en lugar de un 500.
// Debe llamarse FUERA de la transacción (desde el controlador), para que cada intento sea una transacción nueva.
public final class Reintentos {

    static final int INTENTOS = 3;

    private Reintentos() { }

    public static <T> T alInterbloquear(Supplier<T> operacion) {
        PessimisticLockingFailureException ultimo = null;
        for (int i = 0; i < INTENTOS; i++) {
            try {
                return operacion.get();
            } catch (PessimisticLockingFailureException e) {   // incluye CannotAcquireLockException (deadlock)
                ultimo = e;
            }
        }
        throw ultimo;
    }
}
