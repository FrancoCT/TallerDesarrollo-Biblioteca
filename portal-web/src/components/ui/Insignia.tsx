import type { ReactNode } from 'react';
import estilos from './Insignia.module.css';

/**
 * Estados: verde (Activo / Disponible) · amarillo (Vence pronto / Pendiente) · rojo (Vencido / Agotado) · marron (Devuelto).
 * Roles: contorno (Alumno) · marron (Docente) · oscuro (Bibliotecario).
 */
export type TonoInsignia = 'verde' | 'amarillo' | 'rojo' | 'marron' | 'neutro' | 'contorno' | 'oscuro';

interface Props {
  tono?: TonoInsignia;
  icono?: ReactNode;
  children: ReactNode;
}

export default function Insignia({ tono = 'neutro', icono, children }: Props) {
  return (
    <span className={`${estilos.insignia} ${estilos[tono]}`}>
      {icono}
      {children}
    </span>
  );
}
