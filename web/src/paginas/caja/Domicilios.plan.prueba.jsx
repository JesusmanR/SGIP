import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { listarDomicilios } from '../../servicios/api/caja.js'
import { useMiPlan } from '../../hooks/useMiPlan.js'
import { entrar, prepararApi } from './ayuda.js'
import Domicilios from './Domicilios.jsx'

vi.mock('../../servicios/api/caja.js')
vi.mock('../../hooks/useMiPlan.js', () => ({ useMiPlan: vi.fn() }))

const EMPRENDE = { actual: 'EMPRENDE', efectivo: 'EMPRENDE', funciones: [] }
const AVISO = 'Tu plan Emprende no incluye crear nuevos domicilios. Puedes terminar los que ya tienes.'

beforeEach(() => {
  vi.resetAllMocks()
  prepararApi()
  listarDomicilios.mockResolvedValue([])
})

describe('domicilios y el plan', () => {
  it('el vendedor ve el aviso, la página sigue, y no ve «Ver planes»', async () => {
    entrar('VENDEDOR')
    useMiPlan.mockReturnValue(EMPRENDE)
    render(<MemoryRouter><Domicilios /></MemoryRouter>)
    expect(await screen.findByText(AVISO, { exact: false })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1, name: /domicilios/i })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Ver planes' })).not.toBeInTheDocument()
  })

  it('el administrador ve «Ver planes» hacia Mi plan', async () => {
    entrar('ADMINISTRADOR')
    useMiPlan.mockReturnValue(EMPRENDE)
    render(<MemoryRouter><Domicilios /></MemoryRouter>)
    expect(await screen.findByRole('link', { name: 'Ver planes' })).toHaveAttribute('href', '/mi-plan')
  })

  it('con la función incluida o sin datos del plan no hay aviso', async () => {
    entrar('VENDEDOR')
    for (const plan of [{ ...EMPRENDE, funciones: ['DOMICILIOS'] }, null]) {
      useMiPlan.mockReturnValue(plan)
      const { unmount } = render(<MemoryRouter><Domicilios /></MemoryRouter>)
      await screen.findByText('No hay domicilios por despachar.')
      expect(screen.queryByText(/no incluye crear nuevos/)).not.toBeInTheDocument()
      unmount()
    }
  })
})
