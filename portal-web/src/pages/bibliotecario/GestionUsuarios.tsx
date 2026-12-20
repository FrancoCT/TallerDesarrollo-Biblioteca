import { useEffect, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ConciergeBell, KeyRound, Pencil, RotateCcw, Search, UserPlus, UserRoundCheck, UserRoundX, Users } from 'lucide-react';
import { mensajeDe } from '../../api/cliente';
import { cambiarEstadoUsuario, listarUsuarios, restablecerPassword } from '../../api/servicios';
import type { TipoUsuario, Usuario, UsuarioCreado } from '../../api/tipos';
import { useSesion } from '../../auth/AuthContext';
import { InsigniaRol } from '../../components/Estados';
import { Alerta, Boton, CampoTexto, Cargando, EstadoVacio, Insignia, Modal, Tabla, type Columna } from '../../components/ui';
import { plural } from '../../utils/formato';
import { useAviso } from '../../utils/useAviso';
import { useCarga } from '../../utils/useCarga';
import FormularioUsuario, { TIPOS_USUARIO } from './FormularioUsuario';
import ModalClave, { type ClaveUnaVez } from './ModalClave';
import estilos from './Gestion.module.css';

const nombreDe = (u: Usuario) => `${u.nombres} ${u.apellidos}`;

export default function GestionUsuarios() {
  const { usuario: yo } = useSesion();
  const [params, setParams] = useSearchParams();
  const [tipo, setTipo] = useState<TipoUsuario | null>(null);
  const [texto, setTexto] = useState('');
  const [q, setQ] = useState('');
  const lista = useCarga(() => listarUsuarios(tipo, q), [tipo, q]);
  const { aviso, mostrar } = useAviso();

  const [formulario, setFormulario] = useState<{ abierto: boolean; usuario: Usuario | null; version: number }>({ abierto: false, usuario: null, version: 0 });
  // Contraseña que se muestra una sola vez: vive solo aquí y se descarta al cerrar el modal
  const [clave, setClave] = useState<ClaveUnaVez | null>(null);

  const [cambio, setCambio] = useState<Usuario | null>(null);
  const [cambiando, setCambiando] = useState(false);
  const [errorCambio, setErrorCambio] = useState<string | null>(null);

  const [aRestablecer, setARestablecer] = useState<Usuario | null>(null);
  const [restableciendo, setRestableciendo] = useState(false);
  const [errorRestablecer, setErrorRestablecer] = useState<string | null>(null);

  const usuarios = lista.datos ?? [];
  const esPropio = (u: Usuario) => u.usuCodigo === yo.usuCodigo;

  useEffect(() => {
    if (params.get('nuevo') === '1') {
      abrir(null);
      setParams({}, { replace: true });
    }
  }, [params, setParams]);

  function abrir(u: Usuario | null) {
    setFormulario((f) => ({ abierto: true, usuario: u, version: f.version + 1 }));
  }

  const cerrarFormulario = () => setFormulario((f) => ({ ...f, abierto: false }));

  function buscar(e: FormEvent) {
    e.preventDefault();
    setQ(texto.trim());
  }

  function registrado(r: UsuarioCreado) {
    cerrarFormulario();
    setClave({
      titulo: 'Usuario registrado',
      nombre: nombreDe(r.usuario),
      correo: r.usuario.correo,
      password: r.passwordInicial,
      nota: 'Entrégala al usuario; no se volverá a mostrar. Deberá cambiarla en su primer ingreso.',
    });
    lista.recargar();
  }

  async function confirmarCambio() {
    if (!cambio || cambiando) return;
    setCambiando(true);
    setErrorCambio(null);
    try {
      const u = await cambiarEstadoUsuario(cambio.usuCodigo, !cambio.estado);
      setCambio(null);
      mostrar('exito', u.estado ? 'Usuario activado' : 'Usuario desactivado', <>{nombreDe(u)}.</>);
      lista.recargar();
    } catch (e) {
      setErrorCambio(mensajeDe(e)); // 409 RN08 o ULTIMO_BIBLIOTECARIO
    } finally {
      setCambiando(false);
    }
  }

  async function confirmarRestablecer() {
    if (!aRestablecer || restableciendo) return;
    setRestableciendo(true);
    setErrorRestablecer(null);
    try {
      const r = await restablecerPassword(aRestablecer.usuCodigo);
      const u = aRestablecer;
      setARestablecer(null);
      setClave({
        titulo: 'Contraseña restablecida',
        nombre: nombreDe(u),
        correo: u.correo,
        password: r.passwordTemporal,
        nota: 'Entrégala al usuario; deberá cambiarla al ingresar. No se volverá a mostrar.',
        extra: r.cuentaDesbloqueada ? <Alerta tipo="exito">La cuenta también fue desbloqueada.</Alerta> : undefined,
      });
      mostrar('exito', 'Contraseña restablecida', <>{nombreDe(u)}.{r.cuentaDesbloqueada && <> La cuenta también fue desbloqueada.</>}</>);
    } catch (e) {
      setErrorRestablecer(mensajeDe(e));
    } finally {
      setRestableciendo(false);
    }
  }

  const columnas: Columna<Usuario>[] = [
    {
      clave: 'nombre',
      titulo: 'Nombre',
      principal: true,
      celda: (u) => (
        <span className={estilos.libroTexto}>
          <span>
            {nombreDe(u)}
            {esPropio(u) && <span className={estilos.tu}> (tú)</span>}
          </span>
          <span className={estilos.secundario}>{u.correo}</span>
        </span>
      ),
    },
    { clave: 'codigo', titulo: 'Código', celda: (u) => <span className={estilos.codigo}>{u.codigoUniversitario}</span> },
    { clave: 'dni', titulo: 'DNI', celda: (u) => <span className={estilos.codigo}>{u.dni}</span> },
    { clave: 'rol', titulo: 'Rol', celda: (u) => <InsigniaRol rol={u.tipo} /> },
    { clave: 'estado', titulo: 'Estado', celda: (u) => (u.estado ? <Insignia tono="verde">Activo</Insignia> : <Insignia tono="rojo">Inactivo</Insignia>) },
    {
      clave: 'acciones',
      titulo: 'Acciones',
      alinear: 'derecha',
      celda: (u) => (
        <span className={estilos.acciones}>
          {u.tipo !== 'BIBLIOTECARIO' && (
            <Boton tamano="sm" variante="terciario" a={`/mostrador?codigo=${u.codigoUniversitario}`} icono={<ConciergeBell aria-hidden="true" />}>
              Ver situación
            </Boton>
          )}
          <Boton tamano="sm" variante="terciario" icono={<Pencil aria-hidden="true" />} onClick={() => abrir(u)} aria-label={`Editar a ${nombreDe(u)}`}>
            Editar
          </Boton>
          {/* Sobre la propia cuenta no se ofrecen Restablecer ni Desactivar (se usa "Mi cuenta") */}
          {!esPropio(u) && u.estado && (
            <Boton
              tamano="sm"
              variante="terciario"
              icono={<KeyRound aria-hidden="true" />}
              onClick={() => {
                setErrorRestablecer(null);
                setARestablecer(u);
              }}
              aria-label={`Restablecer la contraseña de ${nombreDe(u)}`}
            >
              Restablecer
            </Boton>
          )}
          {!esPropio(u) && (
            <Boton
              tamano="sm"
              variante="terciario"
              icono={u.estado ? <UserRoundX aria-hidden="true" /> : <UserRoundCheck aria-hidden="true" />}
              onClick={() => {
                setErrorCambio(null);
                setCambio(u);
              }}
              aria-label={`${u.estado ? 'Desactivar' : 'Activar'} a ${nombreDe(u)}`}
            >
              {u.estado ? 'Desactivar' : 'Activar'}
            </Boton>
          )}
        </span>
      ),
    },
  ];

  return (
    <div className={estilos.pagina}>
      <form onSubmit={buscar} noValidate className={estilos.herramientas} role="search">
        <CampoTexto
          etiqueta="Buscar usuario"
          type="search"
          placeholder="Nombre, apellido, código o DNI"
          icono={<Search />}
          value={texto}
          onChange={(e) => setTexto(e.target.value)}
          className={estilos.busqueda}
        />
        <Boton type="submit" variante="secundario">Buscar</Boton>
        <Boton className={estilos.accionPrincipal} icono={<UserPlus aria-hidden="true" />} onClick={() => abrir(null)}>Registrar usuario</Boton>
      </form>

      <div className={estilos.chips} role="group" aria-label="Filtrar por tipo">
        <button type="button" className={estilos.chip} aria-pressed={tipo === null} onClick={() => setTipo(null)}>Todos</button>
        {TIPOS_USUARIO.map((t) => (
          <button key={t.valor} type="button" className={estilos.chip} aria-pressed={tipo === t.valor} onClick={() => setTipo(t.valor)}>
            {t.texto}
          </button>
        ))}
      </div>

      {aviso}

      {lista.cargando && !lista.datos && <Cargando tipo="filas" cantidad={5} etiqueta="Cargando usuarios…" />}
      {lista.error && (
        <Alerta tipo="error" titulo="No pudimos cargar los usuarios" accion={<Boton tamano="sm" variante="secundario" icono={<RotateCcw aria-hidden="true" />} onClick={lista.recargar}>Reintentar</Boton>}>
          {lista.error}
        </Alerta>
      )}
      {lista.datos && (
        <>
          <p className={estilos.nota}>{plural(usuarios.length, 'usuario', 'usuarios')}{q && <> para «{q}»</>}</p>
          {usuarios.length === 0 ? (
            <EstadoVacio icono={<Users />} titulo="No hay usuarios" mensaje="Prueba con otra búsqueda u otro tipo." />
          ) : (
            <Tabla descripcion="Usuarios" columnas={columnas} filas={usuarios} claveFila={(u) => u.usuCodigo} />
          )}
        </>
      )}

      <FormularioUsuario
        key={formulario.version}
        abierto={formulario.abierto}
        usuario={formulario.usuario}
        esPropio={formulario.usuario !== null && esPropio(formulario.usuario)}
        alCerrar={cerrarFormulario}
        alRegistrar={registrado}
        alActualizar={(u) => {
          cerrarFormulario();
          mostrar('exito', 'Cambios guardados', <>{nombreDe(u)}.</>);
          lista.recargar();
        }}
      />

      <ModalClave clave={clave} alCerrar={() => setClave(null)} />

      <Modal
        abierto={aRestablecer !== null}
        titulo="Restablecer contraseña"
        icono={<KeyRound />}
        alCerrar={() => setARestablecer(null)}
        bloqueado={restableciendo}
        acciones={
          <>
            <Boton variante="secundario" onClick={() => setARestablecer(null)} disabled={restableciendo}>Cancelar</Boton>
            <Boton onClick={confirmarRestablecer} cargando={restableciendo}>{restableciendo ? 'Guardando…' : 'Generar contraseña temporal'}</Boton>
          </>
        }
      >
        {aRestablecer && (
          <>
            <p>
              Se generará una contraseña temporal para <strong>{nombreDe(aRestablecer)}</strong>. La actual dejará de funcionar.
            </p>
            <p className="texto-secundario">Si la cuenta está bloqueada por intentos fallidos, también se desbloquea.</p>
            {errorRestablecer && <Alerta tipo="error" titulo="No se pudo restablecer">{errorRestablecer}</Alerta>}
          </>
        )}
      </Modal>

      <Modal
        abierto={cambio !== null}
        titulo={cambio?.estado ? 'Desactivar usuario' : 'Activar usuario'}
        icono={cambio?.estado ? <UserRoundX /> : <UserRoundCheck />}
        alCerrar={() => setCambio(null)}
        bloqueado={cambiando}
        acciones={
          <>
            <Boton variante="secundario" onClick={() => setCambio(null)} disabled={cambiando}>Cancelar</Boton>
            <Boton variante={cambio?.estado ? 'peligro' : 'principal'} onClick={confirmarCambio} cargando={cambiando}>
              {cambiando ? 'Guardando…' : cambio?.estado ? 'Desactivar' : 'Activar'}
            </Boton>
          </>
        }
      >
        {cambio && (
          <>
            <p>{cambio.estado ? '¿Desactivar' : '¿Activar'} a <strong>{nombreDe(cambio)}</strong> ({cambio.codigoUniversitario})?</p>
            <p className="texto-secundario">
              {!cambio.estado
                ? 'Podrá volver a ingresar al portal.'
                : cambio.tipo === 'BIBLIOTECARIO'
                  ? 'No podrá ingresar al portal. Debe quedar al menos un bibliotecario activo.'
                  : 'No podrá ingresar al portal ni recibir préstamos. No se puede desactivar si tiene préstamos activos o reservas pendientes.'}
            </p>
            {errorCambio && <Alerta tipo="error" titulo="No se pudo cambiar el estado">{errorCambio}</Alerta>}
          </>
        )}
      </Modal>
    </div>
  );
}
