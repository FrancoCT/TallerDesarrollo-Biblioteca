import { useEffect, useState, type FormEvent } from 'react';
import { Check, CircleCheck, Eye, EyeOff, KeyRound, X } from 'lucide-react';
import { ErrorApi, mensajeDe } from '../api/cliente';
import { cambiarContrasena } from '../api/servicios';
import { rutaInicio, useAuth, useSesion } from '../auth/AuthContext';
import Logo from '../components/Logo';
import { Alerta, Boton, CampoTexto } from '../components/ui';
import estilos from './CambiarContrasena.module.css';

// Mismas reglas que CambioPasswordRequest de ms-usuarios: ^(?=.*[A-Za-z])(?=.*\d).{8,72}$ y distinta de la actual
function reglas(actual: string, nueva: string, confirmacion: string) {
  return [
    { texto: 'Entre 8 y 72 caracteres', cumple: nueva.length >= 8 && nueva.length <= 72 },
    { texto: 'Al menos una letra', cumple: /[A-Za-z]/.test(nueva) },
    { texto: 'Al menos un número', cumple: /\d/.test(nueva) },
    { texto: 'Distinta de la contraseña actual', cumple: nueva.length > 0 && nueva !== actual },
    { texto: 'Las dos contraseñas coinciden', cumple: confirmacion.length > 0 && confirmacion === nueva },
  ];
}

interface Errores {
  actual?: string;
  nueva?: string;
  confirmacion?: string;
}

export default function CambiarContrasena() {
  const sesion = useSesion();
  const { cerrar, marcarContrasenaCambiada } = useAuth();
  const [obligatorio] = useState(sesion.debeCambiarPassword);
  const [actual, setActual] = useState('');
  const [nueva, setNueva] = useState('');
  const [confirmacion, setConfirmacion] = useState('');
  const [ver, setVer] = useState(false);
  const [errores, setErrores] = useState<Errores>({});
  const [problema, setProblema] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);
  const [listo, setListo] = useState(false);

  useEffect(() => {
    document.title = 'Cambiar contraseña · Biblioteca Universitaria';
  }, []);

  const lista = reglas(actual, nueva, confirmacion);
  const todas = lista.every((r) => r.cumple) && actual.length > 0;

  async function enviar(e: FormEvent) {
    e.preventDefault();
    setProblema(null);
    const nuevos: Errores = {};
    if (!actual) nuevos.actual = 'La contraseña actual es obligatoria';
    if (!lista.slice(0, 4).every((r) => r.cumple)) nuevos.nueva = 'La nueva contraseña no cumple todas las reglas';
    if (confirmacion !== nueva || !confirmacion) nuevos.confirmacion = 'Repite la nueva contraseña';
    setErrores(nuevos);
    if (Object.keys(nuevos).length > 0) return;

    setEnviando(true);
    try {
      await cambiarContrasena(sesion.usuario.usuCodigo, actual, nueva);
      marcarContrasenaCambiada();
      setListo(true);
    } catch (error) {
      if (error instanceof ErrorApi && error.codigo === 'PASSWORD_ACTUAL_INCORRECTA') {
        setErrores({ actual: error.message });
      } else if (error instanceof ErrorApi && error.codigo === 'PASSWORD_REPETIDA') {
        setErrores({ nueva: error.message });
      } else if (error instanceof ErrorApi && error.tieneCampos) {
        setErrores({ actual: error.campos.passwordActual, nueva: error.campos.passwordNueva });
      } else {
        setProblema(mensajeDe(error));
      }
    } finally {
      setEnviando(false);
    }
  }

  const tipoCampo = ver ? 'text' : 'password';

  return (
    <div className={estilos.pantalla}>
      <div className={estilos.contenedor}>
        <Logo />
        <main className={estilos.tarjeta}>
          {listo ? (
            <div className={estilos.listo}>
              <span className={estilos.iconoListo} aria-hidden="true"><CircleCheck /></span>
              <h1>Contraseña actualizada</h1>
              <p className="texto-secundario">Desde ahora ingresa con tu nueva contraseña.</p>
              <Boton a={rutaInicio(sesion.usuario.rol)} bloque>Continuar</Boton>
            </div>
          ) : (
            <>
              <span className={estilos.icono} aria-hidden="true"><KeyRound /></span>
              <h1>{obligatorio ? 'Crea tu nueva contraseña' : 'Cambiar contraseña'}</h1>
              {obligatorio && (
                <Alerta tipo="aviso" titulo="Primer ingreso">
                  Por seguridad, debes cambiar la contraseña que te entregó la biblioteca antes de continuar.
                </Alerta>
              )}
              {problema && <Alerta tipo="error">{problema}</Alerta>}

              <form onSubmit={enviar} noValidate className={estilos.campos}>
                <CampoTexto
                  etiqueta="Contraseña actual"
                  type={tipoCampo}
                  autoComplete="current-password"
                  value={actual}
                  onChange={(e) => setActual(e.target.value)}
                  error={errores.actual}
                  autoFocus
                />
                <CampoTexto
                  etiqueta="Nueva contraseña"
                  type={tipoCampo}
                  autoComplete="new-password"
                  value={nueva}
                  onChange={(e) => setNueva(e.target.value)}
                  error={errores.nueva}
                  accesorio={
                    <button
                      type="button"
                      className={estilos.ver}
                      onClick={() => setVer((v) => !v)}
                      aria-pressed={ver}
                      aria-label={ver ? 'Ocultar contraseñas' : 'Mostrar contraseñas'}
                    >
                      {ver ? <EyeOff aria-hidden="true" /> : <Eye aria-hidden="true" />}
                    </button>
                  }
                />
                <CampoTexto
                  etiqueta="Repite la nueva contraseña"
                  type={tipoCampo}
                  autoComplete="new-password"
                  value={confirmacion}
                  onChange={(e) => setConfirmacion(e.target.value)}
                  error={errores.confirmacion}
                />

                <div className={estilos.reglas}>
                  <p className={estilos.reglasTitulo} id="reglas-contrasena">Tu nueva contraseña debe tener:</p>
                  <ul aria-labelledby="reglas-contrasena">
                    {lista.map((r) => (
                      <li key={r.texto} className={r.cumple ? estilos.cumple : estilos.pendiente}>
                        <span className={estilos.marca} aria-hidden="true">{r.cumple ? <Check /> : <X />}</span>
                        {r.texto}
                        <span className="solo-lectores">{r.cumple ? ' (cumplida)' : ' (pendiente)'}</span>
                      </li>
                    ))}
                  </ul>
                </div>

                <Boton type="submit" bloque cargando={enviando} disabled={!todas}>
                  {enviando ? 'Guardando…' : 'Guardar nueva contraseña'}
                </Boton>
              </form>

              {obligatorio ? (
                <Boton variante="terciario" onClick={() => cerrar()}>Cerrar sesión</Boton>
              ) : (
                <Boton variante="terciario" a={rutaInicio(sesion.usuario.rol)}>Volver</Boton>
              )}
            </>
          )}
        </main>
      </div>
    </div>
  );
}
