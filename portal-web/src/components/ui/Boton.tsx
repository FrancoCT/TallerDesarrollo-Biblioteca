import type { ButtonHTMLAttributes, ReactNode } from 'react';
import { Link } from 'react-router-dom';
import estilos from './Boton.module.css';

export type VarianteBoton = 'principal' | 'secundario' | 'terciario' | 'peligro';

interface Props extends ButtonHTMLAttributes<HTMLButtonElement> {
  variante?: VarianteBoton;
  tamano?: 'md' | 'sm';
  icono?: ReactNode;
  cargando?: boolean;
  /** Ocupa todo el ancho disponible */
  bloque?: boolean;
  /** Si se indica, se muestra como enlace interno con el aspecto del botón */
  a?: string;
}

export default function Boton({
  variante = 'principal', tamano = 'md', icono, cargando = false, bloque = false, a,
  className, children, disabled, type = 'button', ...resto
}: Props) {
  const clases = [estilos.boton, estilos[variante], estilos[tamano], bloque && estilos.bloque, className]
    .filter(Boolean)
    .join(' ');
  const contenido = (
    <>
      {cargando ? <span className={estilos.giro} aria-hidden="true" /> : icono}
      <span>{children}</span>
    </>
  );

  if (a) {
    return <Link to={a} className={clases}>{contenido}</Link>;
  }
  return (
    <button type={type} className={clases} disabled={disabled || cargando} aria-busy={cargando || undefined} {...resto}>
      {contenido}
    </button>
  );
}
