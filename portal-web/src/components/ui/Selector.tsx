import { useId, type ReactNode, type SelectHTMLAttributes } from 'react';
import { ChevronDown, CircleAlert } from 'lucide-react';
import campo from './CampoTexto.module.css';
import estilos from './Selector.module.css';

export interface Opcion {
  valor: string;
  texto: string;
}

interface Props extends SelectHTMLAttributes<HTMLSelectElement> {
  etiqueta: string;
  opciones: Opcion[];
  /** Texto de la opción vacía (por ejemplo, "Elige una categoría") */
  vacio?: string;
  ayuda?: ReactNode;
  error?: string;
}

// Mismo aspecto que CampoTexto: etiqueta, ayuda y error debajo
export default function Selector({ etiqueta, opciones, vacio, ayuda, error, id, className, ...resto }: Props) {
  const generado = useId();
  const idCampo = id ?? generado;
  const idAyuda = `${idCampo}-ayuda`;
  const idError = `${idCampo}-error`;
  const descritoPor = [error && idError, ayuda && idAyuda].filter(Boolean).join(' ') || undefined;

  return (
    <div className={[campo.campo, className].filter(Boolean).join(' ')}>
      <label htmlFor={idCampo} className={campo.etiqueta}>{etiqueta}</label>
      <div className={[campo.caja, estilos.caja, error && campo.conError, resto.disabled && campo.deshabilitado].filter(Boolean).join(' ')}>
        <select
          id={idCampo}
          className={estilos.selector}
          aria-invalid={error ? true : undefined}
          aria-describedby={descritoPor}
          {...resto}
        >
          {vacio !== undefined && <option value="">{vacio}</option>}
          {opciones.map((o) => (
            <option key={o.valor} value={o.valor}>{o.texto}</option>
          ))}
        </select>
        <ChevronDown className={estilos.flecha} aria-hidden="true" />
      </div>
      {error && (
        <p id={idError} className={campo.error}>
          <CircleAlert aria-hidden="true" /> {error}
        </p>
      )}
      {ayuda && <p id={idAyuda} className={campo.ayuda}>{ayuda}</p>}
    </div>
  );
}
