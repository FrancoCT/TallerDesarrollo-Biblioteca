import { useId, type ReactNode, type TextareaHTMLAttributes } from 'react';
import { CircleAlert } from 'lucide-react';
import campo from './CampoTexto.module.css';
import estilos from './CampoArea.module.css';

interface Props extends TextareaHTMLAttributes<HTMLTextAreaElement> {
  etiqueta: string;
  ayuda?: ReactNode;
  error?: string;
}

// Texto largo con contador de caracteres cuando hay maxLength
export default function CampoArea({ etiqueta, ayuda, error, id, className, maxLength, value, ...resto }: Props) {
  const generado = useId();
  const idCampo = id ?? generado;
  const idAyuda = `${idCampo}-ayuda`;
  const idError = `${idCampo}-error`;
  const descritoPor = [error && idError, ayuda && idAyuda].filter(Boolean).join(' ') || undefined;
  const largo = typeof value === 'string' ? value.length : 0;

  return (
    <div className={[campo.campo, className].filter(Boolean).join(' ')}>
      <label htmlFor={idCampo} className={campo.etiqueta}>{etiqueta}</label>
      <div className={[campo.caja, estilos.caja, error && campo.conError, resto.disabled && campo.deshabilitado].filter(Boolean).join(' ')}>
        <textarea
          id={idCampo}
          className={estilos.area}
          aria-invalid={error ? true : undefined}
          aria-describedby={descritoPor}
          maxLength={maxLength}
          value={value}
          rows={3}
          {...resto}
        />
      </div>
      <div className={estilos.pie}>
        <div>
          {error && (
            <p id={idError} className={campo.error}>
              <CircleAlert aria-hidden="true" /> {error}
            </p>
          )}
          {ayuda && <p id={idAyuda} className={campo.ayuda}>{ayuda}</p>}
        </div>
        {maxLength && <span className={estilos.contador} aria-live="polite">{largo}/{maxLength}</span>}
      </div>
    </div>
  );
}
