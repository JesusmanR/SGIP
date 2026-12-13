import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { useMiPlan } from '../../hooks/useMiPlan.js'
import { listarEncargos } from '../../servicios/api/caja.js'
import { entrar } from './ayuda.js'
import Encargos from './Encargos.jsx'

vi.mock('../../servicios/api/caja.js')
vi.mock('../../hooks/useMiPlan.js', () => ({ useMiPlan: vi.fn() }))

beforeEach(() => {
  vi.resetAllMocks()
  entrar('ADMINISTRADOR')
  listarEncargos.mockResolvedValue([])
})

describe('encargos y el plan', () => {
  it('sin la función avisa, sigue mostrando la página y ofrece «Ver planes»', async () => {
    useMiPlan.mockReturnValue({ actual: 'EMPRENDE', efectivo: 'EMPRENDE', funciones: [] })
    render(<MemoryRouter><Encargos /></MemoryRouter>)
    expect(await screen.findByText(/Tu plan Emprende no incluye crear nuevos encargos\. Puedes terminar los que ya tienes\./)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ver planes' })).toHaveAttribute('href', '/mi-plan')
    expect(screen.getByRole('heading', { level: 1, name: /encargos/i })).toBeInTheDocument()
  })
})
