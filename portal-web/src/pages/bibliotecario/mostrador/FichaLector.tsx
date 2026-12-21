import { BookMarked, Clock, PackageCheck, Undo2 } from 'lucide-react';
import type { MisPrestamos, PrestamoItem, Usuario } from '../../../api/tipos';
import { InsigniaPrestamo, InsigniaRol } from '../../../components/Estados';
import { Alerta, Boton, Insignia, Tabla, Tarjeta, type Columna } from '../../../components/ui';
import { fecha, fechaHora, iniciales, plural } from '../../../utils/formato';
import { calcularCupo } from './cupo';
import estilos from './Mostrador.module.css';

interface Props {
  lector: Usuario;
  situacion: MisPrestamos | null;
  errorSituacion: string | null;
  alDevolver: (p: PrestamoItem) => void;
  alEntregar: (p: PrestamoItem) => void;
}

export default function FichaLector({ lector, situacion, errorSituacion, alDevolver, alEntregar }: Props) {
  const activos = situacion?.prestamos.filter((p) => p.estado === 'ACTIVO') ?? [];
  const porRecoger = situacion?.prestamos.filter((p) => p.estado === 'SOLICITADO') ?? [];
  const cupo = situacion ? calcularCupo(lector, situacion) : null;

  const columnasPrestamos: Columna<PrestamoItem>[] = [
    { clave: 'numero', titulo: 'N.º', celda: (p) => p.preCodigo },
    { clave: 'libro', titulo: 'Libro', celda: (p) => p.titulo, principal: true },
    { clave: 'prestado', titulo: 'Prestado', celda: (p) => (p.fechaPrestamo ? fecha(p.fechaPrestamo) : '—') },
    { clave: 'vence', titulo: 'Vence', celda: (p) => (p.fechaVencimiento ? fecha(p.fechaVencimiento) : '—') },
    { clave: 'estado', titulo: 'Estado', celda: (p) => <InsigniaPrestamo prestamo={p} /> },
    {
      clave: 'accion',
      titulo: 'Acción',
      alinear: 'derecha',
      celda: (p) => (
        <Boton tamano="sm" variante="secundario" icono={<Undo2 aria-hidden="true" />} onClick={() => alDevolver(p)} aria-label={`Devolver ${p.titulo}`}>
          Devolver
        </Boton>
      ),
    },
  ];

  const columnasPorRecoger: Columna<PrestamoItem>[] = [
    { clave: 'codigo', titulo: 'Código', celda: (p) => <span className={estilos.codigo}>{p.codigoRecojo}</span>, principal: true },
    { clave: 'libro', titulo: 'Libro', celda: (p) => p.titulo },
    { clave: 'limite', titulo: 'Recoger hasta', celda: (p) => (p.fechaLimiteRecojo ? fechaHora(p.fechaLimiteRecojo) : '—') },
    {
      clave: 'accion',
      titulo: 'Acción',
      alinear: 'derecha',
      celda: (p) => (
        <Boton tamano="sm" icono={<PackageCheck aria-hidden="true" />} onClick={() => alEntregar(p)} aria-label={`Entregar ${p.titulo} (${p.codigoRecojo})`}>
          Entregar
        </Boton>
      ),
    },
  ];

  return (
    <Tarjeta className={estilos.ficha}>
      <div className={estilos.identidad}>
        <span className={estilos.avatar} aria-hidden="true">{iniciales(`${lector.nombres} ${lector.apellidos}`)}</span>
        <div className={estilos.identidadTexto}>
          <h2 className={estilos.nombre}>{lector.nombres} {lector.apellidos}</h2>
          <div className={estilos.insignias}>
            <InsigniaRol rol={lector.tipo} />
            {lector.estado ? <Insignia tono="verde">Activo</Insignia> : <Insignia tono="rojo">Inactivo</Insignia>}
          </div>
          <dl className={estilos.datos}>
            <dt>Código</dt>
            <dd className={estilos.codigo}>{lector.codigoUniversitario}</dd>
            {/* RN10: el DNI en pantalla para comparar con el documento que presenta el lector */}
            <dt>DNI</dt>
            <dd className={estilos.codigo}>{lector.dni}</dd>
            <dt>Correo</dt>
            <dd>{lector.correo}</dd>
          </dl>
        </div>
        {cupo && (
          <div className={`${estilos.cupo} ${estilos[`cupo_${cupo.tono}`]}`} aria-label={`Préstamos: ${cupo.titulo}. ${cupo.detalle}`}>
            <span className={estilos.cupoTitulo}>{cupo.titulo}</span>
            <span className={estilos.cupoDetalle}>{cupo.detalle}</span>
          </div>
        )}
      </div>

      {!lector.estado && (
        <Alerta tipo="error" titulo="Cuenta inactiva">El lector está desactivado y no puede recibir préstamos.</Alerta>
      )}
      {errorSituacion && <Alerta tipo="error" titulo="No se pudo cargar su situación">{errorSituacion}</Alerta>}

      {situacion && (
        <>
          {situacion.habilitadoDesde && (
            <Alerta tipo="aviso" titulo="Sanción activa">
              Habilitado desde el {fecha(situacion.habilitadoDesde)}. Hasta entonces no se le pueden entregar libros.
            </Alerta>
          )}
          {situacion.prestamosVencidos > 0 && (
            <Alerta tipo="error" titulo={`${plural(situacion.prestamosVencidos, 'préstamo vencido', 'préstamos vencidos')}`}>
              Debe devolverlos antes de recibir otro libro.
            </Alerta>
          )}

          <section className={estilos.bloque} aria-labelledby="titulo-prestamos">
            <h3 id="titulo-prestamos" className={estilos.subtitulo}>
              <BookMarked aria-hidden="true" /> Préstamos activos ({activos.length})
            </h3>
            {activos.length > 0 ? (
              <Tabla descripcion="Préstamos activos del lector" columnas={columnasPrestamos} filas={activos} claveFila={(p) => p.preCodigo} />
            ) : (
              <p className="texto-secundario">No tiene préstamos activos.</p>
            )}
          </section>

          <section className={estilos.bloque} aria-labelledby="titulo-por-recoger">
            <h3 id="titulo-por-recoger" className={estilos.subtitulo}>
              <Clock aria-hidden="true" /> Por recoger ({porRecoger.length})
            </h3>
            {porRecoger.length > 0 ? (
              <Tabla descripcion="Libros que el lector solicitó y aún no recoge" columnas={columnasPorRecoger} filas={porRecoger} claveFila={(p) => p.preCodigo} />
            ) : (
              <p className="texto-secundario">No tiene libros por recoger. Los préstamos nuevos los solicita el lector desde el portal.</p>
            )}
          </section>
        </>
      )}
    </Tarjeta>
  );
}
