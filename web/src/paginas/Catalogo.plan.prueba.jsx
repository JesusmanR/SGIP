/**
 * Catálogo y el plan: la línea «48 de 1.000 productos de tu plan», solo para quien puede crear productos.
 */
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import Catalogo from './Catalogo.jsx'
import { api } from '../servicios/api.js'
import { useMiPlan } from '../hooks/useMiPlan.js'
import { guardarSesion } from '../servicios/sesion.js'
import { CATEGORIAS, CEL, MON, PC, PROVEEDORES, pagina } from '../prueba/productos.js'

vi.mock('../servicios/api.js', () => ({
  api: { catalogoPagina: vi.fn(), categorias: vi.fn(), proveedores: vi.fn(), imagenesDe: vi.fn() },
  ErrorApi: class extends Error {},
  imagenAutenticada: vi.fn(async () => 'blob:simulada'),
}))
vi.mock('../servicios/subidas.js', () => ({ MAXIMO_POR_PRODUCTO: 5, subirImagenes: vi.fn() }))
vi.mock('../hooks/useMiPlan.js', () => ({ useMiPlan: vi.fn() }))

const PLAN = (productos) => ({ efectivo: 'EMPRENDE', limites: { usuarios: 2, productos }, uso: { usuarios: 1, productos: 48 } })
const montar = () => render(<MemoryRouter initialEntries={['/catalogo']}><Catalogo /></MemoryRouter>)

beforeEach(() => {
  sessionStorage.clear()
  api.catalogoPagina.mockResolvedValue(pagina([PC, CEL, MON]))
  api.categorias.mockResolvedValue(CATEGORIAS)
  api.proveedores.mockResolvedValue(PROVEEDORES)
  api.imagenesDe.mockResolvedValue([])
  vi.mocked(useMiPlan).mockReturnValue(PLAN(1000))
})

describe('línea de uso del catálogo', () => {
  it('el administrador ve cuántos productos lleva frente al límite del plan', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    montar()
    expect(await screen.findByText('48 de 1.000 productos de tu plan')).toBeInTheDocument()
  })

  it('sin límite de productos (Pro) no hay línea', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    vi.mocked(useMiPlan).mockReturnValue(PLAN(null))
    montar()
    await screen.findByText('PC-001', { exact: false }, { timeout: 3000 })
    expect(screen.queryByText(/de tu plan/i)).not.toBeInTheDocument()
  })

  it('el vendedor, que no crea productos, no la ve', async () => {
    guardarSesion({ usuarioId: 2, nombre: 'Luis', rol: 'VENDEDOR' })
    montar()
    await screen.findByText('PC-001', { exact: false }, { timeout: 3000 })
    expect(screen.queryByText(/de tu plan/i)).not.toBeInTheDocument()
  })
})
