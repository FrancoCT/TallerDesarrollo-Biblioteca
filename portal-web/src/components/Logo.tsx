import { BookOpen } from 'lucide-react';
import estilos from './Logo.module.css';

// Logo propio del portal (no se usa el escudo ni el logo oficial de la UNU)
export default function Logo({ compacto = false }: { compacto?: boolean }) {
  return (
    <span className={estilos.logo}>
      <span className={estilos.marca} aria-hidden="true">
        <BookOpen />
      </span>
      {!compacto && (
        <span className={estilos.texto}>
          <span className={estilos.linea1}>Biblioteca</span>
          <span className={estilos.linea2}>Universitaria</span>
        </span>
      )}
      {compacto && <span className="solo-lectores">Biblioteca Universitaria</span>}
    </span>
  );
}
