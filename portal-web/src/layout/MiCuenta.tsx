import { useEffect, useId, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { ChevronDown, KeyRound, LogOut } from 'lucide-react';
import type { Rol } from '../api/tipos';
import { InsigniaRol } from '../components/Estados';
import { iniciales } from '../utils/formato';
import estilos from './MiCuenta.module.css';

interface Props {
  nombre: string;
  rol: Rol;
  alCerrarSesion: () => void;
}

// "Mi cuenta" (todos los roles): la ficha del usuario abre un menú con Cambiar contraseña y Cerrar sesión
export default function MiCuenta({ nombre, rol, alCerrarSesion }: Props) {
  const [abierto, setAbierto] = useState(false);
  const contenedor = useRef<HTMLDivElement>(null);
  const boton = useRef<HTMLButtonElement>(null);
  const idMenu = useId();
  const ubicacion = useLocation();

  useEffect(() => setAbierto(false), [ubicacion.pathname]);

  // Se cierra al hacer clic fuera o con Escape (y el foco vuelve a la ficha)
  useEffect(() => {
    if (!abierto) return;
    const alClic = (e: MouseEvent) => {
      if (!contenedor.current?.contains(e.target as Node)) setAbierto(false);
    };
    const alTecla = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setAbierto(false);
        boton.current?.focus();
      }
    };
    document.addEventListener('mousedown', alClic);
    document.addEventListener('keydown', alTecla);
    return () => {
      document.removeEventListener('mousedown', alClic);
      document.removeEventListener('keydown', alTecla);
    };
  }, [abierto]);

  return (
    <div ref={contenedor} className={estilos.contenedor}>
      <button
        ref={boton}
        type="button"
        className={estilos.ficha}
        aria-haspopup="menu"
        aria-expanded={abierto}
        aria-controls={idMenu}
        onClick={() => setAbierto((a) => !a)}
      >
        <span className={estilos.avatar} aria-hidden="true">{iniciales(nombre)}</span>
        <span className={estilos.datos}>
          <span className={estilos.nombre}>{nombre}</span>
          <InsigniaRol rol={rol} />
        </span>
        <ChevronDown className={estilos.flecha} aria-hidden="true" />
        <span className="solo-lectores">Mi cuenta</span>
      </button>

      {abierto && (
        <div id={idMenu} className={estilos.menu} role="menu" aria-label="Mi cuenta">
          <p className={estilos.cabecera} role="presentation">
            <span className={estilos.titulo}>Mi cuenta</span>
            <span className={estilos.secundario}>{nombre}</span>
          </p>
          <Link to="/cambiar-contrasena" className={estilos.opcion} role="menuitem">
            <KeyRound aria-hidden="true" /> Cambiar contraseña
          </Link>
          <button type="button" className={`${estilos.opcion} ${estilos.salir}`} role="menuitem" onClick={alCerrarSesion}>
            <LogOut aria-hidden="true" /> Cerrar sesión
          </button>
        </div>
      )}
    </div>
  );
}
