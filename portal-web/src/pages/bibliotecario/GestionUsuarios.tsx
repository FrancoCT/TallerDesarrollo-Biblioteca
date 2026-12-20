import { useState, type FormEvent } from 'react';
import { ConciergeBell, RotateCcw, Search, UserRoundCheck, UserRoundX, Users } from 'lucide-react';
import { mensajeDe } from '../../api/cliente';
import { cambiarEstadoUsuario, listarUsuarios } from '../../api/servicios';
import type { TipoUsuario, Usuario } from '../../api/tipos';
import { useSesion } from '../../auth/AuthContext';
import { InsigniaRol } from '../../components/Estados';
import { Alerta, Boton, CampoTexto, Cargando, EstadoVacio, Insignia, Modal, Tabla, type Columna } from '../../components/ui';
import { plural } from '../../utils/formato';
import { useAviso } from '../../utils/useAviso';
import { useCarga } from '../../utils/useCarga';
import estilos from './Gestion.module.css';

const nombreDe = (u: Usuario) => `${u.nombres} ${u.apellidos}`;

const TIPOS_USUARIO: { valor: TipoUsuario; texto: string }[] = [
  { valor: 'ALUMNO', texto: 'Alumno' },
  { valor: 'DOCENTE', texto: 'Docente' },
  { valor: 'BIBLIOTECARIO', texto: 'Bibliotecario' },
];

// Rediseño (fase 3): las cuentas ya no las crea ni edita el bibliotecario. Los alumnos y docentes se registran
// solos (validados contra el padrón) y recuperan su contraseña por correo. Aquí solo se buscan y se activan o
// desactivan.

export default function GestionUsuarios() {
  const { usuario: yo } = useSesion();
  const [tipo, setTipo] = useState<TipoUsuario | null>(null);
  const [texto, setTexto] = useState('');
  const [q, setQ] = useState('');
  const lista = useCarga(() => listarUsuarios(tipo, q), [tipo, q]);
  const { aviso, mostrar } = useAviso();

  const [cambio, setCambio] = useState<Usuario | null>(null);
  const [cambiando, setCambiando] = useState(false);
  const [errorCambio, setErrorCambio] = useState<string | null>(null);

  const usuarios = lista.datos ?? [];
  const esPropio = (u: Usuario) => u.usuCodigo === yo.usuCodigo;

  function buscar(e: FormEvent) {
    e.preventDefault();
    setQ(texto.trim());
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
      setErrorCambio(mensajeDe(e)); // 409 NO_PUEDE_DESACTIVARSE o ULTIMO_BIBLIOTECARIO
    } finally {
      setCambiando(false);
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
          {/* La propia cuenta no se desactiva desde aquí */}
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
                  : 'No podrá ingresar al portal ni pedir préstamos o reservas. Sus préstamos pendientes siguen vigentes hasta que los devuelva.'}
            </p>
            {errorCambio && <Alerta tipo="error" titulo="No se pudo cambiar el estado">{errorCambio}</Alerta>}
          </>
        )}
      </Modal>
    </div>
  );
}
