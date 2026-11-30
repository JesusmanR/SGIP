import { Link } from 'react-router-dom'
import Avatar from '../../componentes/comun/Avatar.jsx'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import Paginacion from '../../componentes/comun/Paginacion.jsx'
import ResumenCifras from '../../componentes/comun/ResumenCifras.jsx'
import TablaOTarjetas from '../../componentes/comun/TablaOTarjetas.jsx'
import '../../estilos/proveedores.css'
import { useDatos } from '../../hooks/useDatos.js'
import { listarProveedores } from '../../servicios/api/proveedores.js'
import { textoDePlazo } from './plazo.js'

const SIN_DATO = 'No registrado'

export default function ListaProveedores() {
  const { datos, cargando, error, sinPermiso, recargar } = useDatos(() => listarProveedores(), [])

  const nuevo = <Link className="boton" to="/proveedores/nuevo">Nuevo proveedor</Link>

  let cuerpo
  if (sinPermiso) cuerpo = <EstadoSinPermiso />
  else if (error) cuerpo = <EstadoError error={error} alReintentar={recargar} />
  else if (cargando && !datos) cuerpo = <EstadoCarga mensaje="Cargando proveedores…" />
  else if (datos.length === 0) {
    cuerpo = (
      <EstadoVacio
        titulo="Todavía no hay proveedores"
        detalle="Para crear productos primero necesitas al menos un proveedor."
        accion={<Link className="boton" to="/proveedores/nuevo">Crear el primer proveedor</Link>}
      />
    )
  } else {
    const deContado = datos.filter((p) => p.plazoDias === 0).length
    cuerpo = (
      <>
        <ResumenCifras
          etiqueta="Resumen de proveedores"
          cifras={[
            { rotulo: 'Proveedores activos', valor: datos.length },
            { rotulo: 'De contado', valor: deContado },
            { rotulo: 'Con plazo de pago', valor: datos.length - deContado },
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
                <span className="proveedor-nombre">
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
        {/* La API devuelve todos los proveedores sin paginar: solo se muestra el total. Si algún día pagina, cambiar esto y las cifras juntos. */}
        <Paginacion
          etiqueta="Páginas de proveedores" pagina={0} total={datos.length} tamano={datos.length}
          singular="proveedor" plural="proveedores" alCambiar={() => {}}
        />
      </>
    )
  }

  return (
    <div className="contenido seccion-proveedores">
      <EncabezadoPagina
        titulo="Proveedores"
        subtitulo="A quién le compras. Cada producto nuevo necesita un proveedor."
        acciones={datos?.length ? nuevo : undefined}
      />
      {cuerpo}
    </div>
  )
}
