import type { HTMLAttributes, ReactNode } from 'react';
import estilos from './Tarjeta.module.css';

interface Props extends HTMLAttributes<HTMLElement> {
  titulo?: ReactNode;
  icono?: ReactNode;
  acciones?: ReactNode;
}

export default function Tarjeta({ titulo, icono, acciones, className, children, ...resto }: Props) {
  return (
    <section className={[estilos.tarjeta, className].filter(Boolean).join(' ')} {...resto}>
      {(titulo || acciones) && (
        <header className={estilos.cabecera}>
          {titulo && (
            <h2 className={estilos.titulo}>
              {icono && <span className={estilos.icono} aria-hidden="true">{icono}</span>}
              {titulo}
            </h2>
          )}
          {acciones && <div className={estilos.acciones}>{acciones}</div>}
        </header>
      )}
      {children}
    </section>
  );
}
