// Insignias de estado de préstamos y reservas (mismos tonos en todo el portal)
import type { EstadoReserva, PrestamoItem, Rol } from '../api/tipos';
import { diasHasta, etiquetaRol } from '../utils/formato';
import { Insignia, type TonoInsignia } from './ui';

/** Días o menos para considerar que un préstamo "vence pronto" */
export const DIAS_VENCE_PRONTO = 2;

export function estadoPrestamo(p: PrestamoItem): { tono: TonoInsignia; texto: string } {
  if (p.estado === 'DEVUELTO') return { tono: 'marron', texto: 'Devuelto' };
  if (p.estado === 'DEVUELTO_CON_RETRASO') return { tono: 'marron', texto: 'Devuelto con retraso' };
  const dias = diasHasta(p.fechaVencimiento);
  if (p.vencido || dias < 0) return { tono: 'rojo', texto: 'Vencido' };
  if (dias <= DIAS_VENCE_PRONTO) return { tono: 'amarillo', texto: 'Vence pronto' };
  return { tono: 'verde', texto: 'Activo' };
}

export function InsigniaPrestamo({ prestamo }: { prestamo: PrestamoItem }) {
  const { tono, texto } = estadoPrestamo(prestamo);
  return <Insignia tono={tono}>{texto}</Insignia>;
}

const RESERVAS: Record<EstadoReserva, { tono: TonoInsignia; texto: string }> = {
  PENDIENTE: { tono: 'amarillo', texto: 'Pendiente' },
  ENTREGADA: { tono: 'verde', texto: 'Entregada' },
  CANCELADA: { tono: 'marron', texto: 'Cancelada' },
  VENCIDA: { tono: 'rojo', texto: 'Vencida' },
};

export function InsigniaReserva({ estado }: { estado: EstadoReserva }) {
  const { tono, texto } = RESERVAS[estado];
  return <Insignia tono={tono}>{texto}</Insignia>;
}

// Insignias de rol: distintas de las de estado
const TONOS_ROL: Record<Rol, TonoInsignia> = { ALUMNO: 'contorno', DOCENTE: 'marron', BIBLIOTECARIO: 'oscuro' };

export function InsigniaRol({ rol }: { rol: Rol }) {
  return <Insignia tono={TONOS_ROL[rol]}>{etiquetaRol(rol)}</Insignia>;
}
