// Situación del lector para prestar, en el mismo orden que ValidadorLector de ms-prestamos:
// LECTOR_INVALIDO → RN05 (desactivado) → RN05 (sanción) → RN04 (vencidos) → RN01 (límite).
// El backend sigue siendo quien decide; esto solo evita intentos que ya se sabe que fallarán.
import type { MisPrestamos, Usuario } from '../../../api/tipos';
import type { TonoInsignia } from '../../../components/ui';
import { fecha, plural } from '../../../utils/formato';

export interface Cupo {
  tono: Extract<TonoInsignia, 'verde' | 'amarillo' | 'rojo'>;
  /** Texto grande del contador */
  titulo: string;
  /** Línea de abajo */
  detalle: string;
  /** Si no puede recibir préstamos, la razón (se muestra en el formulario) */
  bloqueo: string | null;
}

export function calcularCupo(lector: Usuario, s: MisPrestamos): Cupo {
  const limite = `Límite: ${s.limite}`;
  if (lector.tipo === 'BIBLIOTECARIO') {
    return { tono: 'rojo', titulo: 'No es lector', detalle: limite, bloqueo: 'Solo los alumnos y docentes pueden recibir préstamos.' };
  }
  if (!lector.estado) {
    return { tono: 'rojo', titulo: 'Cuenta inactiva', detalle: limite, bloqueo: 'El lector está desactivado (RN05).' };
  }
  if (s.habilitadoDesde) {
    return {
      tono: 'amarillo',
      titulo: 'Sancionado',
      detalle: `Desde el ${fecha(s.habilitadoDesde)}`,
      bloqueo: `Tiene una sanción vigente (RN05): podrá recibir préstamos desde el ${fecha(s.habilitadoDesde)}.`,
    };
  }
  if (s.prestamosVencidos > 0) {
    return {
      tono: 'rojo',
      titulo: s.prestamosVencidos === 1 ? 'Tiene un vencido' : `Tiene ${s.prestamosVencidos} vencidos`,
      detalle: limite,
      bloqueo: `Debe devolver ${s.prestamosVencidos === 1 ? 'su préstamo vencido' : 'sus préstamos vencidos'} antes de recibir otro (RN04).`,
    };
  }
  // RN01: préstamos activos + reservas pendientes < límite (el límite lo informa el backend)
  const quedan = Math.max(0, s.limite - (s.prestamosActivos + s.reservasPendientes));
  if (quedan === 0) {
    return {
      tono: 'amarillo',
      titulo: 'Alcanzó su límite',
      detalle: limite,
      bloqueo: `Tiene ${plural(s.prestamosActivos, 'préstamo activo', 'préstamos activos')} y ${plural(s.reservasPendientes, 'reserva pendiente', 'reservas pendientes')}, el máximo permitido (RN01). Las reservas pendientes sí se pueden entregar.`,
    };
  }
  return { tono: 'verde', titulo: quedan === 1 ? '1 préstamo más' : `${quedan} préstamos más`, detalle: limite, bloqueo: null };
}
