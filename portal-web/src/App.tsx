import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { rutaInicio, useAuth } from './auth/AuthContext';
import RutaProtegida from './auth/RutaProtegida';
import Estructura from './layout/Estructura';
import GestionCategorias from './pages/bibliotecario/GestionCategorias';
import GestionUsuarios from './pages/bibliotecario/GestionUsuarios';
import GestionLibros from './pages/bibliotecario/GestionLibros';
import Mostrador from './pages/bibliotecario/mostrador/Mostrador';
import Panel from './pages/bibliotecario/Panel';
import Reportes from './pages/bibliotecario/Reportes';
import Vencidos from './pages/bibliotecario/Vencidos';
import CambiarContrasena from './pages/CambiarContrasena';
import Catalogo from './pages/Catalogo';
import GuiaEstilo from './pages/GuiaEstilo';
import Ingresar from './pages/Ingresar';
import Activar from './pages/Activar';
import Recuperar from './pages/Recuperar';
import Registro from './pages/Registro';
import Inicio from './pages/Inicio';
import MisPrestamos from './pages/MisPrestamos';
import MisReservas from './pages/MisReservas';
import { NoEncontrado, SinPermiso } from './pages/PantallaAviso';

function RedirigirLectores() {
  const { search } = useLocation();
  return <Navigate to={`/gestion/usuarios${search}`} replace />;
}

function Raiz() {
  const { sesion } = useAuth();
  return <Navigate to={sesion ? rutaInicio(sesion.usuario.rol) : '/ingresar'} replace />;
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<Raiz />} />
      <Route path="/ingresar" element={<Ingresar />} />
      {/* Autoservicio de la cuenta (fase 3): sin pasar por el bibliotecario */}
      <Route path="/registro" element={<Registro />} />
      <Route path="/recuperar" element={<Recuperar />} />
      <Route path="/activar" element={<Activar />} />
      <Route path="/estilo" element={<GuiaEstilo />} />
      <Route path="/sin-permiso" element={<SinPermiso />} />
      <Route
        path="/cambiar-contrasena"
        element={
          <RutaProtegida permitirCambioPendiente>
            <CambiarContrasena />
          </RutaProtegida>
        }
      />

      {/* Lector: ALUMNO y DOCENTE */}
      <Route
        element={
          <RutaProtegida roles={['ALUMNO', 'DOCENTE']}>
            <Estructura />
          </RutaProtegida>
        }
      >
        <Route path="/inicio" element={<Inicio />} />
        <Route path="/catalogo" element={<Catalogo />} />
        <Route path="/mis-prestamos" element={<MisPrestamos />} />
        <Route path="/mis-reservas" element={<MisReservas />} />
      </Route>

      {/* Bibliotecario */}
      <Route
        element={
          <RutaProtegida roles={['BIBLIOTECARIO']}>
            <Estructura />
          </RutaProtegida>
        }
      >
        <Route path="/panel" element={<Panel />} />
        <Route path="/mostrador" element={<Mostrador />} />
        <Route path="/vencidos" element={<Vencidos />} />
        <Route path="/gestion/libros" element={<GestionLibros />} />
        <Route path="/gestion/categorias" element={<GestionCategorias />} />
        <Route path="/gestion/usuarios" element={<GestionUsuarios />} />
        {/* Ruta anterior (Fase P2) */}
        <Route path="/gestion/lectores" element={<RedirigirLectores />} />
        <Route path="/reportes" element={<Reportes />} />
      </Route>

      <Route path="*" element={<NoEncontrado />} />
    </Routes>
  );
}
