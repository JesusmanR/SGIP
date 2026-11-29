import { useSearchParams } from 'react-router-dom'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import { esAdministrador } from '../../servicios/sesion.js'
import Pestanas from '../caja/Pestanas.jsx'
import InformeInventario from './InformeInventario.jsx'
import InformePendientes from './InformePendientes.jsx'
import InformeSinMovimiento from './InformeSinMovimiento.jsx'
import InformeVentas from './InformeVentas.jsx'

/** Cada informe: su pestaña, su componente y los filtros que viajan en la URL (y al servidor). */
const INFORMES = [
  { id: 'inventario-valorizado', titulo: 'Inventario valorizado', Componente: InformeInventario, filtros: ['categoriaId', 'q'] },
  { id: 'sin-movimiento', titulo: 'Sin movimiento', Componente: InformeSinMovimiento, filtros: ['desde', 'hasta', 'categoriaId'] },
  { id: 'ventas-netas', titulo: 'Ventas netas', Componente: InformeVentas, filtros: ['desde', 'hasta', 'agrupar'] },
  { id: 'pendientes-reposicion', titulo: 'Pendientes de reposición', Componente: InformePendientes, filtros: ['estado'] },
]
const PESTANAS = INFORMES.map(({ id, titulo }) => ({ id, titulo }))

/**
 * Informes (RF-57, RF-58, RF-59, RF-69): una pestaña por informe. La pestaña, los filtros y la página
 * viven en la URL (`?informe=…&desde=…&pagina=…`), así que recargar o compartir el enlace deja la misma vista.
 * Solo el administrador; el servidor responde 403 a quien no lo es.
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

function InformesDelAdministrador() {
  const [params, setParams] = useSearchParams()
  const informe = INFORMES.find((i) => i.id === params.get('informe')) ?? INFORMES[0]
  const filtros = Object.fromEntries(
    informe.filtros.map((nombre) => [nombre, params.get(nombre)]).filter(([, valor]) => valor),
  )
  const pagina = Math.max(0, Number.parseInt(params.get('pagina') ?? '0', 10) || 0)

  const escribir = (siguientes, opciones) => {
    setParams(Object.fromEntries(Object.entries({ informe: informe.id, ...siguientes }).filter(([, v]) => v)), opciones)
  }

  // Cambiar de pestaña deja atrás los filtros de la anterior: no significan lo mismo en otra.
  const irAInforme = (id) => setParams({ informe: id })
  // Un filtro nuevo vuelve a la primera página; reemplaza la entrada del historial para no llenarlo por cada tecla.
  const cambiarFiltros = (cambios) => escribir({ ...filtros, ...cambios }, { replace: true })
  const irAPagina = (n) => escribir({ ...filtros, pagina: n > 0 ? String(n) : undefined })

  const { Componente } = informe
  return (
    <div className="contenido seccion-informes">
      <EncabezadoPagina
        titulo="Informes"
        descripcion="Lo que hay en bodega, lo que se vende y lo que falta por reponer, con descarga en Excel."
      />
      <Pestanas etiqueta="Informes" pestanas={PESTANAS} activa={informe.id} alCambiar={irAInforme}>
        <Componente key={informe.id} filtros={filtros} pagina={pagina}
                    alCambiar={cambiarFiltros} alCambiarPagina={irAPagina} />
      </Pestanas>
    </div>
  )
}
