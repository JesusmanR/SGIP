import { ErrorApi, pedir } from '../api.js'

/**
 * Llamadas de la caja (Sprint 9). Una función por ruta: si el backend cambia
 * una ruta, se ajusta aquí y en ningún otro sitio.
 */

/** Un 404 quiere decir «no hay»; es una respuesta, no un fallo. */
/** Convierte un 404 en `null` y deja pasar cualquier otro error; envuelve la promesa de una consulta. */
async function olvidandoElNoEncontrado(promesa) {
  try {
    return await promesa
  } catch (error) {
    if (error instanceof ErrorApi && error.estado === 404) return null
    throw error
  }
}

// --- Turnos de caja: abrir, ver el resumen, cerrar y listar ---
export const turnoActual = () => pedir('/caja/turnos/actual')
export const abrirTurno = (baseEfectivo) =>
  pedir('/caja/turnos', { method: 'POST', body: { baseEfectivo } })
export const resumenDelTurno = () => pedir('/caja/turnos/actual/resumen')
export const cerrarTurno = (solicitud) =>
  pedir('/caja/turnos/actual/cierre', { method: 'POST', body: solicitud })
/** El administrador recibe todos los turnos de la empresa; el vendedor, solo los suyos (lo decide el servidor). */
export const listarTurnos = ({ desde, hasta }) =>
  pedir(`/caja/turnos?desde=${encodeURIComponent(desde)}&hasta=${encodeURIComponent(hasta)}`)

// --- Domicilios: ventas con envío pendientes de entregar o cobrar ---
export const listarDomicilios = (estado) => pedir(`/caja/domicilios?estado=${encodeURIComponent(estado)}`)
export const entregarDomicilio = (ventaId) => pedir(`/caja/domicilios/${ventaId}/entrega`, { method: 'POST' })
/** El cuerpo es la lista de pagos, por el saldo por cobrar actual de la venta. */
export const cobrarDomicilio = (ventaId, pagos) =>
  pedir(`/caja/domicilios/${ventaId}/cobro`, { method: 'POST', body: pagos })

// --- Encargos: productos vendidos sin existencia, pendientes de entregar ---
export const listarEncargos = (estado) => pedir(`/caja/encargos?estado=${encodeURIComponent(estado)}`)
export const entregarEncargo = (itemId) => pedir(`/caja/encargos/${itemId}/entrega`, { method: 'POST' })

/** La consulta por código no respondió a tiempo: no se sabe si el producto existe. */
export class BusquedaAgotada extends Error {
  constructor() {
    super('La consulta del código tardó demasiado.')
    this.name = 'BusquedaAgotada'
  }
}

/** Lo que se espera a que responda la consulta por código antes de darla por perdida. */
export const PLAZO_DE_BUSQUEDA_MS = 10000

/**
 * Solo esta consulta tiene plazo: un lector manda códigos sin parar y una consulta colgada
 * dejaría la cola de escaneos (y «Cobrar») esperando para siempre.
 */
export async function productoPorCodigo(codigo) {
  // 1. Se crea un AbortController y un temporizador: si el servidor no responde a tiempo, se aborta la petición.
  // 2. Se consulta por código; un 404 significa «no existe» y se devuelve null.
  // 3. Un aborto se traduce en BusquedaAgotada (distinto de «no existe»); siempre se limpia el temporizador.
  const control = new AbortController()
  const plazo = setTimeout(() => control.abort(), PLAZO_DE_BUSQUEDA_MS)
  try {
    return await olvidandoElNoEncontrado(
      pedir(`/caja/productos?codigo=${encodeURIComponent(codigo)}`, { signal: control.signal }),
    )
  } catch (error) {
    if (error?.name === 'AbortError') throw new BusquedaAgotada()
    throw error
  } finally {
    clearTimeout(plazo)
  }
}
export const productosPorTexto = (texto) =>
  pedir(`/caja/productos?q=${encodeURIComponent(texto)}`)

// --- Clientes: búsqueda por documento, lista paginada, alta, edición y saldo ---
export const clientePorIdentificacion = (tipo, identificacion) =>
  olvidandoElNoEncontrado(pedir(
    `/caja/clientes?tipo=${encodeURIComponent(tipo)}&identificacion=${encodeURIComponent(identificacion)}`,
  ))
/** Una página de la lista de clientes de la empresa (el servidor pone el tamaño: 20 por omisión). */
export const listarClientes = ({ buscar = '', pagina = 0 } = {}) =>
  pedir(`/caja/clientes/lista?buscar=${encodeURIComponent(buscar)}&pagina=${pagina}`)
export const crearCliente = (datos) => pedir('/caja/clientes', { method: 'POST', body: datos })
export const actualizarCliente = (id, datos) =>
  pedir(`/caja/clientes/${id}`, { method: 'PUT', body: datos })
export const saldoDeCliente = (id) => pedir(`/caja/clientes/${id}/saldo`)

// --- Catálogos que la caja necesita para cobrar ---
export const mediosDePago = () => pedir('/caja/medios-pago')
export const administradores = () => pedir('/caja/administradores')
export const datosDeLaEmpresa = () => pedir('/empresa')

/** La venta que se va a devolver, con lo ya devuelto de cada línea; un 404 es «no hay una con ese consecutivo». */
export const ventaPorConsecutivo = (consecutivo) =>
  olvidandoElNoEncontrado(pedir(`/caja/ventas?consecutivo=${encodeURIComponent(consecutivo)}`))
export const registrarDevolucion = (solicitud) => pedir('/caja/devoluciones', { method: 'POST', body: solicitud })

/** Los medios de pago del administrador: todos, también los inactivos y el de sistema. */
export const listarMedios = () => pedir('/medios-pago')
export const cambiarActivoMedio = (id, activo) => pedir(`/medios-pago/${id}`, { method: 'PATCH', body: { activo } })

/** Registra la venta. El cuerpo lleva la clave de idempotencia, para que un reintento no duplique el cobro. */
export const registrarVenta = (solicitud) => pedir('/caja/ventas', { method: 'POST', body: solicitud })

/**
 * El `type` del ProblemDetail del 409 que responde el servidor cuando la clave de idempotencia
 * ya se usó con otra carga (`ManejadorErrores.TIPO_CLAVE_EN_USO`).
 */
export const CLAVE_EN_USO = 'urn:sgip:caja:clave-en-uso'
