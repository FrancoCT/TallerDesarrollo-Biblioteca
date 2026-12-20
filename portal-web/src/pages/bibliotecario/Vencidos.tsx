import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ConciergeBell, PartyPopper, RotateCcw } from 'lucide-react';
import { mensajeDe } from '../../api/cliente';
import { listarVencidos, obtenerUsuario } from '../../api/servicios';
import type { Vencido } from '../../api/tipos';
import { Alerta, Boton, Cargando, EstadoVacio, Insignia, Tabla, type Columna } from '../../components/ui';
import { fecha, plural } from '../../utils/formato';
import { useCarga } from '../../utils/useCarga';
import estilos from './Gestion.module.css';

export default function Vencidos() {
  const navegar = useNavigate();
  const { datos, error, cargando, recargar } = useCarga(listarVencidos, []);
  const [abriendo, setAbriendo] = useState<number | null>(null);
  const [errorAtender, setErrorAtender] = useState<string | null>(null);

  // De mayor a menor retraso
  const filas = [...(datos ?? [])].sort((a, b) => b.diasAtraso - a.diasAtraso);

  // VencidoResponse no trae el código universitario: se obtiene con GET /api/usuarios/{id} (ver Pendientes del backend)
  async function atender(v: Vencido) {
    setAbriendo(v.preCodigo);
    setErrorAtender(null);
    try {
      const u = await obtenerUsuario(v.usuCodigo);
      navegar(`/mostrador?codigo=${u.codigoUniversitario}`);
    } catch (e) {
      setErrorAtender(mensajeDe(e));
      setAbriendo(null);
    }
  }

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
        <Boton tamano="sm" variante="secundario" icono={<ConciergeBell aria-hidden="true" />} cargando={abriendo === v.preCodigo} onClick={() => atender(v)}>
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

      {errorAtender && <Alerta tipo="error" alCerrar={() => setErrorAtender(null)}>{errorAtender}</Alerta>}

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
