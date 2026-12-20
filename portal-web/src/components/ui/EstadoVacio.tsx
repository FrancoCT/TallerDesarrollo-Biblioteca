import type { ReactNode } from 'react';
import estilos from './EstadoVacio.module.css';

interface Props {
  icono: ReactNode;
  titulo: string;
  mensaje?: ReactNode;
  accion?: ReactNode;
  /** Sin borde ni fondo, para usarlo dentro de una tarjeta */
  sencillo?: boolean;
}

export default function EstadoVacio({ icono, titulo, mensaje, accion, sencillo = false }: Props) {
  return (
    <div className={[estilos.vacio, sencillo && estilos.sencillo].filter(Boolean).join(' ')}>
      <span className={estilos.icono} aria-hidden="true">{icono}</span>
      <h3 className={estilos.titulo}>{titulo}</h3>
      {mensaje && <p className={estilos.mensaje}>{mensaje}</p>}
      {accion && <div className={estilos.accion}>{accion}</div>}
    </div>
  );
}
