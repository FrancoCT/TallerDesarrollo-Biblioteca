import { ChevronLeft, ChevronRight } from 'lucide-react';
import estilos from './Paginacion.module.css';

interface Props {
  /** Página actual, desde 0 (como el backend) */
  pagina: number;
  totalPaginas: number;
  alCambiar: (pagina: number) => void;
}

/** Hasta 5 números alrededor de la página actual */
function paginasVisibles(actual: number, total: number): number[] {
  const inicio = Math.max(0, Math.min(actual - 2, total - 5));
  const fin = Math.min(total, inicio + 5);
  return Array.from({ length: fin - inicio }, (_, i) => inicio + i);
}

export default function Paginacion({ pagina, totalPaginas, alCambiar }: Props) {
  if (totalPaginas <= 1) return null;
  return (
    <nav className={estilos.paginacion} aria-label="Paginación">
      <button
        type="button"
        className={estilos.flecha}
        onClick={() => alCambiar(pagina - 1)}
        disabled={pagina === 0}
      >
        <ChevronLeft aria-hidden="true" /> <span>Anterior</span>
      </button>
      <ol className={estilos.numeros}>
        {paginasVisibles(pagina, totalPaginas).map((p) => (
          <li key={p}>
            <button
              type="button"
              className={estilos.numero}
              aria-current={p === pagina ? 'page' : undefined}
              aria-label={`Página ${p + 1}`}
              onClick={() => alCambiar(p)}
            >
              {p + 1}
            </button>
          </li>
        ))}
      </ol>
      <span className={estilos.resumen}>Página {pagina + 1} de {totalPaginas}</span>
      <button
        type="button"
        className={estilos.flecha}
        onClick={() => alCambiar(pagina + 1)}
        disabled={pagina >= totalPaginas - 1}
      >
        <span>Siguiente</span> <ChevronRight aria-hidden="true" />
      </button>
    </nav>
  );
}
