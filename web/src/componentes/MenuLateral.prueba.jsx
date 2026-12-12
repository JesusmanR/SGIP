import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../servicios/api.js', () => ({ api: { empresa: vi.fn() } }))
vi.mock('../servicios/logo.js', () => ({ obtenerLogo: vi.fn() }))

import MenuLateral from './MenuLateral.jsx'
import { api } from '../servicios/api.js'
import { obtenerLogo } from '../servicios/logo.js'
import { vaciarEmpresaActual } from '../servicios/empresaActual.js'

function dibujar(props = {}) {
  return render(
    <MemoryRouter>
      <MenuLateral id="m" rol="ADMINISTRADOR" abierto nombre="Ana Pérez" alSalir={() => {}} {...props} />
    </MemoryRouter>,
  )
}

describe('menú lateral', () => {
  beforeEach(() => {
    vaciarEmpresaActual()
    api.empresa.mockReset()
    api.empresa.mockResolvedValue({ nombreComercial: 'Tornillos del Sur', razonSocial: 'Tornillos del Sur S.A.S.', logoUrl: null, plan: null })
    obtenerLogo.mockReset()
    obtenerLogo.mockResolvedValue(null)
  })

  it('cada grupo es un grupo con nombre, con su lista de enlaces', async () => {
    dibujar()
    await screen.findByText('Tornillos del Sur')
    const grupos = screen.getAllByRole('group')
    expect(grupos.length).toBeGreaterThan(1)
    for (const g of grupos) {
      expect(g).toHaveAccessibleName()
      expect(within(g).getAllByRole('link').length).toBeGreaterThan(0)
    }
  })

  it('cada enlace lleva un ícono decorativo', async () => {
    dibujar()
    await screen.findByText('Tornillos del Sur')
    const enlaces = screen.getAllByRole('link')
    expect(enlaces.length).toBeGreaterThan(5)
    for (const a of enlaces) {
      const svg = a.querySelector('svg')
      expect(svg, a.textContent).not.toBeNull()
      expect(svg).toHaveAttribute('aria-hidden', 'true')
    }
  })

  it('muestra la tarjeta del negocio, salvo para SUPER_ADMIN', async () => {
    const { unmount } = dibujar()
    expect(await screen.findByText('NEGOCIO ACTUAL')).toBeInTheDocument()
    unmount()
    dibujar({ rol: 'SUPER_ADMIN' })
    expect(screen.queryByText('NEGOCIO ACTUAL')).toBeNull()
  })

  it('el pie muestra avatar, nombre, rol y un botón «Salir» que sale', async () => {
    const alSalir = vi.fn()
    dibujar({ alSalir })
    await screen.findByText('Tornillos del Sur')
    const pie = screen.getByRole('region', { name: 'Tu perfil' })
    expect(within(pie).getByText('AP')).toBeInTheDocument()
    expect(within(pie).getByText('Ana Pérez')).toBeInTheDocument()
    expect(within(pie).getByText('Administrador')).toBeInTheDocument()
    await userEvent.click(within(pie).getByRole('button', { name: 'Salir' }))
    expect(alSalir).toHaveBeenCalledTimes(1)
  })
})
