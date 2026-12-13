import { screen } from '@testing-library/react'
import { readFileSync } from 'node:fs'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { useMiPlan } from '../../hooks/useMiPlan.js'
import { listarOrdenes } from '../../servicios/api/compras.js'
import { montar } from './ayuda.jsx'

vi.mock('../../servicios/api/compras.js', () => ({
  listarOrdenes: vi.fn(), verOrden: vi.fn(), crearOrden: vi.fn(),
  recibirOrden: vi.fn(), buscarProductos: vi.fn(), PRODUCTOS_POR_BUSQUEDA: 8,
}))
vi.mock('../../servicios/api/proveedores.js', () => ({ listarProveedores: vi.fn(async () => []) }))
vi.mock('../../hooks/useMiPlan.js', () => ({ useMiPlan: vi.fn() }))

const CRECE = { actual: 'CRECE', efectivo: 'CRECE', funciones: ['DOMICILIOS'] }

beforeEach(() => {
  vi.resetAllMocks()
  listarOrdenes.mockResolvedValue([])
})

describe('órdenes de compra y el plan', () => {
  it('sin la función, «Nueva orden» lleva candado y hay aviso con el plan', async () => {
    useMiPlan.mockReturnValue(CRECE)
    montar()
    expect(await screen.findByRole('link', { name: /nueva orden.*no incluida en tu plan/i })).toHaveAttribute('href', '/compras/nueva')
    expect(screen.getByRole('link', { name: /nueva orden/i })).toHaveClass('boton-con-icono')
    expect(screen.getByText(/Tu plan Crece no incluye crear nuevas órdenes de compra\. Puedes terminar las que ya tienes\./)).toBeInTheDocument()
  })

  it('sin la función, la lista vacía no ofrece «Crear la primera orden»', async () => {
    useMiPlan.mockReturnValue(CRECE)
    montar()
    expect(await screen.findByText('Todavía no hay órdenes de compra')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Crear la primera orden' })).not.toBeInTheDocument()
  })

  it('la regla del botón con ícono gana a «.seccion-compras a.boton» (que lo deja inline-block)', () => {
    const hoja = readFileSync('src/estilos/compras.css', 'utf8')
    expect(hoja).toMatch(/\.seccion-compras a\.boton\.boton-con-icono\s*\{[^}]*display:\s*inline-flex/)
  })

  it('entrar directo a la orden nueva muestra el aviso', async () => {
    useMiPlan.mockReturnValue(CRECE)
    montar('/compras/nueva')
    expect(await screen.findByText(/no incluye crear nuevas órdenes de compra/)).toBeInTheDocument()
  })

  it('con Pro o sin datos del plan no hay candado ni aviso', async () => {
    for (const plan of [{ ...CRECE, funciones: ['ORDENES_COMPRA'] }, null]) {
      useMiPlan.mockReturnValue(plan)
      const { unmount } = montar()
      expect(await screen.findByRole('link', { name: 'Nueva orden' })).toBeInTheDocument()
      expect(screen.queryByText(/no incluye crear nuevos/)).not.toBeInTheDocument()
      unmount()
    }
  })
})
