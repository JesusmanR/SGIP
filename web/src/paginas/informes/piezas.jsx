import { useEffect, useRef, useState } from 'react'
import Aviso from '../../componentes/comun/Aviso.jsx'
import BarraFiltros from '../../componentes/comun/BarraFiltros.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import ResumenCifras from '../../componentes/comun/ResumenCifras.jsx'
import TablaOTarjetas from '../../componentes/comun/TablaOTarjetas.jsx'
import { useDatos } from '../../hooks/useDatos.js'
import { api, ErrorApi } from '../../servicios/api.js'
import { fechaDia } from '../../servicios/fechas.js'
import { NUMERO, PESOS } from '../../servicios/formato.js'
import '../../estilos/informes.css'

/** Filas por página: es el tamaño por omisión del servidor (máximo 200). */
// Piezas compartidas por los cuatro informes: hook de consulta, barra con descarga Excel, tabla paginada y filtros.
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

/**
 * Pide el informe con los filtros y la página de la URL; cambiar cualquiera vuelve a pedir.
 *
 * Mientras llega lo nuevo se conserva lo anterior (`actualizando`), para que la tabla y los botones de
 * página no se desmonten y el foco no caiga al `body`. `paginaMostrada` es la página de lo que se ve,
 * que puede ir un paso detrás de la URL. Un error borra lo anterior: no se enseña una tabla de otra consulta.
 */
// Mantiene la última respuesta buena visible mientras llega la siguiente (sin parpadeo), salvo que haya error.
export function useInforme(nombre, filtros, pagina = 0) {
  const consulta = { ...filtros, pagina, tamano: TAMANO }
  const respuesta = useDatos(() => api.informe(nombre, consulta), [nombre, JSON.stringify(consulta)])
  const ultimo = useRef(null)
  if (respuesta.error) ultimo.current = null
  else if (respuesta.datos) ultimo.current = { datos: respuesta.datos, pagina }
  const visto = respuesta.error ? null : ultimo.current
  return {
    ...respuesta,
    datos: visto?.datos ?? null,
    paginaMostrada: visto?.pagina ?? pagina,
    actualizando: respuesta.cargando && visto !== null,
  }
}

/**
 * La fila de filtros y la descarga. Un 400 del servidor se muestra aquí, junto a los filtros que lo
 * causaron, con el texto del servidor tal cual (React lo escapa).
 */
export function BarraDeFiltros({ informe, filtrosDeDescarga, error, children }) {
  const [bajando, setBajando] = useState(false)
  const [falla, setFalla] = useState(null)
  const clave = JSON.stringify(filtrosDeDescarga)

  // Un fallo de descarga es de los filtros con que se pidió: al cambiarlos ya no vale.
  useEffect(() => { setFalla(null) }, [clave])

  /** Descarga el informe completo en .xlsx con los filtros de la pantalla (sin paginar); evita doble clic. */
  async function descargar() {
    if (bajando) return
    setBajando(true)
    setFalla(null)
    try {
      await api.descargarInforme(informe, filtrosDeDescarga)
    } catch (e) {
      // Un fallo de red trae el texto del navegador («Failed to fetch»): solo se muestra lo que dice el servidor.
      setFalla(e instanceof ErrorApi && e.message ? e.message : 'No se pudo descargar el informe.')
    } finally {
      setBajando(false)
    }
  }

  return (
    <div className="informes-barra">
      <div className="informes-barra-fila">
        <BarraFiltros role="group" aria-label="Filtros del informe">{children}</BarraFiltros>
        <button type="button" className="boton secundario" disabled={bajando} aria-busy={bajando || undefined}
                onClick={descargar}>
          {bajando ? 'Descargando…' : 'Descargar en Excel'}
        </button>
      </div>
      {error?.estado === 400 && <Aviso tipo="peligro">{error.message}</Aviso>}
      {falla && !(error?.estado === 400 && error.message === falla) && <Aviso tipo="peligro">{falla}</Aviso>}
    </div>
  )
}

/** Quién pinta qué mientras llega el informe: permiso, error (salvo el 400, que va con los filtros), carga o datos. */
/** Decide qué mostrar de la consulta: sin permiso, error de filtro (400, lo muestran los campos), error, cargando o el contenido. */
export function Resultado({ consulta, children }) {
  const { datos, error, sinPermiso, recargar, actualizando } = consulta
  if (sinPermiso) return <EstadoSinPermiso />
  if (error?.estado === 400) return null
  if (error) return <EstadoError error={error} alReintentar={recargar} />
  if (!datos) return <EstadoCarga mensaje="Cargando el informe…" />
  return (
    <div className={actualizando ? 'informes-actualizando' : undefined} aria-busy={actualizando || undefined}>
      {children(datos)}
    </div>
  )
}

export function Cifras({ etiqueta, items }) {
  return <ResumenCifras etiqueta={etiqueta} cifras={items} className="informes-cifras" />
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

const AAAA_MM_DD = /^\d{4}-\d{2}-\d{2}$/

/** Un día real del calendario, con año de cuatro cifras desde 1900: lo que aún se está tecleando no cuenta. */
/** Si el texto es una fecha AAAA-MM-DD real (rechaza el 31 de febrero, por ejemplo). */
export function fechaCompleta(valor) {
  if (!AAAA_MM_DD.test(valor ?? '')) return false
  const [a, m, d] = valor.split('-').map(Number)
  const f = new Date(Date.UTC(a, m - 1, d))
  return a >= 1900 && f.getUTCFullYear() === a && f.getUTCMonth() === m - 1 && f.getUTCDate() === d
}

/**
 * Un día del calendario; vacío deja que el servidor use el de por omisión.
 * Se aplica cuando la fecha está completa, o al salir del campo (también para vaciarla): un campo de fecha
 * pasa por valores sueltos mientras se teclea el año, y cada uno sería una consulta.
 */
export function FiltroFecha({ id, etiqueta, valor, alCambiar }) {
  const [texto, setTexto] = useState(valor ?? '')
  // La URL manda: si cambia desde fuera (otra pestaña, una corrección), el campo la sigue.
  useEffect(() => { setTexto(valor ?? '') }, [valor])

  const aplicar = (nuevo) => { if (nuevo !== (valor ?? '')) alCambiar({ [id]: nuevo }) }
  return (
    <div className="campo">
      <label htmlFor={`informe-${id}`}><span>{etiqueta}</span></label>
      <input id={`informe-${id}`} type="date" value={texto}
             onChange={(e) => { setTexto(e.target.value); if (fechaCompleta(e.target.value)) aplicar(e.target.value) }}
             onBlur={() => { if (texto === '' || fechaCompleta(texto)) aplicar(texto) }} />
    </div>
  )
}

/** El filtro de categoría, común al inventario y a los sin movimiento; las categorías las trae el padre una vez. */
export function FiltroCategoria({ categorias, valor, alCambiar }) {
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
