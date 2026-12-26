/**
 * El botón oficial de Google. Lo que se cuida: sin ID de cliente no hay botón ni script (un botón que falla es peor
 * que ninguno), el texto dice lo que hace cada pantalla y el tema sigue al de SGIP sin recolorear el botón.
 */
import { act, render, screen, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const SCRIPT = 'https://accounts.google.com/gsi/client'
const scripts = () => document.querySelectorAll(`script[src="${SCRIPT}"]`)

let BotonGoogle
let id
beforeEach(async () => {
  // La configuración y el script se recuerdan por carga del módulo: cada prueba empieza de cero.
  vi.resetModules()
  BotonGoogle = (await import('./BotonGoogle.jsx')).default
  global.fetch = vi.fn()
  delete window.google
  scripts().forEach((s) => s.remove())
  document.documentElement.removeAttribute('data-tema')
  id = {
    initialize: vi.fn(),
    renderButton: vi.fn((contenedor) => {
      const falso = document.createElement('div')
      falso.textContent = 'Botón de Google'
      contenedor.appendChild(falso)
    }),
  }
})
afterEach(() => {
  delete window.google
  scripts().forEach((s) => s.remove())
  document.documentElement.removeAttribute('data-tema')
})

const conClienteId = (clienteId) => global.fetch.mockResolvedValue({
  ok: true, status: 200, json: async () => ({ clienteId }),
})

/** Espera a que el botón pida el script y lo «carga» con el `window.google` simulado. */
async function cargarScript() {
  await waitFor(() => expect(scripts()).toHaveLength(1))
  window.google = { accounts: { id } }
  act(() => { scripts()[0].dispatchEvent(new Event('load')) })
  await waitFor(() => expect(id.renderButton).toHaveBeenCalled())
}

describe('BotonGoogle', () => {
  it('sin ID de cliente no pinta nada y no inyecta el script', async () => {
    conClienteId(null)
    const { container } = render(<BotonGoogle accion="ingreso" alRecibir={vi.fn()} />)
    await waitFor(() => expect(global.fetch).toHaveBeenCalledTimes(1))
    await act(async () => {})
    expect(container).toBeEmptyDOMElement()
    expect(scripts()).toHaveLength(0)
  })

  it('con ID inyecta el script una vez y pinta «Iniciar sesión con Google» en español, bajo el divisor «o»', async () => {
    conClienteId('id-de-prueba')
    render(<BotonGoogle accion="ingreso" alRecibir={vi.fn()} />)
    await cargarScript()
    expect(scripts()).toHaveLength(1)
    expect(id.initialize).toHaveBeenCalledTimes(1)
    expect(id.initialize.mock.calls[0][0]).toMatchObject({ client_id: 'id-de-prueba' })
    const [contenedor, opciones] = id.renderButton.mock.calls[0]
    expect(opciones).toMatchObject({ text: 'signin_with', locale: 'es', theme: 'outline' })
    // Google pide el ancho en píxeles y no admite más de 400.
    expect(typeof opciones.width).toBe('number')
    expect(opciones.width).toBeGreaterThanOrEqual(200)
    expect(opciones.width).toBeLessThanOrEqual(400)
    const divisor = screen.getByText('o')
    expect(divisor.compareDocumentPosition(contenedor) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('el divisor se anuncia como separador «o»', async () => {
    conClienteId('id-de-prueba')
    render(<BotonGoogle accion="ingreso" alRecibir={vi.fn()} />)
    await cargarScript()
    expect(screen.getByRole('separator', { name: 'o' })).toBeInTheDocument()
  })

  it('inicializa Google una sola vez por carga, y la credencial llega al botón que está en pantalla', async () => {
    conClienteId('id-de-prueba')
    const primero = vi.fn()
    const { unmount } = render(<BotonGoogle accion="ingreso" alRecibir={primero} />)
    await cargarScript()
    unmount()
    // Del acceso al registro: otro botón, la misma página y el mismo script.
    const segundo = vi.fn()
    render(<BotonGoogle accion="registro" alRecibir={segundo} />)
    await waitFor(() => expect(id.renderButton).toHaveBeenCalledTimes(2))
    expect(id.initialize).toHaveBeenCalledTimes(1)
    act(() => { id.initialize.mock.calls[0][0].callback({ credential: 'cred-de-google' }) })
    expect(segundo).toHaveBeenCalledWith('cred-de-google')
    expect(primero).not.toHaveBeenCalled()
  })

  it('en el registro dice «Registrarse con Google», y el divisor puede ir debajo', async () => {
    conClienteId('id-de-prueba')
    render(<BotonGoogle accion="registro" divisor="abajo" alRecibir={vi.fn()} />)
    await cargarScript()
    const [contenedor, opciones] = id.renderButton.mock.calls[0]
    expect(opciones.text).toBe('signup_with')
    expect(screen.getByText('o').compareDocumentPosition(contenedor) & Node.DOCUMENT_POSITION_PRECEDING).toBeTruthy()
  })

  it('en el tema oscuro usa el botón oscuro oficial', async () => {
    document.documentElement.setAttribute('data-tema', 'oscuro')
    conClienteId('id-de-prueba')
    render(<BotonGoogle accion="ingreso" alRecibir={vi.fn()} />)
    await cargarScript()
    expect(id.renderButton.mock.calls[0][1].theme).toBe('filled_black')
  })

  it('entrega a la pantalla la credencial que devuelve Google', async () => {
    conClienteId('id-de-prueba')
    const alRecibir = vi.fn()
    render(<BotonGoogle accion="ingreso" alRecibir={alRecibir} />)
    await cargarScript()
    act(() => { id.initialize.mock.calls[0][0].callback({ credential: 'cred-de-google' }) })
    expect(alRecibir).toHaveBeenCalledWith('cred-de-google')
  })

  it('si el script de Google falla no pinta nada', async () => {
    conClienteId('id-de-prueba')
    const { container } = render(<BotonGoogle accion="ingreso" alRecibir={vi.fn()} />)
    await waitFor(() => expect(scripts()).toHaveLength(1))
    await act(async () => { scripts()[0].dispatchEvent(new Event('error')) })
    expect(container).toBeEmptyDOMElement()
    expect(id.renderButton).not.toHaveBeenCalled()
  })

  it('si la configuración no llega no pinta nada', async () => {
    global.fetch.mockRejectedValue(new TypeError('Failed to fetch'))
    const { container } = render(<BotonGoogle accion="ingreso" alRecibir={vi.fn()} />)
    await waitFor(() => expect(global.fetch).toHaveBeenCalled())
    await act(async () => {})
    expect(container).toBeEmptyDOMElement()
    expect(scripts()).toHaveLength(0)
  })
})
