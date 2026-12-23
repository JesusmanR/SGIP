/**
 * Pantalla de recuperar la contraseña, en dos pasos: el correo y después
 * el código con la contraseña nueva.
 */
import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import RecuperarClave from './RecuperarClave.jsx'
import { api, ErrorApi } from '../servicios/api.js'

const navegar = vi.fn()
vi.mock('react-router', async (original) => ({
  ...(await original()),
  useNavigate: () => navegar,
}))

vi.mock('../servicios/api.js', async (original) => {
  const real = await original()
  return {
    api: { pedirCodigoRecuperacion: vi.fn(), confirmarRecuperacion: vi.fn() },
    ErrorApi: real.ErrorApi,
  }
})

const MENSAJE = 'Si el correo está registrado, te enviamos un código. Revisa también la carpeta de spam.'

async function pasoUno(teclado) {
  await teclado.type(screen.getByLabelText(/correo/i), 'ana@bsp.com.co')
  await teclado.click(screen.getByRole('button', { name: /enviar código/i }))
}

async function llenarPasoDos(teclado, nueva = 'clave-nueva-1', repetida = nueva) {
  await teclado.type(screen.getByLabelText(/código/i), '123456')
  await teclado.type(screen.getByLabelText(/^contraseña nueva/i), nueva)
  await teclado.type(screen.getByLabelText(/repite/i), repetida)
}

describe('recuperar la contraseña', () => {
  beforeEach(() => {
    api.pedirCodigoRecuperacion.mockResolvedValue({ mensaje: MENSAJE })
    render(<MemoryRouter><RecuperarClave /></MemoryRouter>)
  })
  afterEach(() => { cleanup(); vi.clearAllMocks(); vi.useRealTimers() })

  it('lleva la marca: la «S» de SGIP, decorativa, con el nombre a la vista', () => {
    cleanup() // beforeEach ya la pintó, pero sin dar su container
    const { container } = render(<MemoryRouter><RecuperarClave /></MemoryRouter>)
    const s = container.querySelector('img[src="/marca/sgip-s.svg"]')
    expect(s).toHaveAttribute('alt', '')
    expect(within(s.closest('.marca-sgip')).getByText('SGIP')).toBeVisible()
  })

  it('el paso 1 envía el correo, muestra el mensaje del servidor y pasa al paso 2', async () => {
    const teclado = userEvent.setup()
    expect(screen.getByText('Escribe el correo con el que entras a SGIP.')).toBeInTheDocument()
    await pasoUno(teclado)
    expect(api.pedirCodigoRecuperacion).toHaveBeenCalledWith('ana@bsp.com.co')
    expect(await screen.findByText(MENSAJE)).toBeInTheDocument()
    expect(screen.getByLabelText(/código/i)).toBeInTheDocument()
    expect(screen.getByText('ana@bsp.com.co')).toBeInTheDocument()
  })

  it('el paso 2 deja volver a cambiar el correo', async () => {
    const teclado = userEvent.setup()
    await pasoUno(teclado)
    await teclado.click(await screen.findByRole('button', { name: /cambiar correo/i }))
    expect(screen.getByLabelText(/correo/i)).toHaveValue('ana@bsp.com.co')
  })

  it('el campo del código es numérico y se autocompleta desde el correo', async () => {
    await pasoUno(userEvent.setup())
    const codigo = await screen.findByLabelText(/código/i)
    expect(codigo).toHaveAttribute('inputmode', 'numeric')
    expect(codigo).toHaveAttribute('autocomplete', 'one-time-code')
  })

  it('las contraseñas distintas no se envían y se avisa', async () => {
    const teclado = userEvent.setup()
    await pasoUno(teclado)
    await screen.findByLabelText(/código/i)
    await llenarPasoDos(teclado, 'clave-nueva-1', 'clave-nueva-2')
    await teclado.click(screen.getByRole('button', { name: /cambiar contraseña/i }))
    expect(await screen.findByText('Las contraseñas no coinciden.')).toBeInTheDocument()
    expect(api.confirmarRecuperacion).not.toHaveBeenCalled()
  })

  it('un 400 muestra el detail del servidor', async () => {
    api.confirmarRecuperacion.mockRejectedValue(
      new ErrorApi(400, 'El código no es válido o ya venció. Pide uno nuevo.'))
    const teclado = userEvent.setup()
    await pasoUno(teclado)
    await screen.findByLabelText(/código/i)
    await llenarPasoDos(teclado)
    await teclado.click(screen.getByRole('button', { name: /cambiar contraseña/i }))
    expect(await screen.findByRole('alert'))
      .toHaveTextContent('El código no es válido o ya venció. Pide uno nuevo.')
    expect(navegar).not.toHaveBeenCalled()
  })

  it('al terminar vuelve al acceso con el aviso de éxito', async () => {
    api.confirmarRecuperacion.mockResolvedValue({ mensaje: 'Listo. Ya puedes entrar con tu contraseña nueva.' })
    const teclado = userEvent.setup()
    await pasoUno(teclado)
    await screen.findByLabelText(/código/i)
    await llenarPasoDos(teclado)
    await teclado.click(screen.getByRole('button', { name: /cambiar contraseña/i }))
    await waitFor(() => expect(api.confirmarRecuperacion).toHaveBeenCalledWith(
      { correo: 'ana@bsp.com.co', codigo: '123456', nueva: 'clave-nueva-1' }))
    await waitFor(() => expect(navegar).toHaveBeenCalledWith('/acceso', {
      replace: true,
      state: { aviso: 'Listo. Ya puedes entrar con tu contraseña nueva.' },
    }))
  })

  it('el aviso de éxito es el mensaje del servidor', async () => {
    api.confirmarRecuperacion.mockResolvedValue({ mensaje: 'Contraseña cambiada. Entra con la nueva.' })
    const teclado = userEvent.setup()
    await pasoUno(teclado)
    await screen.findByLabelText(/código/i)
    await llenarPasoDos(teclado)
    await teclado.click(screen.getByRole('button', { name: /cambiar contraseña/i }))
    await waitFor(() => expect(navegar).toHaveBeenCalledWith('/acceso', {
      replace: true,
      state: { aviso: 'Contraseña cambiada. Entra con la nueva.' },
    }))
  })

  it('si el servidor no manda mensaje, el aviso es el texto de respaldo', async () => {
    api.confirmarRecuperacion.mockResolvedValue({ mensaje: '' })
    const teclado = userEvent.setup()
    await pasoUno(teclado)
    await screen.findByLabelText(/código/i)
    await llenarPasoDos(teclado)
    await teclado.click(screen.getByRole('button', { name: /cambiar contraseña/i }))
    await waitFor(() => expect(navegar).toHaveBeenCalledWith('/acceso', {
      replace: true,
      state: { aviso: 'Listo. Ya puedes entrar con tu contraseña nueva.' },
    }))
  })

  it('las contraseñas admiten hasta 100 caracteres, como el servidor', async () => {
    const teclado = userEvent.setup()
    await pasoUno(teclado)
    await screen.findByLabelText(/código/i)
    expect(screen.getByLabelText(/^contraseña nueva/i)).toHaveAttribute('maxlength', '100')
    expect(screen.getByLabelText(/repite/i)).toHaveAttribute('maxlength', '100')
  })

  it('«Pedir otro código» espera 60 segundos', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    const teclado = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
    await pasoUno(teclado)
    const otro = await screen.findByRole('button', { name: /pedir otro código/i })
    expect(otro).toBeDisabled()
    await act(async () => { vi.advanceTimersByTime(59000) })
    expect(otro).toBeDisabled()
    await act(async () => { vi.advanceTimersByTime(1500) })
    expect(otro).toBeEnabled()
    await teclado.click(otro)
    expect(api.pedirCodigoRecuperacion).toHaveBeenCalledTimes(2)
    expect(screen.getByRole('button', { name: /pedir otro código/i })).toBeDisabled()
  })

  it('pegar el código con espacios no pierde dígitos', async () => {
    const teclado = userEvent.setup()
    await pasoUno(teclado)
    const codigo = await screen.findByLabelText(/código/i)
    await teclado.click(codigo)
    await teclado.paste('123 456')
    expect(codigo).toHaveValue('123456')
  })

  it('al cambiar el correo el foco vuelve al campo de correo', async () => {
    const teclado = userEvent.setup()
    await pasoUno(teclado)
    await teclado.click(await screen.findByRole('button', { name: /cambiar correo/i }))
    expect(screen.getByLabelText(/correo/i)).toHaveFocus()
  })

  it('el campo del código queda descrito por el mensaje del servidor', async () => {
    await pasoUno(userEvent.setup())
    const codigo = await screen.findByLabelText(/código/i)
    const ids = codigo.getAttribute('aria-describedby').split(' ')
    const textos = ids.map((id) => document.getElementById(id)?.textContent ?? '')
    expect(textos.join(' ')).toContain(MENSAJE)
  })

  it('el temporizador de 60 s no sigue vivo al salir de la pantalla', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    const teclado = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
    await pasoUno(teclado)
    await screen.findByRole('button', { name: /pedir otro código/i })
    expect(vi.getTimerCount()).toBeGreaterThan(0)
    cleanup()
    expect(vi.getTimerCount()).toBe(0)
  })

  it('la tarjeta del correo lleva su clase propia para no afectar a otras pantallas', async () => {
    await pasoUno(userEvent.setup())
    const tarjeta = (await screen.findByText('ana@bsp.com.co')).closest('.acceso-cuenta')
    expect(tarjeta).toHaveClass('acceso-cuenta--correo')
  })
})
