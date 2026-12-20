import estilos from './Cargando.module.css';

interface Props {
  /** Forma del esqueleto: imita el contenido que va a aparecer */
  tipo?: 'resumen' | 'libros' | 'filas' | 'lineas';
  cantidad?: number;
  etiqueta?: string;
}

const Bloque = ({ className }: { className?: string }) => (
  <span className={[estilos.bloque, className].filter(Boolean).join(' ')} />
);

export default function Cargando({ tipo = 'lineas', cantidad = 3, etiqueta = 'Cargando…' }: Props) {
  const elementos = Array.from({ length: cantidad }, (_, i) => i);

  return (
    <div className={estilos[tipo]} role="status" aria-busy="true" aria-live="polite">
      <span className="solo-lectores">{etiqueta}</span>

      {tipo === 'resumen' &&
        elementos.map((i) => (
          <div key={i} className={estilos.tarjeta} aria-hidden="true">
            <Bloque className={estilos.icono} />
            <Bloque className={estilos.corta} />
            <Bloque className={estilos.grande} />
            <Bloque className={estilos.media} />
          </div>
        ))}

      {tipo === 'libros' &&
        elementos.map((i) => (
          <div key={i} className={estilos.libro} aria-hidden="true">
            <Bloque className={estilos.portada} />
            <div className={estilos.columna}>
              <Bloque className={estilos.media} />
              <Bloque className={estilos.corta} />
              <Bloque className={estilos.corta} />
              <Bloque className={estilos.boton} />
            </div>
          </div>
        ))}

      {tipo === 'filas' &&
        elementos.map((i) => (
          <div key={i} className={estilos.fila} aria-hidden="true">
            <Bloque className={estilos.media} />
            <Bloque className={estilos.corta} />
            <Bloque className={estilos.corta} />
            <Bloque className={estilos.pildora} />
          </div>
        ))}

      {tipo === 'lineas' &&
        elementos.map((i) => <Bloque key={i} className={i % 2 ? estilos.media : estilos.larga} />)}
    </div>
  );
}
