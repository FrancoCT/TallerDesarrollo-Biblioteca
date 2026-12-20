import estilos from './GraficoBarras.module.css';

export interface Barra {
  clave: string | number;
  etiqueta: string;
  valor: number;
}

interface Props {
  barras: Barra[];
  /** Descripción para lectores de pantalla */
  descripcion: string;
  /** Unidad después del número (por ejemplo, "préstamos") */
  unidad?: (valor: number) => string;
}

// Barras horizontales hechas solo con CSS: verde 700, la primera en verde 900, número al final
export default function GraficoBarras({ barras, descripcion, unidad }: Props) {
  const maximo = Math.max(1, ...barras.map((b) => b.valor));
  return (
    <figure className={estilos.grafico}>
      <figcaption className="solo-lectores">{descripcion}</figcaption>
      <ol className={estilos.lista}>
        {barras.map((b, i) => (
          <li key={b.clave} className={estilos.fila}>
            <span className={estilos.etiqueta} title={b.etiqueta}>{b.etiqueta}</span>
            <span className={estilos.pista}>
              <span
                className={i === 0 ? `${estilos.barra} ${estilos.primera}` : estilos.barra}
                style={{ width: `${(b.valor / maximo) * 100}%` }}
              />
              <span className={estilos.valor}>
                {b.valor}
                {unidad && <span className="solo-lectores"> {unidad(b.valor)}</span>}
              </span>
            </span>
          </li>
        ))}
      </ol>
    </figure>
  );
}
