import type { ReactNode } from 'react';
import { Navigate } from 'react-router-dom';
import type { Rol } from '../api/tipos';
import { useAuth } from './AuthContext';

interface Props {
  /** Roles que pueden abrir la ruta; sin roles, basta con tener sesión */
  roles?: Rol[];
  /** La pantalla de cambio de contraseña no exige haberla cambiado */
  permitirCambioPendiente?: boolean;
  children: ReactNode;
}

export default function RutaProtegida({ roles, permitirCambioPendiente = false, children }: Props) {
  const { sesion } = useAuth();

  // Sin sesión, a ingresar. La página de retorno (solo tras una sesión expirada) la guarda AuthContext
  if (!sesion) {
    return <Navigate to="/ingresar" replace />;
  }
  // Primer ingreso: el cambio de contraseña es obligatorio antes de cualquier otra pantalla
  if (sesion.debeCambiarPassword && !permitirCambioPendiente) {
    return <Navigate to="/cambiar-contrasena" replace />;
  }
  if (roles && !roles.includes(sesion.usuario.rol)) {
    return <Navigate to="/sin-permiso" replace />;
  }
  return <>{children}</>;
}
