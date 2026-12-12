import { useEffect } from 'react'
import { useSearchParams } from 'react-router'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import Pestanas from '../../componentes/comun/Pestanas.jsx'
import { useDatos } from '../../hooks/useDatos.js'
import { api } from '../../servicios/api.js'
import { esAdministrador } from '../../servicios/sesion.js'
import InformeInventario from './InformeInventario.jsx'
import InformePendientes from './InformePendientes.jsx'
import InformeSinMovimiento from './InformeSinMovimiento.jsx'
import InformeVentas from './InformeVentas.jsx'
import { fechaCompleta } from './piezas.jsx'
import '../../estilos/informes.css'

/** Cada informe: su pestaña, su componente y los filtros que viajan en la URL (y al servidor). */
// Los cuatro informes: cada uno con su pestaña, componente y los filtros que admite (de la URL).
const INFORMES = [
  { id: 'inventario-valorizado', titulo: 'Inventario valorizado', Componente: InformeInventario, filtros: ['categoriaId', 'q'] },
  { id: 'sin-movimiento', titulo: 'Sin movimiento', Componente: InformeSinMovimiento, filtros: ['desde', 'hasta', 'categoriaId'] },
  { id: 'ventas-netas', titulo: 'Ventas netas', Componente: InformeVentas, filtros: ['desde', 'hasta', 'agrupar'] },
  { id: 'pendientes-reposicion', titulo: 'Pendientes de reposición', Componente: InformePendientes, filtros: ['estado'] },
]
const PESTANAS = INFORMES.map(({ id, titulo }) => ({ id, titulo }))

/** Qué valores acepta cada filtro. Lo demás que traiga la URL se descarta: nunca se envía ni se muestra. */
// Validación de cada filtro leído de la URL: un valor inválido se descarta en lugar de mandarse al servidor.
const VALIDOS = {
  desde: fechaCompleta,
  hasta: fechaCompleta,
  agrupar: (v) => v === 'producto' || v === 'vendedor',
  estado: (v) => v === 'PENDIENTE' || v === 'LLEGO',
  q: (v) => v.length <= 100,
}

/**
 * Informes (RF-57, RF-58, RF-59, RF-69): una pestaña por informe. La pestaña, los filtros y la página
 * viven en la URL (`?informe=…&desde=…&pagina=…`), así que recargar o compartir el enlace deja la misma vista.
 * Lo que la URL traiga mal escrito se descarta y la URL se corrige. Solo el administrador; el servidor
 * responde 403 a quien no lo es.
 */
export default function Informes() {
  if (!esAdministrador()) {
    return (
      <div className="contenido seccion-informes">
        <EncabezadoPagina titulo="Informes" />
        <EstadoSinPermiso />
      </div>
    )
  }
  return <InformesDelAdministrador />
}

/** El estado vive en la URL (informe, filtros y página): se puede recargar o compartir el enlace. */
function InformesDelAdministrador() {
  const [params, setParams] = useSearchParams()
  // Las categorías se piden una vez aquí: las usan dos pestañas y sirven para validar ?categoriaId=.
  const categoriasPedidas = useDatos(() => api.categorias(), [])
  const categorias = categoriasPedidas.datos ?? []

  // 1. Informe elegido (el primero por omisión); 2. se toman de la URL solo los filtros válidos de ese informe;
  // 3. la URL se «normaliza» (se reemplaza por su versión limpia) si traía basura.
  const informe = INFORMES.find((i) => i.id === params.get('informe')) ?? INFORMES[0]
  const categoriaPedida = informe.filtros.includes('categoriaId') && params.has('categoriaId')
  // Hasta saber qué categorías existen no se puede decir si la de la URL vale; sin lista (falló), se acepta un número.
  const esperandoCategorias = categoriaPedida && categoriasPedidas.cargando

  const filtros = {}
  for (const nombre of informe.filtros) {
    const valor = params.get(nombre)
    if (!valor) continue
    const bueno = nombre === 'categoriaId'
      ? /^\d+$/.test(valor) && (Boolean(categoriasPedidas.error) || categorias.some((c) => String(c.id) === valor))
      : VALIDOS[nombre](valor)
    if (bueno) filtros[nombre] = valor
  }
  const textoPagina = params.get('pagina') ?? '0'
  const pagina = /^\d+$/.test(textoPagina) ? Number(textoPagina) : 0

  // La URL canónica de esta vista; si lo que hay escrito difiere, se corrige sin llenar el historial.
  const canonica = { informe: informe.id, ...filtros, ...(pagina > 0 ? { pagina: String(pagina) } : {}) }
  const sucia = ['informe', ...informe.filtros, 'pagina'].some((k) => params.has(k) && params.get(k) !== (canonica[k] ?? null))
  useEffect(() => {
    if (sucia && !esperandoCategorias) setParams(canonica, { replace: true })
  }, [sucia, esperandoCategorias, JSON.stringify(canonica)])

  // Cambiar informe, filtros o página = escribir la URL; la pantalla reacciona a ella.
  const escribir = (siguientes, opciones) => {
    setParams(Object.fromEntries(Object.entries({ informe: informe.id, ...siguientes }).filter(([, v]) => v)), opciones)
  }

  // Cambiar de pestaña deja atrás los filtros de la anterior: no significan lo mismo en otra.
  const irAInforme = (id) => setParams({ informe: id })
  // Un filtro nuevo vuelve a la primera página; reemplaza la entrada del historial para no llenarlo por cada cambio.
  const cambiarFiltros = (cambios) => escribir({ ...filtros, ...cambios }, { replace: true })
  const irAPagina = (n) => escribir({ ...filtros, pagina: n > 0 ? String(n) : undefined })

  const { Componente } = informe
  return (
    <div className="contenido seccion-informes">
      <EncabezadoPagina
        titulo="Informes"
        subtitulo="Lo que hay en bodega, lo que se vende y lo que falta por reponer, con descarga en Excel."
      />
      <Pestanas etiqueta="Informes" pestanas={PESTANAS} activa={informe.id} alCambiar={irAInforme}>
        {esperandoCategorias
          ? <EstadoCarga mensaje="Cargando el informe…" />
          : (
            <Componente key={informe.id} filtros={filtros} pagina={pagina} categorias={categorias}
                        alCambiar={cambiarFiltros} alCambiarPagina={irAPagina} />
          )}
      </Pestanas>
    </div>
  )
}
