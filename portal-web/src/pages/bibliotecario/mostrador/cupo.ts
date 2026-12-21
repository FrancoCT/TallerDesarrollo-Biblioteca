// Situación del lector, en el mismo orden que ValidadorLector de ms-prestamos:
// LECTOR_INVALIDO → RN05 (desactivado) → RN05 (sanción) → RN04 (vencidos) → RN01 (límite).
// El backend sigue siendo quien decide; esto solo lo muestra en la ficha del mostrador.
import type { MisPrestamos, Usuario } from '../../../api/tipos';
import type { TonoInsignia } from '../../../components/ui';
import { fecha } from '../../../utils/formato';

export interface Cupo {
  tono: Extract<TonoInsignia, 'verde' | 'amarillo' | 'rojo'>;
  /** Texto grande del contador */
  titulo: string;
  /** Línea de abajo */
  detalle: string;
}

export function calcularCupo(lector: Usuario, s: MisPrestamos): Cupo {
  const limite = `Límite: ${s.limite}`;
  if (lector.tipo === 'BIBLIOTECARIO') return { tono: 'rojo', titulo: 'No es lector', detalle: limite };
  if (!lector.estado) return { tono: 'rojo', titulo: 'Cuenta inactiva', detalle: limite };
  if (s.habilitadoDesde) return { tono: 'amarillo', titulo: 'Sancionado', detalle: `Desde el ${fecha(s.habilitadoDesde)}` };
  if (s.prestamosVencidos > 0) {
    return { tono: 'rojo', titulo: s.prestamosVencidos === 1 ? 'Tiene un vencido' : `Tiene ${s.prestamosVencidos} vencidos`, detalle: limite };
  }
  // RN01: préstamos activos + solicitudes por recoger < límite (el límite lo informa el backend)
  const quedan = Math.max(0, s.limite - (s.prestamosActivos + s.solicitudesPendientes));
  if (quedan === 0) return { tono: 'amarillo', titulo: 'Alcanzó su límite', detalle: limite };
  return { tono: 'verde', titulo: quedan === 1 ? 'Puede pedir 1 más' : `Puede pedir ${quedan} más`, detalle: limite };
}
