/** Diseño nuevo de Proveedores: piezas comunes y nada de lo que la API no da. */
import { screen, within } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ErrorApi } from '../../servicios/api.js'
import { listarProveedores, verProveedor } from '../../servicios/api/proveedores.js'
import { PROVEEDOR, montar } from './ayuda.jsx'

vi.mock('../../servicios/api/proveedores.js', () => ({
  listarProveedores: vi.fn(), verProveedor: vi.fn(), crearProveedor: vi.fn(),
}))

beforeEach(() => vi.resetAllMocks())

const CONTADO = { ...PROVEEDOR, id: 5, razonSocial: 'Pinturas Sol', nit: '800555111-2', plazoDias: 0 }

describe('lista de proveedores con el diseño nuevo', () => {
  it('lleva la cabecera común: un solo h1 y la acción dentro de ella', async () => {
    listarProveedores.mockResolvedValue([PROVEEDOR])
    montar()
    await screen.findByRole('table')
    const cabecera = screen.getByRole('heading', { level: 1, name: 'Proveedores' }).closest('.encabezado-pagina')
    expect(cabecera).not.toBeNull()
    expect(within(cabecera).getByRole('link', { name: /nuevo proveedor/i })).toBeInTheDocument()
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1)
  })

  it('cada fila lleva el Avatar con las iniciales de la razón social, solo decorativo', async () => {
    listarProveedores.mockResolvedValue([PROVEEDOR, CONTADO])
    montar()
    const tabla = await screen.findByRole('table', { name: /proveedores/i })
    const fila = within(tabla).getByRole('rowheader', { name: /Aceros del Valle/ })
    const avatar = fila.querySelector('.avatar')
    expect(avatar).toHaveTextContent('AD')
    expect(avatar).toHaveAttribute('aria-hidden', 'true')
    expect(within(tabla).getByRole('link', { name: 'Aceros del Valle S.A.S.' })).toHaveAttribute('href', '/proveedores/4')
  })

  it('las cifras salen solo de la lista cargada: activos, de contado y con plazo', async () => {
    listarProveedores.mockResolvedValue([PROVEEDOR, CONTADO, { ...PROVEEDOR, id: 6, razonSocial: 'Otro' }])
    montar()
    await screen.findByRole('table')
    const cifras = document.querySelector('.tarjetas-cifra')
    expect(cifras).not.toBeNull()
    const valorDe = (rotulo) => within(cifras).getByText(rotulo).closest('.cifra').querySelector('.cifra-valor')
    expect(valorDe('Proveedores activos')).toHaveTextContent('3')
    expect(valorDe('De contado')).toHaveTextContent('1')
    expect(valorDe('Con plazo de pago')).toHaveTextContent('2')
  })

  it('no inventa lo que el servidor no da: órdenes, por pagar, categoría, historial, estado, filtrar', async () => {
    listarProveedores.mockResolvedValue([PROVEEDOR])
    montar()
    await screen.findByRole('table')
    for (const t of [/órdenes abiertas/i, /por pagar/i, /categoría/i, /historial/i, /pedidos/i]) {
      expect(screen.queryByText(t)).not.toBeInTheDocument()
    }
    expect(screen.queryByRole('button', { name: /filtrar|exportar/i })).not.toBeInTheDocument()
    expect(document.querySelector('.insignia')).toBeNull()
    expect(screen.queryByRole('search')).not.toBeInTheDocument()
  })

  it('cargando, vacío, error y sin permiso no muestran cifras', async () => {
    listarProveedores.mockReturnValueOnce(new Promise(() => {}))
    const { unmount } = montar()
    expect(document.querySelector('.tarjetas-cifra')).toBeNull()
    unmount()
    listarProveedores.mockResolvedValueOnce([])
    const v = montar()
    await screen.findByText(/todavía no hay proveedores/i)
    expect(document.querySelector('.tarjetas-cifra')).toBeNull()
    v.unmount()
    listarProveedores.mockRejectedValueOnce(new ErrorApi(500, 'x'))
    const e = montar()
    await screen.findByRole('alert')
    expect(document.querySelector('.tarjetas-cifra')).toBeNull()
    e.unmount()
    listarProveedores.mockRejectedValueOnce(new ErrorApi(403, 'x'))
    montar()
    await screen.findByText(/no tienes permiso/i)
    expect(document.querySelector('.tarjetas-cifra')).toBeNull()
  })

  it('no repite el total abajo: «Proveedores activos» ya dice cuántos hay', async () => {
    listarProveedores.mockResolvedValue([PROVEEDOR])
    montar()
    await screen.findByRole('table')
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it.each([
    ['cargando', () => listarProveedores.mockReturnValue(new Promise(() => {}))],
    ['con error', () => listarProveedores.mockRejectedValue(new ErrorApi(500, 'x'))],
    ['sin proveedores', () => listarProveedores.mockResolvedValue([])],
  ])('«Nuevo proveedor» sigue visible %s, como «Nuevo usuario»', async (_c, preparar) => {
    preparar()
    montar()
    const enlace = screen.getByRole('link', { name: /^nuevo proveedor$/i })
    expect(enlace).toHaveAttribute('href', '/proveedores/nuevo')
    expect(enlace).toHaveClass('boton', 'enlace-boton')
  })

  it('sin permiso no hay «Nuevo proveedor»', async () => {
    listarProveedores.mockRejectedValue(new ErrorApi(403, 'x'))
    montar()
    await screen.findByText(/no tienes permiso/i)
    expect(screen.queryByRole('link', { name: /^nuevo proveedor$/i })).not.toBeInTheDocument()
  })
})

describe('ficha del proveedor con el diseño nuevo', () => {
  it('los datos van en una TarjetaSeccion con el Avatar y no se pierde ninguno', async () => {
    verProveedor.mockResolvedValue(PROVEEDOR)
    montar('/proveedores/4')
    const tarjeta = await screen.findByRole('region', { name: /datos del proveedor/i })
    expect(tarjeta).toHaveClass('tarjeta-seccion')
    expect(tarjeta.querySelector('.avatar')).toHaveTextContent('AD')
    for (const t of ['900123456-7', 'Marta Ruiz', 'marta@aceros.co', '3101234567', '30 días']) {
      expect(within(tarjeta).getByText(t)).toBeInTheDocument()
    }
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1)
  })
})

describe('formulario de proveedor con el diseño nuevo', () => {
  it('los campos y las acciones van en una TarjetaSeccion', () => {
    montar('/proveedores/nuevo')
    const tarjeta = screen.getByRole('region', { name: /datos del proveedor/i })
    expect(tarjeta).toHaveClass('tarjeta-seccion')
    expect(within(tarjeta).getByLabelText(/razón social/i)).toBeInTheDocument()
    expect(within(tarjeta).getByRole('button', { name: /guardar proveedor/i })).toBeInTheDocument()
    expect(within(tarjeta).getByRole('link', { name: /cancelar/i })).toHaveAttribute('href', '/proveedores')
  })
})
