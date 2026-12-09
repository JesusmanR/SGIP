import { Link, useSearchParams } from 'react-router'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import '../../estilos/inventario.css'
import { useDatos } from '../../hooks/useDatos.js'
import { apiInventario } from '../../servicios/api/inventario.js'
import { idValido } from './movimientos.js'
import FlujoMovimiento from './FlujoMovimiento.jsx'
import ProductoNoEncontrado from './ProductoNoEncontrado.jsx'

/** Carga el producto de `?producto=` para precargarlo en el flujo; muestra estados de error o 404. */
function Cargado({ tipo, productoId }) {
  const { datos, cargando, error, sinPermiso, recargar } = useDatos(
    () => apiInventario.producto(productoId),
    [productoId],
  )
  if (datos) return <FlujoMovimiento tipo={tipo} productoInicial={datos} />

  let cuerpo
  if (sinPermiso) cuerpo = <EstadoSinPermiso />
  else if (error?.estado === 404) cuerpo = <ProductoNoEncontrado />
  else if (error) cuerpo = <EstadoError error={error} alReintentar={recargar} />
  else cuerpo = <EstadoCarga mensaje={cargando ? 'Cargando producto…' : undefined} />
  return (
    <div className="contenido seccion-inventario">
      <p className="volver"><Link to="/inventario">Volver a movimientos</Link></p>
      <EncabezadoPagina titulo={tipo === 'ajuste' ? 'Ajustar existencia' : 'Registrar ingreso'} />
      {cuerpo}
    </div>
  )
}

/**
 * Con `?producto=ID` el formulario parte con ese producto elegido: se pide
 * al servidor su nombre y su existencia. Sin él, se elige buscando.
 */
/** Entrada del flujo de ingreso/ajuste: con `?producto=ID` válido lo precarga, sin él empieza con la búsqueda. */
export default function ConProductoInicial({ tipo }) {
  const [params] = useSearchParams()
  const productoId = params.get('producto')
  if (productoId === null) return <FlujoMovimiento tipo={tipo} />
  if (!idValido(productoId)) {
    return (
      <div className="contenido seccion-inventario">
        <p className="volver"><Link to="/inventario">Volver a movimientos</Link></p>
        <EncabezadoPagina titulo={tipo === 'ajuste' ? 'Ajustar existencia' : 'Registrar ingreso'} />
        <ProductoNoEncontrado />
      </div>
    )
  }
  return <Cargado key={productoId} tipo={tipo} productoId={productoId} />
}
