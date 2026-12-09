import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useParams } from 'react-router'
import Aviso from '../../componentes/comun/Aviso.jsx'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import TablaOTarjetas from '../../componentes/comun/TablaOTarjetas.jsx'
import '../../estilos/compras.css'
import { useDatos } from '../../hooks/useDatos.js'
import { verOrden } from '../../servicios/api/compras.js'
import { costoEnPesos, fechaCorta } from '../../servicios/formato.js'
import EstadoOrden, { nombreDeEstado } from './EstadoOrden.jsx'
import FormularioRecepcion from './FormularioRecepcion.jsx'

const volver = <Link to="/compras">Volver a órdenes de compra</Link>

// Columnas de la tabla de productos de la orden: pedido, recibido, pendiente y costo.
const COLUMNAS = [
  {
    clave: 'producto', titulo: 'Producto', principal: true,
    render: (l) => <>{l.producto}<span className="sub-linea">{l.codigo}</span></>,
  },
  { clave: 'cantidad', titulo: 'Pedido', numerica: true },
  { clave: 'cantidadRecibida', titulo: 'Recibido', numerica: true },
  { clave: 'pendiente', titulo: 'Pendiente', numerica: true },
  { clave: 'costoUnitario', titulo: 'Costo unitario', numerica: true, render: (l) => costoEnPesos(l.costoUnitario) },
  { clave: 'subtotal', titulo: 'Subtotal', numerica: true, render: (l) => costoEnPesos(l.subtotal) },
]

/** La orden ya cargada. Se separa para que cada orden tenga su propio estado. */
/** Muestra una orden ya cargada y, si aún hay pendientes, el formulario para registrar una recepción. */
function Orden({ inicial, creada }) {
  const [orden, setOrden] = useState(inicial)
  // Un objeto nuevo por recepción: dos mensajes iguales seguidos también llevan el foco.
  const [mensaje, setMensaje] = useState(null)
  const aviso = useRef(null)
  useEffect(() => { if (mensaje) aviso.current?.focus() }, [mensaje])

  // Tras recibir: la orden se reemplaza con la que devolvió el servidor (nuevas cantidades y estado) y se anuncia el resultado.
  const alRecibir = (actualizada) => {
    setOrden(actualizada)
    setMensaje({ texto: `Recepción registrada. La orden quedó: ${nombreDeEstado(actualizada.estado)}.` })
  }

  // Si el servidor rechazó la entrega, lo más probable es que la orden cambiara:
  // se vuelve a pedir para no seguir mostrando pendientes viejos.
  // Si el servidor rechazó la recepción (por ejemplo, la orden cambió), se recarga la orden para mostrar sus datos actuales.
  const alRechazar = async () => {
    try {
      setOrden(await verOrden(orden.ordenId))
    } catch {
      // Queda lo que había y el mensaje del servidor; recargar la página lo corrige.
    }
  }

  return (
    <div className="contenido seccion-compras">
      <EncabezadoPagina titulo={`Orden ${orden.consecutivo}`} acciones={volver} />
      {creada && !mensaje && (
        <Aviso tipo="exito">Orden creada. Todavía no cambia el inventario: eso ocurre al registrar la recepción.</Aviso>
      )}
      {mensaje && <div ref={aviso} tabIndex={-1}><Aviso tipo="exito">{mensaje.texto}</Aviso></div>}
      <dl className="orden-ficha">
        <div><dt>Proveedor</dt><dd>{orden.proveedor}</dd></div>
        <div><dt>Estado</dt><dd><EstadoOrden estado={orden.estado} /></dd></div>
        <div><dt>Fecha</dt><dd>{fechaCorta(orden.fecha)}</dd></div>
        <div><dt>Registrada por</dt><dd>{orden.usuario}</dd></div>
        {orden.observacion && <div><dt>Observación</dt><dd>{orden.observacion}</dd></div>}
      </dl>

      <TablaOTarjetas
        etiqueta="Productos de la orden"
        filas={orden.items}
        claveFila={(l) => l.itemId}
        columnas={COLUMNAS}
      />
      <p className="total-vista"><span>Total de la orden</span> <strong>{costoEnPesos(orden.total)}</strong></p>

      {(orden.estado === 'ABIERTA' || orden.estado === 'PARCIAL') && (
        <FormularioRecepcion orden={orden} alRecibir={alRecibir} alRechazar={alRechazar} />
      )}
      {orden.estado === 'RECIBIDA' && <p className="leyenda">Esta orden ya se recibió completa.</p>}
      {orden.estado === 'ANULADA' && <p className="leyenda">Esta orden está anulada y no admite recepciones.</p>}
    </div>
  )
}

/** Pide la orden por el id de la URL y decide qué mostrar: sin permiso, no existe (404), error, cargando o la orden. */
export default function DetalleOrden() {
  const { ordenId } = useParams()
  const { state } = useLocation()
  const { datos, cargando, error, sinPermiso, recargar } = useDatos(() => verOrden(ordenId), [ordenId])

  // Carga, error y sin permiso llevan la misma cabecera (el h1) que la orden ya cargada.
  const enPagina = (contenido, conVolver = true) => (
    <div className="contenido seccion-compras">
      <EncabezadoPagina titulo="Orden de compra" acciones={conVolver ? volver : undefined} />
      {contenido}
    </div>
  )
  if (sinPermiso) return enPagina(<EstadoSinPermiso />)
  if (error?.estado === 404) {
    return enPagina(
      <EstadoVacio titulo="Esa orden no existe" detalle="Quizá el enlace está mal escrito." accion={volver} />,
      false,
    )
  }
  if (error) return enPagina(<EstadoError error={error} alReintentar={recargar} />)
  if (cargando && !datos) return enPagina(<EstadoCarga mensaje="Cargando orden…" />)

  return <Orden key={datos.ordenId} inicial={datos} creada={state?.creada} />
}
