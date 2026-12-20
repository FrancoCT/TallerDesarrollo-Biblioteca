import { useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import {
  BookCopy, Bookmark, BookMarked, CalendarX, ChartBar, ConciergeBell, House, LayoutDashboard, Library, LogOut, Menu, Tags,
  Users, X, type LucideIcon,
} from 'lucide-react';
import type { Rol } from '../api/tipos';
import { esLector, useAuth, useSesion } from '../auth/AuthContext';
import Logo from '../components/Logo';
import estilos from './Estructura.module.css';
import MiCuenta from './MiCuenta';

interface ItemMenu {
  ruta: string;
  texto: string;
  icono: LucideIcon;
}

const MENU_LECTOR: ItemMenu[] = [
  { ruta: '/inicio', texto: 'Inicio', icono: House },
  { ruta: '/catalogo', texto: 'Catálogo', icono: Library },
  { ruta: '/mis-prestamos', texto: 'Mis préstamos', icono: BookMarked },
  { ruta: '/mis-reservas', texto: 'Mis reservas', icono: Bookmark },
];

const MENU_BIBLIOTECARIO: ItemMenu[] = [
  { ruta: '/panel', texto: 'Panel', icono: LayoutDashboard },
  { ruta: '/mostrador', texto: 'Mostrador', icono: ConciergeBell },
  { ruta: '/vencidos', texto: 'Préstamos vencidos', icono: CalendarX },
  { ruta: '/gestion/libros', texto: 'Libros', icono: BookCopy },
  { ruta: '/gestion/categorias', texto: 'Categorías', icono: Tags },
  { ruta: '/gestion/usuarios', texto: 'Usuarios', icono: Users },
  { ruta: '/reportes', texto: 'Reportes', icono: ChartBar },
];

const menuDe = (rol: Rol) => (esLector(rol) ? MENU_LECTOR : MENU_BIBLIOTECARIO);

function Navegacion({ items, alCerrarSesion }: { items: ItemMenu[]; alCerrarSesion: () => void }) {
  return (
    <>
      <nav aria-label="Menú principal" className={estilos.nav}>
        <ul>
          {items.map(({ ruta, texto, icono: Icono }) => (
            <li key={ruta}>
              <NavLink to={ruta} className={({ isActive }) => (isActive ? `${estilos.item} ${estilos.activo}` : estilos.item)}>
                <Icono aria-hidden="true" />
                {texto}
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>
      <button type="button" className={estilos.salir} onClick={alCerrarSesion}>
        <LogOut aria-hidden="true" />
        Cerrar sesión
      </button>
    </>
  );
}

export default function Estructura() {
  const { usuario } = useSesion();
  const { cerrar } = useAuth();
  const ubicacion = useLocation();
  const [menuAbierto, setMenuAbierto] = useState(false);
  const items = menuDe(usuario.rol);
  const titulo = items.find((i) => ubicacion.pathname.startsWith(i.ruta))?.texto ?? 'Biblioteca Universitaria';

  // Al navegar se cierra el menú del celular
  useEffect(() => setMenuAbierto(false), [ubicacion.pathname]);

  useEffect(() => {
    document.title = `${titulo} · Biblioteca Universitaria`;
  }, [titulo]);

  return (
    <div className={estilos.estructura}>
      <a href="#contenido" className={estilos.saltar}>Saltar al contenido</a>

      <aside className={estilos.lateral}>
        <div className={estilos.marca}>
          <Logo />
        </div>
        <Navegacion items={items} alCerrarSesion={() => cerrar()} />
      </aside>

      <div className={estilos.principal}>
        <header className={estilos.superior}>
          <button
            type="button"
            className={estilos.botonMenu}
            onClick={() => setMenuAbierto((a) => !a)}
            aria-expanded={menuAbierto}
            aria-controls="menu-movil"
          >
            {menuAbierto ? <X aria-hidden="true" /> : <Menu aria-hidden="true" />}
            <span className="solo-lectores">{menuAbierto ? 'Cerrar menú' : 'Abrir menú'}</span>
          </button>
          <span className={estilos.logoMovil}>
            <Logo compacto />
          </span>
          <h1 className={estilos.titulo}>{titulo}</h1>

          <MiCuenta nombre={usuario.nombre} rol={usuario.rol} alCerrarSesion={() => cerrar()} />
        </header>

        {menuAbierto && (
          <div id="menu-movil" className={estilos.menuMovil}>
            <Navegacion items={items} alCerrarSesion={() => cerrar()} />
          </div>
        )}

        <main id="contenido" className={estilos.contenido} tabIndex={-1}>
          <Outlet />
        </main>
      </div>
    </div>
  );
}
