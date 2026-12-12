import { Link, useLocation, useParams } from 'react-router'
import Aviso from '../../componentes/comun/Aviso.jsx'
import Avatar from '../../componentes/comun/Avatar.jsx'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import TarjetaSeccion from '../../componentes/comun/TarjetaSeccion.jsx'
import '../../estilos/proveedores.css'
import { useDatos } from '../../hooks/useDatos.js'
import { verProveedor } from '../../servicios/api/proveedores.js'
import { textoDePlazo } from './plazo.js'

// Ficha de un proveedor (solo lectura: el servidor no permite editarlos ni desactivarlos).
const SIN_DATO = 'No registrado'

const volver = <Link to="/proveedores">Volver a proveedores</Link>

export default function DetalleProveedor() {
  const { proveedorId } = useParams()
  const { state } = useLocation()
  const { datos, cargando, error, sinPermiso, recargar } = useDatos(
    () => verProveedor(proveedorId), [proveedorId],
  )

  // Carga, error y sin permiso llevan la misma cabecera (el h1) que la ficha ya cargada.
  const enPagina = (contenido, conVolver = true) => (
    <div className="contenido seccion-proveedores">
      <EncabezadoPagina titulo="Proveedor" acciones={conVolver ? volver : undefined} />
      {contenido}
    </div>
  )
  if (sinPermiso) return enPagina(<EstadoSinPermiso />)
  if (error?.estado === 404) {
    return enPagina(
      <EstadoVacio titulo="Ese proveedor no existe" detalle="Quizá el enlace está mal escrito." accion={volver} />,
      false,
    )
  }
  if (error) return enPagina(<EstadoError error={error} alReintentar={recargar} />)
  if (cargando && !datos) return enPagina(<EstadoCarga mensaje="Cargando proveedor…" />)

  return (
    <div className="contenido seccion-proveedores">
      <EncabezadoPagina titulo={datos.razonSocial} acciones={volver} />
      {state?.creado && (
        <Aviso tipo="exito">Proveedor creado. Ya puedes elegirlo al crear productos y órdenes de compra.</Aviso>
      )}
      <TarjetaSeccion titulo="Datos del proveedor" descripcion="Así lo ven los productos y las órdenes de compra.">
        <div className="ficha">
          <Avatar nombre={datos.razonSocial} />
          <dl className="proveedor-datos">
            <div><dt>NIT</dt><dd>{datos.nit}</dd></div>
            <div><dt>Persona de contacto</dt><dd>{datos.contacto || SIN_DATO}</dd></div>
            <div><dt>Correo</dt><dd>{datos.correo || SIN_DATO}</dd></div>
            <div><dt>Teléfono</dt><dd>{datos.telefono || SIN_DATO}</dd></div>
            <div><dt>Plazo de pago</dt><dd>{textoDePlazo(datos.plazoDias)}</dd></div>
          </dl>
        </div>
      </TarjetaSeccion>
    </div>
  )
}
