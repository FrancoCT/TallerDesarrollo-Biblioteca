import { iniciales } from '../utils/formato';
import estilos from './Portada.module.css';

const TONOS = ['verde', 'amarillo', 'marron', 'menta'] as const;

// Portada generada: rectángulo pastel con las iniciales del título (sin imágenes externas)
export default function Portada({ titulo, codigo, mini = false }: { titulo: string; codigo: number; mini?: boolean }) {
  const tono = TONOS[codigo % TONOS.length];
  return (
    <div className={[estilos.portada, estilos[tono], mini && estilos.mini].filter(Boolean).join(' ')} aria-hidden="true">
      <span className={estilos.iniciales}>{iniciales(titulo)}</span>
      <span className={estilos.lomo} />
    </div>
  );
}
