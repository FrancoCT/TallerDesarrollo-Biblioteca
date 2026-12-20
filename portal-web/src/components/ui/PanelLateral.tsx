import { useEffect, useId, useRef, type ReactNode } from 'react';
import { X } from 'lucide-react';
import estilos from './PanelLateral.module.css';

interface Props {
  abierto: boolean;
  titulo: string;
  descripcion?: string;
  alCerrar: () => void;
  /** Botones del pie (Guardar, Cancelar) */
  acciones?: ReactNode;
  bloqueado?: boolean;
  children: ReactNode;
}

// Formulario que entra por la derecha (en el celular ocupa toda la pantalla). Usa <dialog> como el Modal.
export default function PanelLateral({ abierto, titulo, descripcion, alCerrar, acciones, bloqueado = false, children }: Props) {
  const ref = useRef<HTMLDialogElement>(null);
  const idTitulo = useId();

  useEffect(() => {
    const dialogo = ref.current;
    if (!dialogo) return;
    if (abierto && !dialogo.open) dialogo.showModal();
    if (!abierto && dialogo.open) dialogo.close();
  }, [abierto]);

  const cerrar = () => {
    if (!bloqueado) alCerrar();
  };

  return (
    <dialog
      ref={ref}
      className={estilos.panel}
      aria-labelledby={idTitulo}
      onCancel={(e) => {
        e.preventDefault();
        cerrar();
      }}
      onClick={(e) => {
        if (e.target === ref.current) cerrar();
      }}
    >
      {abierto && (
        <div className={estilos.contenido}>
          <header className={estilos.cabecera}>
            <div>
              <h2 id={idTitulo}>{titulo}</h2>
              {descripcion && <p className="texto-secundario">{descripcion}</p>}
            </div>
            <button type="button" className={estilos.cerrar} onClick={cerrar} aria-label="Cerrar" disabled={bloqueado}>
              <X aria-hidden="true" />
            </button>
          </header>
          <div className={estilos.cuerpo}>{children}</div>
          {acciones && <footer className={estilos.pie}>{acciones}</footer>}
        </div>
      )}
    </dialog>
  );
}
