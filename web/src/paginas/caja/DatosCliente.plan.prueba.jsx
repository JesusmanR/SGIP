import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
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

describe('casilla Domicilio ya marcada', () => {
  function Marcada() {
    const [domicilio, setDomicilio] = useState({ telefono: '', direccion: '', ciudad: '', recibe: '', contraEntrega: false })
    return <DatosCliente cliente={null} domicilio={domicilio} alCambiarCliente={() => {}} alCambiarDomicilio={setDomicilio} />
  }

  it('si el plan ya no lo incluye, una casilla marcada se puede desmarcar', async () => {
    useMiPlan.mockReturnValue({ actual: 'EMPRENDE', funciones: [] })
    render(<Marcada />)
    const casilla = screen.getByRole('checkbox', { name: /domicilio/i })
    expect(casilla).toBeEnabled()
    await userEvent.click(casilla)
    expect(screen.getByRole('checkbox', { name: /domicilio/i })).not.toBeChecked()
    expect(screen.getByRole('checkbox', { name: /domicilio/i })).toBeDisabled()
  })

  it('el motivo no forma parte del nombre de la casilla (no se lee dos veces)', () => {
    useMiPlan.mockReturnValue({ actual: 'EMPRENDE', funciones: [] })
    ver()
    expect(screen.getByRole('checkbox', { name: 'Domicilio' })).toBeInTheDocument()
  })

  it('el motivo está en un elemento visible enlazado con aria-describedby', () => {
    useMiPlan.mockReturnValue({ actual: 'EMPRENDE', funciones: [] })
    ver()
    expect(screen.getByRole('checkbox', { name: /domicilio/i })).toHaveAccessibleDescription('Disponible en el plan Crece')
  })
})
