// Páginas sencillas fuera de la estructura: 404 y "Sin permiso"
import { useEffect, type ReactNode } from 'react';
import { Ban, Compass, House } from 'lucide-react';
import { rutaInicio, useAuth } from '../auth/AuthContext';
import Logo from '../components/Logo';
import { Boton, EstadoVacio } from '../components/ui';
import estilos from './PantallaAviso.module.css';

function PantallaAviso({ icono, titulo, mensaje }: { icono: ReactNode; titulo: string; mensaje: string }) {
  const { sesion } = useAuth();
  // Inicio del rol actual (/panel o /inicio); sin sesión, a ingresar
  const destino = sesion ? rutaInicio(sesion.usuario.rol) : '/ingresar';

  useEffect(() => {
    document.title = `${titulo} · Biblioteca Universitaria`;
  }, [titulo]);

  return (
    <main className={estilos.pantalla}>
      <Logo />
      <EstadoVacio
        icono={icono}
        titulo={titulo}
        mensaje={mensaje}
        accion={
          <Boton a={destino} icono={<House aria-hidden="true" />}>
            {sesion ? 'Volver al inicio' : 'Ir a ingresar'}
          </Boton>
        }
      />
    </main>
  );
}

export function NoEncontrado() {
  return (
    <PantallaAviso
      icono={<Compass />}
      titulo="Página no encontrada"
      mensaje="Parece que este libro no está en el estante. Revisa la dirección o vuelve al inicio."
    />
  );
}

export function SinPermiso() {
  return (
    <PantallaAviso
      icono={<Ban />}
      titulo="Sin permiso"
      mensaje="Tu cuenta no tiene acceso a esta sección. Si crees que es un error, consulta en la biblioteca."
    />
  );
}
