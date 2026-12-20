import { useEffect, useId, useRef, type ReactNode } from 'react';
import { X } from 'lucide-react';
import estilos from './Modal.module.css';

interface Props {
  abierto: boolean;
  titulo: string;
  icono?: ReactNode;
  alCerrar: () => void;
  /** Botones del pie */
  acciones?: ReactNode;
  /** Mientras se procesa, no se puede cerrar */
  bloqueado?: boolean;
  children: ReactNode;
}

// <dialog> nativo: atrapa el foco, cierra con Escape y deja el resto de la página inerte
export default function Modal({ abierto, titulo, icono, alCerrar, acciones, bloqueado = false, children }: Props) {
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
      className={estilos.modal}
      aria-labelledby={idTitulo}
      onCancel={(e) => {
        e.preventDefault();
        cerrar();
      }}
      onClick={(e) => {
        if (e.target === ref.current) cerrar(); // clic en el velo
      }}
    >
      {abierto && (
        <div className={estilos.contenido}>
          <header className={estilos.cabecera}>
            {icono && <span className={estilos.icono} aria-hidden="true">{icono}</span>}
            <h2 id={idTitulo} className={estilos.titulo}>{titulo}</h2>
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
