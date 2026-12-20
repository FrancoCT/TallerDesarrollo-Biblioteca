import type { ReactNode } from 'react';
import estilos from './Tabla.module.css';

export interface Columna<T> {
  clave: string;
  titulo: string;
  celda: (fila: T) => ReactNode;
  alinear?: 'izquierda' | 'derecha';
  /** En el celular, esta columna es el título de la tarjeta (sin etiqueta) */
  principal?: boolean;
}

interface Props<T> {
  columnas: Columna<T>[];
  filas: T[];
  claveFila: (fila: T) => string | number;
  /** Descripción para lectores de pantalla */
  descripcion: string;
}

// En pantallas anchas es una tabla; en el celular cada fila se apila como tarjeta (mismo HTML, solo CSS)
export default function Tabla<T>({ columnas, filas, claveFila, descripcion }: Props<T>) {
  return (
    <div className={estilos.contenedor}>
      <table className={estilos.tabla}>
        <caption className="solo-lectores">{descripcion}</caption>
        <thead>
          <tr>
            {columnas.map((c) => (
              <th key={c.clave} scope="col" className={c.alinear === 'derecha' ? estilos.derecha : undefined}>
                {c.titulo}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {filas.map((fila) => (
            <tr key={claveFila(fila)}>
              {columnas.map((c) => (
                <td
                  key={c.clave}
                  data-etiqueta={c.titulo}
                  className={[c.alinear === 'derecha' && estilos.derecha, c.principal && estilos.principal]
                    .filter(Boolean)
                    .join(' ') || undefined}
                >
                  {c.celda(fila)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
