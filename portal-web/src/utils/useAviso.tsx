import { useCallback, useState, type ReactNode } from 'react';
import { Alerta, DURACION_EXITO, type TipoAlerta } from '../components/ui';

interface Aviso {
  id: number;
  tipo: TipoAlerta;
  titulo?: string;
  texto?: ReactNode;
}

let siguiente = 0;

/**
 * Aviso del resultado de una acción. El de éxito se cierra solo a los 5 s;
 * los demás (aviso, error) quedan hasta que se cierran.
 */
export function useAviso() {
  const [aviso, setAviso] = useState<Aviso | null>(null);

  const mostrar = useCallback((tipo: TipoAlerta, titulo?: string, texto?: ReactNode) => {
    siguiente += 1;
    setAviso({ id: siguiente, tipo, titulo, texto });
  }, []);

  const cerrar = useCallback(() => setAviso(null), []);

  const elemento = aviso ? (
    <Alerta
      key={aviso.id}
      tipo={aviso.tipo}
      titulo={aviso.titulo}
      alCerrar={cerrar}
      duracion={aviso.tipo === 'exito' ? DURACION_EXITO : undefined}
    >
      {aviso.texto}
    </Alerta>
  ) : null;

  /** Cambia con cada aviso nuevo (sirve para desplazarse hasta él) */
  const clave = aviso?.id ?? null;

  return { aviso: elemento, clave, mostrar, cerrar };
}
