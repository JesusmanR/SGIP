import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'

import BotonTema from './BotonTema.jsx'
import { CLAVE_TEMA, aplicarTema } from '../servicios/tema.js'

describe('BotonTema', () => {
  beforeEach(() => {
    localStorage.clear()
    aplicarTema('claro')
  })

  it('en claro ofrece activar el modo oscuro', () => {
    render(<BotonTema />)
    expect(screen.getByRole('button', { name: 'Activar modo oscuro' })).toBeInTheDocument()
  })

  it('al pulsarlo cambia el tema, lo guarda y cambia su nombre', async () => {
    render(<BotonTema />)
    await userEvent.click(screen.getByRole('button', { name: 'Activar modo oscuro' }))
    expect(document.documentElement.getAttribute('data-tema')).toBe('oscuro')
    expect(localStorage.getItem(CLAVE_TEMA)).toBe('oscuro')
    await userEvent.click(screen.getByRole('button', { name: 'Activar modo claro' }))
    expect(document.documentElement.getAttribute('data-tema')).toBe('claro')
    expect(localStorage.getItem(CLAVE_TEMA)).toBe('claro')
  })

  it('arranca con el tema que ya tiene la página', () => {
    aplicarTema('oscuro')
    render(<BotonTema />)
    expect(screen.getByRole('button', { name: 'Activar modo claro' })).toBeInTheDocument()
  })
})
