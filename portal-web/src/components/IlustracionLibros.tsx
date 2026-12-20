import estilos from './IlustracionLibros.module.css';

// Estante con libros (SVG propio, colores de la paleta). El viewBox se ajusta al estante, sin márgenes vacíos
export default function IlustracionLibros() {
  return (
    <svg className={estilos.ilustracion} viewBox="16 40 288 124" role="img" aria-label="Estante con libros">
      {/* Estante */}
      <rect className={estilos.madera} x="20" y="150" width="280" height="10" rx="4" />
      {/* Libros parados */}
      <rect className={estilos.verdeOscuro} x="40" y="62" width="26" height="88" rx="3" />
      <rect className={estilos.lomo} x="46" y="78" width="14" height="4" rx="2" />
      <rect className={estilos.verdeMedio} x="70" y="78" width="22" height="72" rx="3" />
      <rect className={estilos.amarillo} x="96" y="54" width="30" height="96" rx="3" />
      <rect className={estilos.lomoOscuro} x="103" y="70" width="16" height="4" rx="2" />
      <rect className={estilos.marron} x="130" y="70" width="20" height="80" rx="3" />
      {/* Libro inclinado */}
      <rect className={estilos.verdeClaro} x="160" y="66" width="24" height="86" rx="3" transform="rotate(14 172 150)" />
      {/* Libros apilados */}
      <rect className={estilos.verdeMedio} x="206" y="132" width="78" height="18" rx="3" />
      <rect className={estilos.marron} x="212" y="114" width="66" height="18" rx="3" />
      <rect className={estilos.amarillo} x="202" y="96" width="74" height="18" rx="3" />
      {/* Planta */}
      <rect className={estilos.madera} x="244" y="74" width="22" height="22" rx="4" />
      <path className={estilos.hoja} d="M255 74c-12-6-14-20-8-28 8 4 12 16 8 28z" />
      <path className={estilos.hoja} d="M255 74c8-10 22-10 28-4-6 8-18 10-28 4z" />
    </svg>
  );
}
