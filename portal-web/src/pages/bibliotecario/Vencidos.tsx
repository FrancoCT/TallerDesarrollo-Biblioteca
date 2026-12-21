import { useNavigate } from 'react-router-dom';
import { ConciergeBell, PartyPopper, RotateCcw } from 'lucide-react';
import { listarVencidos } from '../../api/servicios';
import type { Vencido } from '../../api/tipos';
import { Alerta, Boton, Cargando, EstadoVacio, Insignia, Tabla, type Columna } from '../../components/ui';
import { fecha, plural } from '../../utils/formato';
import { useCarga } from '../../utils/useCarga';
import estilos from './Gestion.module.css';

export default function Vencidos() {
  const navegar = useNavigate();
  const { datos, error, cargando, recargar } = useCarga(listarVencidos, []);

  // De mayor a menor retraso
  const filas = [...(datos ?? [])].sort((a, b) => b.diasAtraso - a.diasAtraso);

  // El código universitario viene en la misma respuesta (copia local de ms-prestamos): no se consulta ms-usuarios
  const atender = (v: Vencido) => navegar(`/mostrador?codigo=${v.codigoUniversitario}`);

  const columnas: Columna<Vencido>[] = [
    {
      clave: 'lector',
      titulo: 'Lector',
      principal: true,
      celda: (v) => (
        <span className={estilos.libroTexto}>
          {v.lector}
          <span className={estilos.secundario}>{v.correo}</span>
        </span>
      ),
    },
    { clave: 'libro', titulo: 'Libro', celda: (v) => v.titulo },
    { clave: 'vencimiento', titulo: 'Vencimiento', celda: (v) => fecha(v.fechaVencimiento) },
    { clave: 'retraso', titulo: 'Días de retraso', celda: (v) => <Insignia tono="rojo">{plural(v.diasAtraso, 'día', 'días')}</Insignia> },
    {
      clave: 'accion',
      titulo: 'Acción',
      alinear: 'derecha',
      celda: (v) => (
        <Boton tamano="sm" variante="secundario" icono={<ConciergeBell aria-hidden="true" />} disabled={!v.codigoUniversitario} onClick={() => atender(v)}>
          Atender
        </Boton>
      ),
    },
  ];

  return (
    <div className={estilos.pagina}>
      <p className={estilos.introduccion}>
        Préstamos activos cuya fecha de vencimiento ya pasó, del más atrasado al más reciente. "Atender" abre el mostrador con el lector cargado.
      </p>

      {cargando && !datos && <Cargando tipo="filas" cantidad={3} etiqueta="Cargando préstamos vencidos…" />}
      {error && (
        <Alerta tipo="error" titulo="No pudimos cargar los vencidos" accion={<Boton tamano="sm" variante="secundario" icono={<RotateCcw aria-hidden="true" />} onClick={recargar}>Reintentar</Boton>}>
          {error}
        </Alerta>
      )}

      {datos && filas.length === 0 && (
        <EstadoVacio icono={<PartyPopper />} titulo="¡Todo al día!" mensaje="No existen préstamos vencidos. Todos los lectores devolvieron a tiempo." />
      )}
      {datos && filas.length > 0 && (
        <>
          <p className={estilos.nota}>{plural(filas.length, 'préstamo vencido', 'préstamos vencidos')}</p>
          <Tabla descripcion="Préstamos vencidos" columnas={columnas} filas={filas} claveFila={(v) => v.preCodigo} />
        </>
      )}
    </div>
  );
}
