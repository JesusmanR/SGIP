import { Link } from 'react-router'
import Avatar from '../../componentes/comun/Avatar.jsx'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import ResumenCifras from '../../componentes/comun/ResumenCifras.jsx'
import TablaOTarjetas from '../../componentes/comun/TablaOTarjetas.jsx'
import '../../estilos/proveedores.css'
import { useDatos } from '../../hooks/useDatos.js'
import { listarProveedores } from '../../servicios/api/proveedores.js'
import { textoDePlazo } from './plazo.js'

const SIN_DATO = 'No registrado'

/** Lista de proveedores activos con un resumen (cuántos son de contado) y acceso a su ficha y al alta. */
export default function ListaProveedores() {
  const { datos, cargando, error, sinPermiso, recargar } = useDatos(() => listarProveedores(), [])

  const nuevo = <Link className="boton enlace-boton" to="/proveedores/nuevo">Nuevo proveedor</Link>

  let cuerpo
  if (sinPermiso) cuerpo = <EstadoSinPermiso />
  else if (error) cuerpo = <EstadoError error={error} alReintentar={recargar} />
  else if (cargando && !datos) cuerpo = <EstadoCarga mensaje="Cargando proveedores…" />
  else if (datos.length === 0) {
    cuerpo = (
      <EstadoVacio
        titulo="Todavía no hay proveedores"
        detalle="Para crear productos primero necesitas al menos un proveedor. Crea el primero con «Nuevo proveedor», arriba a la derecha."
      />
    )
  } else {
    const deContado = datos.filter((p) => p.plazoDias === 0).length
    cuerpo = (
      <>
        <ResumenCifras
          etiqueta="Resumen de proveedores"
          cifras={[
            { rotulo: 'Proveedores activos', icono: 'truck', tonoIcono: 'morado', valor: datos.length },
            { rotulo: 'De contado', icono: 'cash', tonoIcono: 'verde', valor: deContado },
            { rotulo: 'Con plazo de pago', icono: 'clock', tonoIcono: 'azul', valor: datos.length - deContado },
          ]}
        />
        <TablaOTarjetas
          etiqueta="Proveedores"
          filas={datos}
          claveFila={(p) => p.id}
          columnas={[
            {
              clave: 'razonSocial', titulo: 'Razón social', principal: true,
              render: (p) => (
                <span className="nombre-con-avatar">
                  <Avatar nombre={p.razonSocial} />
                  <Link to={`/proveedores/${p.id}`}>{p.razonSocial}</Link>
                </span>
              ),
            },
            { clave: 'nit', titulo: 'NIT' },
            { clave: 'contacto', titulo: 'Contacto', render: (p) => p.contacto || SIN_DATO },
            { clave: 'telefono', titulo: 'Teléfono', render: (p) => p.telefono || SIN_DATO },
            { clave: 'plazoDias', titulo: 'Plazo de pago', render: (p) => textoDePlazo(p.plazoDias) },
          ]}
        />
      </>
    )
  }

  return (
    <div className="contenido seccion-proveedores">
      <EncabezadoPagina
        titulo="Proveedores"
        subtitulo="A quién le compras. Cada producto nuevo necesita un proveedor."
        acciones={sinPermiso ? undefined : nuevo}
      />
      {cuerpo}
    </div>
  )
}
