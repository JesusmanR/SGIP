import { useState } from 'react'
import Aviso from '../../componentes/comun/Aviso.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import TablaOTarjetas from '../../componentes/comun/TablaOTarjetas.jsx'
import { useDatos } from '../../hooks/useDatos.js'
import { api } from '../../servicios/api.js'
import { fechaDia } from '../../servicios/fechas.js'
import { NUMERO, PESOS } from '../../servicios/formato.js'
import '../../estilos/informes.css'

/** Filas por página: es el tamaño por omisión del servidor (máximo 200). */
export const TAMANO = 50

const MESES_LARGOS = [
  'enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio',
  'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre',
]

/** Un importe en pesos, o «—» si no hay (un precio sin regla no es cero). */
export const pesos = (valor) => (valor === null || valor === undefined ? '—' : PESOS.format(Number(valor)))

export const unidades = (valor) => NUMERO.format(Number(valor))

/**
 * El período dicho como en «No hubo ventas entre {el 1 y el 26 de noviembre}.»:
 * un mismo mes se nombra una vez, y dos años distintos llevan el año.
 */
export function entreFechas({ desde, hasta }) {
  const [da, dm, dd] = desde.split('-').map(Number)
  const [ha, hm, hd] = hasta.split('-').map(Number)
  const final = `el ${hd} de ${MESES_LARGOS[hm - 1]}`
  if (da === ha && dm === hm) return `el ${dd} y ${final}`
  if (da === ha) return `el ${dd} de ${MESES_LARGOS[dm - 1]} y ${final}`
  return `el ${dd} de ${MESES_LARGOS[dm - 1]} de ${da} y ${final} de ${ha}`
}

/** Pide el informe con los filtros y la página de la URL; cambiar cualquiera vuelve a pedir. */
export function useInforme(nombre, filtros, pagina = 0) {
  const consulta = { ...filtros, pagina, tamano: TAMANO }
  return useDatos(() => api.informe(nombre, consulta), [nombre, JSON.stringify(consulta)])
}

/** Las categorías para el filtro; si no cargan, el filtro queda en «Todas». */
function useCategorias() {
  const { datos } = useDatos(() => api.categorias(), [])
  return datos ?? []
}

/**
 * La fila de filtros y la descarga. Un 400 del servidor se muestra aquí, junto a los filtros que lo
 * causaron, con el texto del servidor tal cual (React lo escapa).
 */
export function BarraDeFiltros({ informe, filtrosDeDescarga, error, children }) {
  const [bajando, setBajando] = useState(false)
  const [falla, setFalla] = useState(null)

  async function descargar() {
    if (bajando) return
    setBajando(true)
    setFalla(null)
    try {
      await api.descargarInforme(informe, filtrosDeDescarga)
    } catch (e) {
      setFalla(e?.message || 'No se pudo descargar el informe.')
    } finally {
      setBajando(false)
    }
  }

  return (
    <div className="informes-barra">
      <div className="informes-barra-fila">
        <div className="filtros" role="group" aria-label="Filtros del informe">{children}</div>
        <button type="button" className="boton secundario" disabled={bajando} aria-busy={bajando || undefined}
                onClick={descargar}>
          {bajando ? 'Descargando…' : 'Descargar en Excel'}
        </button>
      </div>
      {error?.estado === 400 && <Aviso tipo="peligro">{error.message}</Aviso>}
      {falla && <Aviso tipo="peligro">{falla}</Aviso>}
    </div>
  )
}

/** Quién pinta qué mientras llega el informe: permiso, error (salvo el 400, que va con los filtros), carga o datos. */
export function Resultado({ consulta, children }) {
  const { datos, error, sinPermiso, recargar } = consulta
  if (sinPermiso) return <EstadoSinPermiso />
  if (error?.estado === 400) return null
  if (error) return <EstadoError error={error} alReintentar={recargar} />
  if (!datos) return <EstadoCarga mensaje="Cargando el informe…" />
  return children(datos)
}

export function Cifras({ etiqueta, items }) {
  return (
    <section className="tarjetas-cifra informes-cifras" aria-label={etiqueta}>
      {items.map((c) => (
        <article key={c.rotulo} className="tarjeta cifra">
          <span className="cifra-rotulo">{c.rotulo}</span>
          <span className="cifra-valor">{c.valor}</span>
          {c.pie && <span className="cifra-pie">{c.pie}</span>}
        </article>
      ))}
    </section>
  )
}

/** Una frase de apoyo bajo las cifras: no es un aviso ni cambia mientras se mira. */
export function Nota({ children }) {
  return <p className="leyenda informes-nota">{children}</p>
}

/** El período que usó el servidor, para que se vea aunque los filtros estén en blanco. */
export function PeriodoUsado({ periodo }) {
  return (
    <p className="informes-periodo">
      Período: del {fechaDia(periodo.desde)} al {fechaDia(periodo.hasta)}
    </p>
  )
}

/**
 * La tabla con su contador y los botones Anterior / Siguiente. `pagina` empieza en 0, como el servidor.
 * El contador es el único texto que se anuncia al cambiar de página; la tabla no.
 */
export function TablaPaginada({ etiqueta, columnas, datos, pagina, alCambiarPagina }) {
  const { filas, totalFilas } = datos
  if (filas.length === 0 && totalFilas > 0) {
    return (
      <EstadoVacio
        titulo="Esta página no tiene filas"
        detalle="Los filtros cambiaron y ya no hay tantas páginas."
        accion={<button type="button" className="boton secundario" onClick={() => alCambiarPagina(0)}>Ir a la primera página</button>}
      />
    )
  }
  const primera = pagina * TAMANO + 1
  const ultima = pagina * TAMANO + filas.length
  return (
    <>
      <TablaOTarjetas etiqueta={etiqueta} columnas={columnas} filas={filas.map((f, i) => ({ ...f, indice: i }))}
                      claveFila={(f) => f.indice} />
      <nav className="informes-paginacion" aria-label={`Páginas de ${etiqueta.toLowerCase()}`}>
        <p role="status">Mostrando {NUMERO.format(primera)}–{NUMERO.format(ultima)} de {NUMERO.format(totalFilas)}</p>
        {totalFilas > TAMANO && (
          <div className="informes-paginacion-botones">
            <button type="button" className="boton secundario" disabled={pagina === 0}
                    onClick={() => alCambiarPagina(pagina - 1)}>Anterior</button>
            <button type="button" className="boton secundario" disabled={ultima >= totalFilas}
                    onClick={() => alCambiarPagina(pagina + 1)}>Siguiente</button>
          </div>
        )}
      </nav>
    </>
  )
}

/** Un día del calendario; vacío deja que el servidor use el de por omisión. */
export function FiltroFecha({ id, etiqueta, valor, alCambiar }) {
  return (
    <div className="campo">
      <label htmlFor={`informe-${id}`}><span>{etiqueta}</span></label>
      <input id={`informe-${id}`} type="date" value={valor ?? ''} onChange={(e) => alCambiar({ [id]: e.target.value })} />
    </div>
  )
}

/** El filtro de categoría, común al inventario y a los sin movimiento. */
export function FiltroCategoria({ valor, alCambiar }) {
  const categorias = useCategorias()
  return (
    <div className="campo">
      <label htmlFor="informe-categoria"><span>Categoría</span></label>
      <select id="informe-categoria" value={valor ?? ''} onChange={(e) => alCambiar({ categoriaId: e.target.value })}>
        <option value="">Todas</option>
        {categorias.map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
      </select>
    </div>
  )
}
