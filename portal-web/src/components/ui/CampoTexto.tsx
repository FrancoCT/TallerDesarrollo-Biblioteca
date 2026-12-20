import { forwardRef, useId, type InputHTMLAttributes, type ReactNode } from 'react';
import { CircleAlert } from 'lucide-react';
import estilos from './CampoTexto.module.css';

interface Props extends InputHTMLAttributes<HTMLInputElement> {
  etiqueta: string;
  ayuda?: ReactNode;
  error?: string;
  /** Elemento dentro del campo, a la derecha (por ejemplo, mostrar/ocultar contraseña) */
  accesorio?: ReactNode;
  /** Icono dentro del campo, a la izquierda */
  icono?: ReactNode;
  grande?: boolean;
}

const CampoTexto = forwardRef<HTMLInputElement, Props>(function CampoTexto(
  { etiqueta, ayuda, error, accesorio, icono, grande = false, id, className, ...resto }, ref,
) {
  const generado = useId();
  const idCampo = id ?? generado;
  const idAyuda = `${idCampo}-ayuda`;
  const idError = `${idCampo}-error`;
  const descritoPor = [error && idError, ayuda && idAyuda].filter(Boolean).join(' ') || undefined;

  return (
    <div className={[estilos.campo, className].filter(Boolean).join(' ')}>
      <label htmlFor={idCampo} className={estilos.etiqueta}>{etiqueta}</label>
      <div
        className={[estilos.caja, error && estilos.conError, grande && estilos.grande, resto.disabled && estilos.deshabilitado]
          .filter(Boolean)
          .join(' ')}
      >
        {icono && <span className={estilos.icono} aria-hidden="true">{icono}</span>}
        <input
          ref={ref}
          id={idCampo}
          className={estilos.entrada}
          aria-invalid={error ? true : undefined}
          aria-describedby={descritoPor}
          {...resto}
        />
        {accesorio && <span className={estilos.accesorio}>{accesorio}</span>}
      </div>
      {error && (
        <p id={idError} className={estilos.error}>
          <CircleAlert aria-hidden="true" /> {error}
        </p>
      )}
      {ayuda && <p id={idAyuda} className={estilos.ayuda}>{ayuda}</p>}
    </div>
  );
});

export default CampoTexto;
