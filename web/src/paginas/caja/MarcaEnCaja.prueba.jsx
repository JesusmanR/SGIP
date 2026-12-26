/**
 * La marca del menú y la venta en curso: el carrito sin cobrar vive en la memoria de la Caja, así que pulsar la
 * «S» estando en /caja no puede volver a montarla. Se recorre con App entera (rutas, armazón y la Caja real).
 */
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import App from '../../App.jsx'
import { TORNILLO, entrar, prepararApi } from './ayuda.js'

vi.mock('../../servicios/api/caja.js')
vi.mock('../../servicios/api.js', () => ({ api: { salir: vi.fn(), empresa: vi.fn(() => Promise.resolve({})) }, ErrorApi: class extends Error {} }))

beforeEach(() => {
  vi.resetAllMocks()
  prepararApi()
  entrar('VENDEDOR')
})

const marca = () => screen.getByRole('link', { name: 'SGIP, ir a la página principal' })

async function venderUnTornillo() {
  render(<MemoryRouter initialEntries={['/caja']}><App /></MemoryRouter>)
  await userEvent.type(await screen.findByLabelText('Buscar producto o escanear código'), `${TORNILLO.codigoBarras}{Enter}`)
  await screen.findByLabelText(`Cantidad de ${TORNILLO.nombre}`)
}

describe('la marca estando en la Caja', () => {
  it('no vuelve a montar la venta: el carrito sin cobrar sigue ahí', async () => {
    await venderUnTornillo()
    const cantidad = screen.getByLabelText(`Cantidad de ${TORNILLO.nombre}`)
    await userEvent.click(marca())
    expect(screen.getByLabelText(`Cantidad de ${TORNILLO.nombre}`)).toBe(cantidad)
  })

  it('con el cajón del celular abierto, lo cierra aunque no cambie de ruta', async () => {
    await venderUnTornillo()
    const boton = screen.getByRole('button', { name: /^menú$/i })
    await userEvent.click(boton)
    expect(boton).toHaveAttribute('aria-expanded', 'true')
    await userEvent.click(marca())
    expect(boton).toHaveAttribute('aria-expanded', 'false')
    expect(boton).toHaveFocus()
    expect(screen.getByLabelText(`Cantidad de ${TORNILLO.nombre}`)).toBeInTheDocument()
  })
})
