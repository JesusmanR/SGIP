import { describe, expect, it } from 'vitest'

import { GASEOSA, PINTURA, TORNILLO } from './ayuda.js'
import {
  agregarProducto, armarRecibo, armarSolicitud, bloqueoDeVenta, cargaDeCotizacion, domicilioVacio, lineaDeProducto,
  lineasConPreciosDeHoy, lineasParaVista, puedeCobrar,
} from './venta.js'

const delServidor = (productoId, cantidad, precioUnitario, iva) => ({
  productoId, cantidad, precioUnitario, subtotal: precioUnitario * cantidad, descuento: 0,
  base: precioUnitario * cantidad, tarifaIva: 0.19, tratamientoIva: 'GRAVADO', iva,
  total: precioUnitario * cantidad + iva,
})
const EMPRESA = { razonSocial: 'Black Steel Parts', nit: '1' }

describe('lo que se manda a la vista previa', () => {
  it('cada línea lleva su productoId', () => {
    const lineas = [lineaDeProducto(PINTURA), lineaDeProducto(TORNILLO)]
    expect(lineasParaVista(lineas).map((l) => l.productoId)).toEqual([31, 30])
  })

  it('cada línea lleva la clase de impuesto del producto; sin clase (un carrito restaurado viejo) es IVA', () => {
    const sinClase = { ...PINTURA, claseImpuesto: undefined }
    const lineas = [lineaDeProducto(GASEOSA), lineaDeProducto(TORNILLO), lineaDeProducto(sinClase)]
    expect(lineasParaVista(lineas).map((l) => l.claseImpuesto)).toEqual(['INC', 'IVA', 'IVA'])
  })
})

describe('la clase de impuesto de una cotización cargada', () => {
  const linea = {
    productoId: 33, codigo: 'GAS-1', nombre: 'Gaseosa 400 ml', cantidad: 2, precioUnitario: 9000, tarifaIva: 0.19,
    tratamientoIva: 'GRAVADO', claseImpuesto: 'IVA', subtotal: 18000, valorIva: 3420, precioHoy: 10000,
    disponible: true, existenciaHoy: 40, precioContadoHoy: 10000, tarifaIvaHoy: 0.08, tratamientoIvaHoy: 'GRAVADO',
    claseImpuestoHoy: 'INC',
  }
  const detalle = (estado) => ({
    id: 5, numero: 'C-0005', estado, fechaVencimiento: '2026-12-20', consumidorFinal: true, clienteId: null, lineas: [linea],
  })

  it('vigente: se cobra con la clase congelada (IVA), aunque hoy el producto lleve INC', () => {
    const carga = cargaDeCotizacion(detalle('VIGENTE'))
    expect(carga.lineas[0].producto).toMatchObject({ tarifaIva: 0.19, claseImpuesto: 'IVA' })
    expect(carga.cotizacion.productos[33].congelado).toMatchObject({ claseImpuesto: 'IVA' })
    // Si el producto cotizado vuelve a entrar por el buscador, conserva la clase congelada.
    const otra = agregarProducto([], GASEOSA, carga.cotizacion.productos)
    expect(otra[0].producto).toMatchObject({ tarifaIva: 0.19, claseImpuesto: 'IVA' })
  })

  it('vencida: se cobra con la clase de hoy', () => {
    const carga = cargaDeCotizacion(detalle('VENCIDA'))
    expect(carga.lineas[0].producto).toMatchObject({ tarifaIva: 0.08, claseImpuesto: 'INC' })
  })

  it('al quitar la cotización, la línea toma la clase de hoy', () => {
    const { lineas } = cargaDeCotizacion(detalle('VIGENTE'))
    const hoy = lineasConPreciosDeHoy(lineas, detalle('VIGENTE'))
    expect(hoy.lineas[0].producto).toMatchObject({ precio: 10000, tarifaIva: 0.08, claseImpuesto: 'INC' })
  })
})

describe('recibo', () => {
  it('la fecha del recibo es la hora de Bogotá, no la de la zona del navegador', () => {
    const recibo = armarRecibo({
      empresa: EMPRESA,
      venta: { consecutivo: 'V-0', total: 0, cambio: 0, lineas: [] },
      lineas: [], pagos: [], cliente: null, cajero: 'Marta', domicilio: null,
      ahora: new Date(Date.UTC(2026, 10, 7, 4, 30)),
    })
    expect(recibo.fecha).toBe('2026-11-06T23:30')
  })

  it('empareja los importes con cada línea por productoId y no por posición (el servidor las ordena por producto)', () => {
    // Se escaneó primero la pintura (31) y después el tornillo (30); el servidor devuelve 30, 31.
    const recibo = armarRecibo({
      empresa: EMPRESA,
      venta: { consecutivo: 'V-1', total: 35700, cambio: 0, lineas: [delServidor(30, 1, 10000, 1900), delServidor(31, 1, 20000, 3800)] },
      lineas: [lineaDeProducto(PINTURA), lineaDeProducto(TORNILLO)],
      pagos: [], cliente: null, cajero: 'Marta', domicilio: null,
    })
    const por = Object.fromEntries(recibo.lineas.map((l) => [l.nombre, l]))
    expect(por['Pintura blanca']).toMatchObject({ precioUnitario: 20000, iva: 3800, total: 23800 })
    expect(por['Tornillo M6']).toMatchObject({ precioUnitario: 10000, iva: 1900, total: 11900 })
  })

  it('un producto que el servidor no devolvió se recibe con importes en cero, sin tomar el de otra línea', () => {
    const recibo = armarRecibo({
      empresa: EMPRESA,
      venta: { consecutivo: 'V-2', total: 0, cambio: 0, lineas: [delServidor(30, 1, 10000, 1900)] },
      lineas: [lineaDeProducto(PINTURA), lineaDeProducto(TORNILLO)],
      pagos: [], cliente: null, cajero: 'Marta', domicilio: null,
    })
    const por = Object.fromEntries(recibo.lineas.map((l) => [l.nombre, l]))
    expect(por['Pintura blanca'].total).toBe(0)
    expect(por['Tornillo M6'].total).toBe(11900)
  })

  it('separa el IVA del impuesto al consumo: iva solo de las líneas IVA, inc de las INC, y cada línea lleva su clase', () => {
    const conClase = (l, claseImpuesto) => ({ ...l, claseImpuesto })
    const recibo = armarRecibo({
      empresa: EMPRESA,
      venta: {
        consecutivo: 'V-3', total: 20430, cambio: 0,
        lineas: [
          conClase({ ...delServidor(30, 1, 10000, 1710), descuento: 1000, subtotal: 10000, total: 10710 }, 'IVA'),
          conClase({ ...delServidor(33, 1, 10000, 720), descuento: 1000, subtotal: 10000, total: 9720 }, 'INC'),
        ],
      },
      lineas: [lineaDeProducto(TORNILLO), lineaDeProducto(GASEOSA)],
      pagos: [], cliente: null, cajero: 'Marta', domicilio: null,
    })
    expect(recibo).toMatchObject({ subtotal: 20000, descuento: 2000, iva: 1710, inc: 720, total: 20430 })
    expect(recibo.lineas.map((l) => [l.nombre, l.claseImpuesto, l.iva])).toEqual([
      ['Tornillo M6', 'IVA', 1710], ['Gaseosa 400 ml', 'INC', 720],
    ])
  })

  it('sin líneas INC el inc del recibo es 0 y las líneas sin clase son IVA', () => {
    const recibo = armarRecibo({
      empresa: EMPRESA,
      venta: { consecutivo: 'V-4', total: 11900, cambio: 0, lineas: [delServidor(30, 1, 10000, 1900)] },
      lineas: [lineaDeProducto(TORNILLO)],
      pagos: [], cliente: null, cajero: 'Marta', domicilio: null,
    })
    expect(recibo).toMatchObject({ iva: 1900, inc: 0 })
    expect(recibo.lineas[0].claseImpuesto).toBe('IVA')
  })
})

describe('cuándo se puede cobrar', () => {
  const base = { bloqueo: null, vista: { total: 1000 }, pagos: [{ monto: 1000 }], contraEntrega: false, sinConexion: false, enviando: false }

  it('con todo en orden sí', () => {
    expect(puedeCobrar(base)).toBe(true)
  })

  it.each([
    ['hay un bloqueo', { bloqueo: 'Falta algo.' }],
    ['no hay conexión', { sinConexion: true }],
    ['ya se está enviando', { enviando: true }],
    ['lo pagado no cuadra', { pagos: [{ monto: 900 }] }],
    ['no hay total', { vista: { total: 0 }, pagos: [] }],
  ])('no si %s', (_caso, cambio) => {
    expect(puedeCobrar({ ...base, ...cambio })).toBe(false)
  })

  it('contra entrega no pide pagos', () => {
    expect(puedeCobrar({ ...base, contraEntrega: true, pagos: [] })).toBe(true)
  })
})

describe('el domicilio sin factura (Consumidor final)', () => {
  const COMPLETO = { telefono: '3001112233', direccion: 'Calle 1 # 2-3', ciudad: 'Cali', recibe: 'Ana', contraEntrega: false }
  const venta = (extra) => ({
    lineas: [lineaDeProducto(TORNILLO)], vista: { total: 11900, motivo: null }, cliente: null, domicilio: null,
    motivoEncargo: '', ...extra,
  })

  it('un domicilio completo se vende a Consumidor final, con pago o contra entrega', () => {
    expect(bloqueoDeVenta(venta({ domicilio: COMPLETO }))).toBeNull()
    expect(bloqueoDeVenta(venta({ domicilio: { ...COMPLETO, contraEntrega: true } }))).toBeNull()
  })

  it.each([
    ['direccion', 'Falta la dirección del domicilio.'],
    ['telefono', 'Falta el teléfono del domicilio.'],
    ['ciudad', 'Falta la ciudad del domicilio.'],
    ['recibe', 'Falta quién recibe el domicilio.'],
  ])('sin %s el bloqueo nombra el dato que falta', (campo, mensaje) => {
    expect(bloqueoDeVenta(venta({ domicilio: { ...COMPLETO, [campo]: '  ' } }))).toBe(mensaje)
  })

  it('con Consumidor final el domicilio empieza vacío y pide primero la dirección, como el servidor', () => {
    expect(bloqueoDeVenta(venta({ domicilio: domicilioVacio(null) }))).toBe('Falta la dirección del domicilio.')
  })
})

describe('la solicitud de venta', () => {
  it('cada línea es un producto del catálogo: lleva su productoId y nunca un productoNuevo', () => {
    const solicitud = armarSolicitud({
      claveIdempotencia: 'k', cliente: null, lineas: [lineaDeProducto(PINTURA), lineaDeProducto(TORNILLO)],
      descuentoTotal: null, pagos: [], motivoEncargo: '', domicilio: null,
    })
    expect(solicitud.lineas.map((l) => l.productoId)).toEqual([31, 30])
    for (const l of solicitud.lineas) expect(l).not.toHaveProperty('productoNuevo')
  })
})
