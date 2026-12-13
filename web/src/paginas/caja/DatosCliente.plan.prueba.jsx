import { render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { useMiPlan } from '../../hooks/useMiPlan.js'
import DatosCliente from './DatosCliente.jsx'

vi.mock('../../servicios/api/caja.js')
vi.mock('../../hooks/useMiPlan.js', () => ({ useMiPlan: vi.fn() }))

const ver = () => render(
  <DatosCliente cliente={null} domicilio={null} alCambiarCliente={() => {}} alCambiarDomicilio={() => {}} />,
)

beforeEach(() => vi.resetAllMocks())

describe('casilla Domicilio y el plan', () => {
  it('sin la función queda deshabilitada y dice «Disponible en el plan Crece»', () => {
    useMiPlan.mockReturnValue({ actual: 'EMPRENDE', funciones: [] })
    ver()
    expect(screen.getByRole('checkbox', { name: /domicilio/i })).toBeDisabled()
    expect(screen.getByText('Disponible en el plan Crece')).toBeInTheDocument()
  })

  it('con la función, o sin datos del plan, se puede marcar', () => {
    for (const plan of [{ funciones: ['DOMICILIOS'] }, null]) {
      useMiPlan.mockReturnValue(plan)
      const { unmount } = ver()
      expect(screen.getByRole('checkbox', { name: /domicilio/i })).toBeEnabled()
      expect(screen.queryByText(/Disponible en el plan/)).not.toBeInTheDocument()
      unmount()
    }
  })
})
