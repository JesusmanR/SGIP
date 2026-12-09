import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import BarraFiltros from '../../componentes/comun/BarraFiltros.jsx'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import Paginacion from '../../componentes/comun/Paginacion.jsx'
import TablaOTarjetas from '../../componentes/comun/TablaOTarjetas.jsx'
import { useDatos } from '../../hooks/useDatos.js'
import { api } from '../../servicios/api.js'
import { fechaDia } from '../../servicios/fechas.js'
import { PESOS } from '../../servicios/formato.js'
import '../../estilos/caja.css'
import '../../estilos/cotizaciones.css'
import EstadoCotizacion, { ESTADOS_DE_COTIZACION } from './EstadoCotizacion.jsx'

const columnas = [
  {
    clave: 'numero', titulo: 'Número', principal: true,
    render: (c) => <Link to={`/cotizaciones/${c.id}`}>{c.numero}</Link>,
  },
  { clave: 'fecha', titulo: 'Fecha', render: (c) => fechaDia(c.fechaEmision) },
  { clave: 'cliente', titulo: 'Cliente', render: (c) => c.clienteNombre },
  { clave: 'total', titulo: 'Total', numerica: true, render: (c) => PESOS.format(c.total) },
  { clave: 'vence', titulo: 'Vence', render: (c) => fechaDia(c.fechaVencimiento) },
  { clave: 'estado', titulo: 'Estado', render: (c) => <EstadoCotizacion estado={c.estado} /> },
]

/**
 * Las cotizaciones de la empresa, la más reciente primero. El estado, el texto y la página viven en la
 * URL: recargar o compartir el enlace deja la misma lista.
 */
/** Lista paginada de cotizaciones; el estado, la búsqueda y la página viven en la URL (se puede compartir o recargar). */
export default function ListaCotizaciones() {
  // Los filtros se leen de la URL: ?estado=&q=&pagina=
  const [params, setParams] = useSearchParams()
  const estado = params.get('estado') ?? ''
  const q = params.get('q') ?? ''
  const pagina = Math.max(0, Number.parseInt(params.get('pagina') ?? '0', 10) || 0)
  const [texto, setTexto] = useState(q)
  useEffect(() => setTexto(q), [q])

  // Cualquier cambio en la URL vuelve a pedir la página al servidor.
  const lista = useDatos(() => api.cotizaciones({ estado, q, pagina }), [estado, q, pagina])

  // Una página que ya no existe (un enlace viejo, o se borraron filas) no es «no hay cotizaciones»:
  // se vuelve a la primera, sin dejar la página rota en el historial.
  const fueraDeRango = Boolean(lista.datos) && lista.datos.elementos.length === 0 && lista.datos.total > 0 && pagina > 0
  useEffect(() => {
    if (!fueraDeRango) return
    const siguiente = new URLSearchParams(params)
    siguiente.delete('pagina')
    setParams(siguiente, { replace: true })
  }, [fueraDeRango])

  /** Cambia parámetros de la URL; lo vacío se quita. Salvo que se pida lo contrario, vuelve a la primera página. */
  /** Actualiza la URL con los nuevos filtros (los vacíos se quitan) y, salvo que se pida lo contrario, vuelve a la primera página. */
  function cambiar(cambios, { conservarPagina = false } = {}) {
    const siguiente = new URLSearchParams(params)
    for (const [clave, valor] of Object.entries(cambios)) {
      if (valor === '' || valor === null || valor === 0) siguiente.delete(clave)
      else siguiente.set(clave, String(valor))
    }
    if (!conservarPagina) siguiente.delete('pagina')
    setParams(siguiente)
  }

  const buscar = (evento) => {
    evento.preventDefault()
    cambiar({ q: texto.trim() })
  }

  const datos = lista.datos
  const filtrando = Boolean(estado || q)
  const sinNinguna = !lista.cargando && !lista.error && datos?.elementos.length === 0 && !filtrando

  // Qué mostrar: cargando, sin permiso, error, vacío (con o sin filtro) o la tabla con su paginación.
  let cuerpo
  if (lista.cargando || fueraDeRango) cuerpo = <EstadoCarga mensaje="Cargando cotizaciones…" />
  else if (lista.sinPermiso) cuerpo = <EstadoSinPermiso />
  else if (lista.error) cuerpo = <EstadoError error={lista.error} alReintentar={lista.recargar} />
  else if (datos.elementos.length === 0) {
    cuerpo = filtrando
      ? (
        <div role="status">
          <EstadoVacio titulo="Ninguna cotización coincide con lo que buscas." detalle="Prueba con otro estado o con otro número o nombre." />
        </div>
      )
      : (
        <div role="status">
          <EstadoVacio
            titulo="Todavía no hay cotizaciones."
            detalle="Crea la primera y descárgala en PDF para enviársela al cliente."
            accion={<Link to="/cotizaciones/nueva" className="boton">Nueva cotización</Link>}
          />
        </div>
      )
  } else {
    cuerpo = (
      <>
        <TablaOTarjetas etiqueta="Cotizaciones" columnas={columnas} filas={datos.elementos} claveFila={(c) => c.id} />
        <Paginacion
          etiqueta="Páginas de cotizaciones" pagina={datos.pagina} total={datos.total} tamano={datos.tamano}
          singular="cotización" plural="cotizaciones"
          alCambiar={(pagina) => cambiar({ pagina }, { conservarPagina: true })}
        />
      </>
    )
  }

  return (
    <div className="contenido seccion-caja seccion-cotizaciones">
      <EncabezadoPagina
        titulo="Cotizaciones"
        subtitulo="Precios congelados por unos días: el cliente los recibe en PDF y la caja los cobra tal cual."
        acciones={sinNinguna ? null : <Link to="/cotizaciones/nueva" className="boton">Nueva cotización</Link>}
      />

      <BarraFiltros as="form" busqueda onSubmit={buscar}>
        <label className="campo">
          <span>Buscar número o cliente</span>
          <input
            type="search" value={texto} onChange={(e) => setTexto(e.target.value)}
            placeholder="COT-12, nombre o documento" maxLength={80} autoComplete="off"
          />
        </label>
        <label className="campo">
          <span>Estado</span>
          <select value={estado} onChange={(e) => cambiar({ estado: e.target.value })}>
            <option value="">Todas</option>
            {ESTADOS_DE_COTIZACION.map(([valor, rotulo]) => <option key={valor} value={valor}>{rotulo}</option>)}
          </select>
        </label>
        <button type="submit" className="boton">Buscar</button>
      </BarraFiltros>

      {cuerpo}
    </div>
  )
}
