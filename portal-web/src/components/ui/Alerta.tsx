import { useEffect, useRef, type ReactNode } from 'react';
import { CircleAlert, CircleCheck, Info, TriangleAlert, X } from 'lucide-react';
import estilos from './Alerta.module.css';

export type TipoAlerta = 'exito' | 'aviso' | 'error' | 'info';

const ICONOS = { exito: CircleCheck, aviso: TriangleAlert, error: CircleAlert, info: Info };

/** Duración de las alertas de éxito que se cierran solas */
export const DURACION_EXITO = 5000;

interface Props {
  tipo: TipoAlerta;
  titulo?: string;
  children?: ReactNode;
  /** Acción opcional a la derecha (por ejemplo, un enlace) */
  accion?: ReactNode;
  alCerrar?: () => void;
  /** Si se indica (en ms) junto con alCerrar, la alerta se cierra sola */
  duracion?: number;
}

export default function Alerta({ tipo, titulo, children, accion, alCerrar, duracion }: Props) {
  const Icono = ICONOS[tipo];
  // La función puede cambiar en cada render; el temporizador corre una sola vez desde que aparece la alerta
  // (para reiniciarlo con un mensaje nuevo, el que la usa le cambia la key)
  const cerrarRef = useRef(alCerrar);
  cerrarRef.current = alCerrar;

  useEffect(() => {
    if (!duracion) return;
    const temporizador = window.setTimeout(() => cerrarRef.current?.(), duracion);
    return () => window.clearTimeout(temporizador);
  }, [duracion]);

  return (
    <div className={`${estilos.alerta} ${estilos[tipo]}`} role={tipo === 'error' ? 'alert' : 'status'}>
      <Icono className={estilos.icono} aria-hidden="true" />
      <div className={estilos.texto}>
        {titulo && <p className={estilos.titulo}>{titulo}</p>}
        {children && <div>{children}</div>}
      </div>
      {accion && <div className={estilos.accion}>{accion}</div>}
      {alCerrar && (
        <button type="button" className={estilos.cerrar} onClick={alCerrar} aria-label="Cerrar aviso">
          <X aria-hidden="true" />
        </button>
      )}
    </div>
  );
}
