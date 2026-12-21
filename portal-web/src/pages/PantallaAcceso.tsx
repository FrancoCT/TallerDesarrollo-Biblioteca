import type { ReactNode } from 'react';
import IlustracionLibros from '../components/IlustracionLibros';
import Logo from '../components/Logo';
import estilos from './Acceso.module.css';

// Diseño común de las pantallas sin sesión: ingresar, crear cuenta y recuperar la contraseña
export default function PantallaAcceso({ children }: { children: ReactNode }) {
  return (
    <div className={estilos.pantalla}>
      <section className={estilos.panel} aria-hidden="true">
        <Logo />
        {/* Título, texto y estante en un solo bloque centrado verticalmente */}
        <div className={estilos.bloque}>
          <div className={estilos.panelTexto}>
            <p className={estilos.lema}>Tu biblioteca, a un clic</p>
            <p className={estilos.descripcion}>
              Crea tu cuenta con tu código universitario, consulta el catálogo, solicita libros y revisa tus préstamos
              desde cualquier lugar.
            </p>
          </div>
          <IlustracionLibros />
        </div>
      </section>

      <main className={estilos.lado}>
        <div className={estilos.formulario}>
          <div className={estilos.logoMovil}>
            <Logo />
          </div>
          {children}
        </div>
      </main>
    </div>
  );
}
