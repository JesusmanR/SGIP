import { render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../servicios/api.js', () => ({ api: { empresa: vi.fn() } }))
vi.mock('../servicios/logo.js', () => ({ obtenerLogo: vi.fn() }))

import { api } from '../servicios/api.js'
import { obtenerLogo } from '../servicios/logo.js'
import { vaciarEmpresaActual } from '../servicios/empresaActual.js'
import TarjetaNegocio from './TarjetaNegocio.jsx'

describe('tarjeta del negocio actual', () => {
  beforeEach(() => {
    vaciarEmpresaActual()
    api.empresa.mockReset()
    obtenerLogo.mockReset()
    api.empresa.mockResolvedValue({ nombre: 'Tornillos del Sur', logoUrl: null, plan: null })
    obtenerLogo.mockResolvedValue(null)
  })

  it('muestra «NEGOCIO ACTUAL», el nombre y las iniciales sin logo', async () => {
    const { container } = render(<TarjetaNegocio rol="ADMINISTRADOR" />)
    expect(await screen.findByText('Tornillos del Sur')).toBeInTheDocument()
    expect(screen.getByText('NEGOCIO ACTUAL')).toBeInTheDocument()
    expect(screen.getByText('TO')).toBeInTheDocument()
    expect(container.querySelector('img')).toBeNull()
  })

  it('con logo dibuja una imagen decorativa', async () => {
    api.empresa.mockResolvedValue({ nombre: 'Tornillos del Sur', logoUrl: '/api/v1/empresa/logo', plan: null })
    obtenerLogo.mockResolvedValue('blob:logo')
    const { container } = render(<TarjetaNegocio rol="ADMINISTRADOR" />)
    await waitFor(() => expect(container.querySelector('img')).not.toBeNull())
    const img = container.querySelector('img')
    expect(img).toHaveAttribute('alt', '')
    expect(img).toHaveAttribute('src', 'blob:logo')
    expect(screen.queryByText('TO')).toBeNull()
  })

  it('si el logo no carga, muestra las iniciales', async () => {
    api.empresa.mockResolvedValue({ nombre: 'Tornillos del Sur', logoUrl: '/x', plan: null })
    obtenerLogo.mockResolvedValue(null)
    render(<TarjetaNegocio rol="ADMINISTRADOR" />)
    expect(await screen.findByText('TO')).toBeInTheDocument()
  })

  it('si /empresa falla, muestra las iniciales «SG» de reserva y no revienta', async () => {
    api.empresa.mockRejectedValue(new Error('sin red'))
    render(<TarjetaNegocio rol="ADMINISTRADOR" />)
    expect(await screen.findByText('NEGOCIO ACTUAL')).toBeInTheDocument()
    expect(await screen.findByText('SG')).toBeInTheDocument()
  })

  it('para SUPER_ADMIN no se dibuja ni pide nada', () => {
    const { container } = render(<TarjetaNegocio rol="SUPER_ADMIN" />)
    expect(container).toBeEmptyDOMElement()
    expect(api.empresa).not.toHaveBeenCalled()
  })
})
