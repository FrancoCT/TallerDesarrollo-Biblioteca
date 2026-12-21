// Insignias de estado de préstamos (mismos tonos en todo el portal)
import type { PrestamoItem, Rol } from '../api/tipos';
import { diasHasta, etiquetaRol } from '../utils/formato';
import { Insignia, type TonoInsignia } from './ui';

/** Días o menos para considerar que un préstamo "vence pronto" */
export const DIAS_VENCE_PRONTO = 2;

export function estadoPrestamo(p: PrestamoItem): { tono: TonoInsignia; texto: string } {
  if (p.estado === 'SOLICITADO') return { tono: 'amarillo', texto: 'Por recoger' };
  if (p.estado === 'CANCELADO') return { tono: 'marron', texto: 'Cancelado' };
  if (p.estado === 'EXPIRADO') return { tono: 'rojo', texto: 'No recogido' };
  if (p.estado === 'DEVUELTO') return { tono: 'marron', texto: 'Devuelto' };
  if (p.estado === 'DEVUELTO_CON_RETRASO') return { tono: 'marron', texto: 'Devuelto con retraso' };
  const dias = p.fechaVencimiento ? diasHasta(p.fechaVencimiento) : 0;
  if (p.vencido || dias < 0) return { tono: 'rojo', texto: 'Vencido' };
  if (dias <= DIAS_VENCE_PRONTO) return { tono: 'amarillo', texto: 'Vence pronto' };
  return { tono: 'verde', texto: 'Activo' };
}

export function InsigniaPrestamo({ prestamo }: { prestamo: PrestamoItem }) {
  const { tono, texto } = estadoPrestamo(prestamo);
  return <Insignia tono={tono}>{texto}</Insignia>;
}

// Insignias de rol: distintas de las de estado
const TONOS_ROL: Record<Rol, TonoInsignia> = { ALUMNO: 'contorno', DOCENTE: 'marron', BIBLIOTECARIO: 'oscuro' };

export function InsigniaRol({ rol }: { rol: Rol }) {
  return <Insignia tono={TONOS_ROL[rol]}>{etiquetaRol(rol)}</Insignia>;
}
