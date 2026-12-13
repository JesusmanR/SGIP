import { render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { useMiPlan } from '../../hooks/useMiPlan.js'
import { calcularVistaPrevia } from './calculo.js'
import { PINTURA } from './ayuda.js'
import Carrito from './Carrito.jsx'
import { descuentoDe, lineaDeProducto, lineasParaVista } from './venta.js'

vi.mock('../../hooks/useMiPlan.js', () => ({ useMiPlan: vi.fn() }))

beforeEach(() => vi.resetAllMocks())

function montar() {
  const lineas = [{ ...lineaDeProducto(PINTURA), cantidad: '5' }]
  const vista = calcularVistaPrevia(lineasParaVista(lineas), descuentoDe(null))
  return render(
    <Carrito
      lineas={lineas} vista={vista} alCambiar={() => {}} alQuitar={() => {}}
      descuentoTotal={{ tipo: 'PORCENTAJE', valor: '' }} alCambiarDescuentoTotal={() => {}}
      motivoEncargo="" alCambiarMotivo={() => {}}
    />,
  )
}

describe('carrito y el plan: vender como encargo', () => {
  it('con un plan sin ENCARGOS no se ofrece', () => {
    useMiPlan.mockReturnValue({ actual: 'EMPRENDE', funciones: [] })
    montar()
    expect(screen.getByText(/faltan/i)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /vender como encargo/i })).not.toBeInTheDocument()
  })

  it('con ENCARGOS, o sin datos del plan, se ofrece', () => {
    for (const plan of [{ actual: 'CRECE', funciones: ['ENCARGOS'] }, null]) {
      useMiPlan.mockReturnValue(plan)
      const { unmount } = montar()
      expect(screen.getByRole('button', { name: /vender como encargo/i })).toBeInTheDocument()
      unmount()
    }
  })
})
