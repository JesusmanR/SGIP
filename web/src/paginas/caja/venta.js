/**
 * La venta en curso: funciones puras que arman líneas, avisos y el cuerpo que se envía.
 * La pantalla guarda el estado; aquí no hay estado ni llamadas a la API.
 *
 * Una línea es `{ clave, producto, cantidad (texto), descuentoTipo, descuentoValor (texto),
 * encargo, entregaEstimada }`. `producto` es el `ProductoParaCaja` del servidor: la caja solo vende
 * productos del catálogo, nunca crea uno.
 */
import { MESES, ahoraISO, hoyISO } from '../../servicios/fechas.js'
import { claseDeImpuesto } from './calculo.js'

export const CANTIDAD_MAXIMA = 99999

// Contador para dar a cada línea del carrito una clave estable (sirve de `key` en React y para localizarla).
let contador = 0
const nuevaClave = () => `linea-${++contador}`

/** Una línea nueva con sus valores por omisión (cantidad 1, sin descuento ni encargo); `extra` sobrescribe. */
function base(extra) {
  return {
    clave: nuevaClave(), cantidad: '1', descuentoTipo: 'PORCENTAJE', descuentoValor: '',
    encargo: false, entregaEstimada: '', ...extra,
  }
}

/** La línea del carrito para un producto elegido en el buscador. */
export const lineaDeProducto = (producto) => base({ producto })

export const nombreDe = (l) => l.producto.nombre
export const precioDe = (l) => Number(l.producto.precio)
export const tarifaDe = (l) => Number(l.producto.tarifaIva ?? 0)
/** La clase de impuesto del producto (`IVA` o `INC`), con la regla única de `calculo.js`. */
export const claseDe = (l) => claseDeImpuesto(l.producto)

/** La cantidad como número entero de 1 a 99 999, o NaN si lo escrito no vale. */
export function cantidadDe(l) {
  const texto = String(l.cantidad).trim()
  if (!/^\d{1,5}$/.test(texto)) return Number.NaN
  const n = Number(texto)
  return n >= 1 && n <= CANTIDAD_MAXIMA ? n : Number.NaN
}

/** Un descuento escrito a mano como `{ tipo, valor }` numérico, o null si está vacío. */
export function descuentoDe(descuento) {
  if (!descuento) return null
  const valor = Number(String(descuento.valor ?? '').trim().replace(',', '.'))
  if (!Number.isFinite(valor) || valor <= 0) return null
  return { tipo: descuento.tipo, valor }
}

/** Lo que mira la vista previa de cada línea; una cantidad que no vale cuenta como cero. */
export function lineasParaVista(lineas) {
  return lineas.map((l) => ({
    clave: l.clave,
    productoId: l.producto.id,
    precio: precioDe(l),
    tarifaIva: tarifaDe(l),
    claseImpuesto: claseDe(l),
    cantidad: Number.isNaN(cantidadDe(l)) ? 0 : cantidadDe(l),
    descuento: descuentoDe({ tipo: l.descuentoTipo, valor: l.descuentoValor }),
  }))
}

/** Una línea cotizada no pasa de lo cotizado (`tope`); sin tope, solo del máximo de siempre. */
export const topeDe = (l) => l.tope ?? CANTIDAD_MAXIMA

/**
 * Los cambios de una línea con la cantidad limitada a su tope: un número escrito de más se queda en el
 * tope; lo que no es un número entero se deja como está (el bloqueo de la venta lo avisa).
 */
export function limitarCambios(linea, cambios) {
  if (linea.tope == null || cambios.cantidad == null) return cambios
  const texto = String(cambios.cantidad).trim()
  if (/^\d{1,12}$/.test(texto) && Number(texto) > linea.tope) return { ...cambios, cantidad: String(linea.tope) }
  return cambios
}

/**
 * El mismo producto dos veces suma 1 (sin pasar del tope de una línea cotizada). `cotizados` es el mapa de la
 * cotización cargada (productoId → `{ tope, congelado }`): un producto cotizado que entra por el buscador lleva
 * su tope y, si la cotización es vigente, su precio, tarifa y tratamiento congelados.
 */
export function agregarProducto(lineas, producto, cotizados = {}) {
  // 1. Si el producto ya está en el carrito, solo se suma una unidad (respetando el tope).
  // 2. Si no, se crea una línea nueva; si viene de una cotización, hereda su tope y sus precios congelados.
  const existente = lineas.find((l) => l.producto.id === producto.id)
  if (!existente) {
    const cotizado = cotizados[producto.id]
    if (!cotizado) return [...lineas, lineaDeProducto(producto)]
    return [...lineas, base({ producto: { ...producto, ...(cotizado.congelado ?? {}) }, tope: cotizado.tope })]
  }
  return lineas.map((l) => {
    if (l !== existente) return l
    const n = cantidadDe(l)
    return { ...l, cantidad: String(Number.isNaN(n) ? 1 : Math.min(n + 1, topeDe(l))) }
  })
}

/** `2026-12-09` -> `9 dic`, para los textos de vigencia de la cotización. */
const diaMes = (iso) => {
  const [, , m, d] = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso ?? '') ?? []
  return m ? `${Number(d)} ${MESES[Number(m) - 1]}` : '—'
}

/** Los textos de estado de una cotización que no se cobra; repiten los del servidor. */
export function errorDeEstado(detalle) {
  const { numero } = detalle
  if (detalle.estado === 'CONVERTIDA') return `La cotización ${numero} ya se convirtió en venta.`
  if (detalle.estado === 'ANULADA') return `La cotización ${numero} está anulada.`
  if (detalle.estado !== 'VIGENTE' && detalle.estado !== 'VENCIDA') {
    return `La cotización ${numero} no se puede cobrar en su estado actual.`
  }
  return null
}

/** La línea con lo de hoy del producto que trae el detalle de la cotización (nulo si ya no está activo). */
const existeHoy = (l) => l.disponible && l.existenciaHoy != null

/**
 * Lo que la caja hace con una cotización consultada. Devuelve `{ error }` si no se puede cobrar (convertida,
 * anulada o sin ninguna línea cargable) o `{ cotizacion, lineas, cliente }`.
 *
 * Todo sale del detalle, sin una petición por línea: el servidor trae por línea lo de hoy (existencia, precio sin
 * IVA, tarifa, tratamiento y clase de impuesto). Una vigente se cobra con el precio, la tarifa, el tratamiento y
 * la clase congelados (una cotización hecha antes de activar el INC se vende con su IVA), aunque
 * hoy el producto no tenga precio (el servidor hace lo mismo): basta que exista y esté activo. Una vencida se cobra
 * con el precio y la tarifa de hoy (`precioHoy`): tiene que ser vendible. En las dos la existencia es la real de
 * hoy, para que el faltante y el encargo funcionen como siempre. La línea que no entra se avisa.
 */
export function cargaDeCotizacion(detalle) {
  // 1. Si la cotización no se puede cobrar (convertida, anulada), se devuelve el motivo.
  // 2. Se separan las líneas cargables de las que ya no existen (esas se avisan).
  // 3. Cada línea cargable se convierte en línea del carrito, con tope = cantidad cotizada.
  // 4. Vigente: precios congelados de la cotización; vencida: precios de hoy.
  const error = errorDeEstado(detalle)
  if (error) return { error }
  const { numero } = detalle
  const congelada = detalle.estado === 'VIGENTE'
  const cargables = detalle.lineas.filter((l) => existeHoy(l) && (congelada || l.precioHoy != null))
  const avisos = detalle.lineas
    .filter((l) => !cargables.includes(l))
    .map((l) => `${l.nombre} ya no está disponible y no se cargó.`)
  if (cargables.length === 0) return { error: avisos.join(' ') || `La cotización ${numero} no tiene productos para cobrar.` }
  const productos = {}
  const lineas = cargables.map((l) => {
    const fijo = congelada
      ? {
        precio: Number(l.precioUnitario), tarifaIva: Number(l.tarifaIva ?? 0), tratamientoIva: l.tratamientoIva,
        claseImpuesto: claseDeImpuesto(l),
      }
      : {
        precio: Number(l.precioHoy), tarifaIva: Number(l.tarifaIvaHoy ?? 0), tratamientoIva: l.tratamientoIvaHoy,
        claseImpuesto: claseDeImpuesto({ claseImpuesto: l.claseImpuestoHoy }),
      }
    productos[l.productoId] = { tope: l.cantidad, congelado: congelada ? fijo : null }
    return base({
      tope: l.cantidad, cantidad: String(l.cantidad),
      producto: { id: l.productoId, codigo: l.codigo, nombre: l.nombre, presentacion: null, existencia: l.existenciaHoy, ...fijo },
    })
  })
  const texto = congelada
    ? `Cotización ${numero} vigente hasta el ${diaMes(detalle.fechaVencimiento)}.`
    : `Esta cotización venció el ${diaMes(detalle.fechaVencimiento)}; se cobra con los precios de hoy.`
  const sinCliente = detalle.consumidorFinal || detalle.clienteId == null
  return {
    cotizacion: { id: detalle.id, numero, preciosCongelados: congelada, texto, avisos, productos },
    lineas,
    cliente: sinCliente ? null
      : { id: detalle.clienteId, nombre: detalle.clienteNombre, identificacion: detalle.clienteIdentificacion },
  }
}

/**
 * Las líneas del carrito con los precios de hoy, al quitar la cotización, a partir del detalle releído (una sola
 * petición). Una línea cotizada que hoy ya no existe o no tiene un precio que se pueda cobrar se quita (`perdidas`,
 * con sus nombres); una línea que no era de la cotización (agregada a mano) ya trae su precio de hoy y no se toca.
 * Se conservan la cantidad, el descuento y el encargo; el tope de lo cotizado se pierde.
 */
export function lineasConPreciosDeHoy(lineas, detalle) {
  // Por cada línea del carrito: si no era de la cotización se deja igual; si hoy sigue vendible se actualiza al precio de hoy; si no, se quita.
  const porProducto = new Map(detalle.lineas.map((l) => [l.productoId, l]))
  const nuevas = []
  const perdidas = []
  for (const l of lineas) {
    const d = porProducto.get(l.producto.id)
    if (!d) {
      nuevas.push(l)
    } else if (d.existenciaHoy != null && d.precioContadoHoy != null) {
      nuevas.push({
        ...l, tope: undefined,
        producto: {
          ...l.producto, existencia: d.existenciaHoy, precio: Number(d.precioContadoHoy),
          tarifaIva: Number(d.tarifaIvaHoy ?? 0), tratamientoIva: d.tratamientoIvaHoy,
          claseImpuesto: claseDeImpuesto({ claseImpuesto: d.claseImpuestoHoy }),
        },
      })
    } else perdidas.push(l.producto.nombre)
  }
  return { lineas: nuevas, perdidas }
}

/** Cuántas unidades piden de más de las que hay; 0 si alcanza o no se sabe. */
export function faltante(l) {
  const n = cantidadDe(l)
  if (Number.isNaN(n)) return 0
  return Math.max(0, n - Math.max(0, l.producto.existencia))
}

/** Una línea es «encargo» cuando se vende sin existencia suficiente y se entrega después. */
export const esEncargo = (l) => l.encargo
export const tieneEncargo = (lineas) => lineas.some(esEncargo)

/**
 * Lo que un vendedor no puede hacer solo y necesita el PIN de un administrador
 * (descuento, encargo). Una sola lista para un solo PIN.
 */
export function motivosDeAutorizacion(lineas, descuentoTotal) {
  const motivos = []
  const conDescuento = lineas.some((l) => descuentoDe({ tipo: l.descuentoTipo, valor: l.descuentoValor }))
  if (conDescuento || descuentoDe(descuentoTotal)) motivos.push('Descuento en la venta')
  if (tieneEncargo(lineas)) motivos.push('Venta como encargo (sin existencia)')
  return motivos
}

// Datos de entrega de un domicilio; se precargan con los del cliente si los tiene. Con el Consumidor final
// (sin factura) empiezan vacíos: el domicilio se entrega a nombre de quien recibe.
const DOMICILIO_VACIO = { telefono: '', direccion: '', ciudad: '', recibe: '', contraEntrega: false }
export const domicilioVacio = (cliente) => ({
  ...DOMICILIO_VACIO,
  telefono: cliente?.telefono ?? '',
  direccion: cliente?.direccion ?? '',
  ciudad: cliente?.ciudad ?? '',
})

// Lo que falta del domicilio, en el orden del servidor (dirección, teléfono, quién recibe); la ciudad, que el
// servidor toma de la empresa si viene vacía, la caja la pide siempre.
const FALTA_EN_EL_DOMICILIO = [
  ['direccion', 'Falta la dirección del domicilio.'],
  ['telefono', 'Falta el teléfono del domicilio.'],
  ['ciudad', 'Falta la ciudad del domicilio.'],
  ['recibe', 'Falta quién recibe el domicilio.'],
]
const faltaEnElDomicilio = (d) => FALTA_EN_EL_DOMICILIO.find(([campo]) => d[campo].trim() === '')?.[1] ?? null

/**
 * Por qué la venta todavía no se puede cobrar, en palabras; null si nada lo impide.
 * Va en un orden fijo: primero lo que falta en el carrito, luego el cliente.
 */
export function bloqueoDeVenta({ lineas, vista, domicilio, motivoEncargo }) {
  // Validaciones en orden fijo: carrito, cantidades, vista previa, existencias/encargos, total y domicilio. La primera que falla se muestra.
  if (lineas.length === 0) return 'Agrega al menos un producto.'
  for (const l of lineas) {
    if (Number.isNaN(cantidadDe(l))) {
      return `La cantidad de «${nombreDe(l)}» debe ser un número entero de 1 a ${CANTIDAD_MAXIMA}.`
    }
  }
  if (vista.motivo) return vista.motivo
  for (const l of lineas) {
    if (faltante(l) > 0 && !l.encargo) {
      return `No hay existencia suficiente de «${nombreDe(l)}». Véndelo como encargo o baja la cantidad.`
    }
  }
  for (const l of lineas.filter(esEncargo)) {
    if (!l.entregaEstimada) return `Falta la fecha de entrega estimada de «${nombreDe(l)}».`
    if (l.entregaEstimada < hoyISO()) return `La fecha de entrega de «${nombreDe(l)}» no puede ser anterior a hoy.`
  }
  if (tieneEncargo(lineas) && !motivoEncargo.trim()) return 'Escribe el motivo del encargo.'
  if (vista.total <= 0) return 'Una venta no puede quedar en cero.'
  return domicilio ? faltaEnElDomicilio(domicilio) : null
}

/**
 * Si «Cobrar» (o «Reintentar») puede enviarse: nada lo bloquea, hay conexión, no se está enviando y
 * lo pagado es igual al total (en contra entrega no hay pagos). Una sola regla para los dos botones.
 */
export function puedeCobrar({ bloqueo, vista, pagos, contraEntrega, sinConexion, enviando }) {
  if (sinConexion || enviando || bloqueo) return false
  if (contraEntrega) return vista.total > 0
  return vista.total > 0 && pagos.reduce((a, p) => a + p.monto, 0) === vista.total
}

/** Un pago como lo espera el servidor: solo los datos que su medio usa. */
export function pagoParaApi(p) {
  const pago = { medioId: p.medioId, monto: p.monto }
  if (p.tipo === 'EFECTIVO') pago.recibido = p.recibido ?? p.monto
  else if (p.tipo === 'TARJETA' || p.tipo === 'TRANSFERENCIA') pago.referencia = p.referencia
  return pago
}

/** Una línea como la espera el servidor: nunca lleva precio (lo toma él del producto). */
function lineaParaApi(l) {
  const linea = { productoId: l.producto.id, cantidad: cantidadDe(l) }
  const descuento = descuentoDe({ tipo: l.descuentoTipo, valor: l.descuentoValor })
  if (descuento) linea.descuento = descuento
  if (esEncargo(l)) linea.entregaEstimada = l.entregaEstimada
  return linea
}

/** El cuerpo de `POST /caja/ventas`. Nunca lleva un precio de un producto registrado. */
export function armarSolicitud({
  claveIdempotencia, cliente, lineas, descuentoTotal, pagos, motivoEncargo, autorizacion, domicilio, cotizacion,
}) {
  // Cuerpo base (clave, líneas y pagos); después se agregan solo los opcionales que apliquen.
  const solicitud = {
    claveIdempotencia,
    lineas: lineas.map(lineaParaApi),
    pagos: domicilio?.contraEntrega ? [] : pagos.map(pagoParaApi),
  }
  if (cliente) solicitud.clienteId = cliente.id
  const total = descuentoDe(descuentoTotal)
  if (total) solicitud.descuentoTotal = total
  if (tieneEncargo(lineas)) solicitud.motivoEncargo = motivoEncargo.trim()
  if (autorizacion) solicitud.autorizacion = autorizacion
  if (cotizacion) solicitud.cotizacion = { id: cotizacion.id, preciosCongelados: cotizacion.preciosCongelados }
  if (domicilio) {
    solicitud.domicilio = {
      direccion: domicilio.direccion.trim(), ciudad: domicilio.ciudad.trim(),
      telefono: domicilio.telefono.trim(), recibe: domicilio.recibe.trim(),
      contraEntrega: domicilio.contraEntrega,
    }
  }
  return solicitud
}

/**
 * Lo que el recibo imprime de la empresa. Sale de la copia que la venta guardó; si la venta no la
 * trae (un reintento anterior a la copia), de los datos actuales de la empresa.
 */
const copiaDeLaEmpresa = (actual = {}) => ({
  nombre: actual.nombreComercial || actual.razonSocial || '',
  tipoDocumento: actual.tipoDocumento ?? 'NIT',
  nit: actual.nit ?? null,
  direccion: actual.direccion ?? null,
  telefono: actual.telefono ?? null,
})

/** La misma forma de empresa, armada con los campos `*Empresa` del Recibo que se reimprime. */
export const empresaDelRecibo = (r) => ({
  nombre: r.empresa,
  tipoDocumento: r.tipoDocumentoEmpresa ?? 'NIT',
  nit: r.nitEmpresa ?? null,
  direccion: r.direccionEmpresa ?? null,
  telefono: r.telefonoEmpresa ?? null,
})

/**
 * El recibo con los importes que devolvió el servidor; de la pantalla solo salen los nombres. El `iva` de
 * cada línea del servidor es su impuesto, de la clase que sea: el recibo lo separa como el del servidor,
 * `iva` solo de las líneas IVA e `inc` de las de impuesto al consumo, para que la pantalla no reste.
 */
export function armarRecibo({ empresa, venta, lineas, pagos, cliente, cajero, domicilio, ahora = new Date() }) {
  // Los importes del recibo salen de la respuesta del servidor; de la pantalla solo vienen los nombres y las cantidades pedidas.
  const delServidor = venta.lineas ?? []
  // El servidor devuelve las líneas ordenadas por producto, no como se escanearon: cada una de
  // línea se busca por su productoId.
  const porId = new Map(delServidor.map((s) => [s.productoId, s]))
  const suma = (campo, filtro = () => true) => delServidor.filter(filtro).reduce((a, l) => a + Number(l[campo]), 0)
  const esInc = (s) => claseDeImpuesto(s) === 'INC'
  return {
    empresa: venta.empresa ?? copiaDeLaEmpresa(empresa),
    consecutivo: venta.consecutivo,
    fecha: ahoraISO(ahora),
    cajero,
    cliente: cliente ? { nombre: cliente.nombre, identificacion: cliente.identificacion } : null,
    lineas: lineas.map((l) => {
      const s = porId.get(l.producto.id) ?? {}
      return {
        nombre: nombreDe(l),
        cantidad: s.cantidad ?? cantidadDe(l),
        precioUnitario: Number(s.precioUnitario ?? precioDe(l)),
        subtotal: Number(s.subtotal ?? 0),
        descuento: Number(s.descuento ?? 0),
        iva: Number(s.iva ?? 0),
        claseImpuesto: claseDeImpuesto(s),
        total: Number(s.total ?? 0),
        encargo: esEncargo(l),
        entregaEstimada: esEncargo(l) ? l.entregaEstimada : null,
      }
    }),
    subtotal: suma('subtotal'),
    descuento: suma('descuento'),
    iva: suma('iva', (s) => !esInc(s)),
    inc: suma('iva', esInc),
    total: Number(venta.total),
    cambio: Number(venta.cambio ?? 0),
    pagos: domicilio?.contraEntrega ? [] : pagos.map((p) => ({
      medio: p.nombre, monto: p.monto, recibido: p.tipo === 'EFECTIVO' ? p.recibido ?? null : null,
      referencia: p.referencia || null,
    })),
    domicilio: domicilio ? { ...domicilio, direccion: domicilio.direccion.trim() } : null,
    porCobrar: Boolean(domicilio?.contraEntrega),
  }
}

/** Un identificador para la clave de idempotencia; sin crypto.randomUUID (páginas sin https) lo arma a mano. */
export function nuevaClaveDeVenta() {
  // Se usa `randomUUID` si existe; en páginas sin https se arma un UUID v4 a mano con `getRandomValues`.
  if (globalThis.crypto?.randomUUID) return globalThis.crypto.randomUUID()
  const b = globalThis.crypto.getRandomValues(new Uint8Array(16))
  b[6] = (b[6] & 0x0f) | 0x40
  b[8] = (b[8] & 0x3f) | 0x80
  const h = [...b].map((x) => x.toString(16).padStart(2, '0')).join('')
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`
}
