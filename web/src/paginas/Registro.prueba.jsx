/**
 * Pantalla /registro · cualquiera crea la cuenta de su negocio.
 *
 * Lo que se cuida: que se mande justo lo que el servidor pide, que cada error se diga junto a lo que hay que
 * corregir sin perder lo escrito, y que al terminar no quede nada de quien usó antes este navegador.
 */
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation, useNavigate } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import App from '../App.jsx'
import Registro from './Registro.jsx'
import { PANEL_VACIO } from '../prueba/panel.js'
import { api, ErrorApi } from '../servicios/api.js'
import { obtenerEmpresaActual, vaciarEmpresaActual } from '../servicios/empresaActual.js'
import { estadoDelLogo, guardarLogo, vaciarLogo } from '../servicios/logoEnMemoria.js'
import { leerSesion } from '../servicios/sesion.js'
import { guardarVentaPendiente, leerVentaPendiente } from '../servicios/ventaPendiente.js'
import { TERMINOS } from './publico/terminos.js'

vi.mock('../servicios/api.js', async (original) => {
  // El mismo objeto `api`, no una copia: `empresaActual.js` se carga con el módulo real y guarda esa referencia.
  const real = await original()
  Object.assign(real.api, { registrar: vi.fn(), panel: vi.fn(), informe: vi.fn(), empresa: vi.fn() })
  return real
})

const SESION = {
  token: 'abc', usuarioId: 31, nombre: 'Ana Ruiz', correo: 'ana@tienda.co', rol: 'ADMINISTRADOR', debeCambiarClave: false,
}
const BIEN = {
  'Nombre del negocio': 'Tienda Ana', 'Número': '900.123.456', 'Ciudad (opcional)': 'Bucaramanga',
  'Teléfono (opcional)': '6076111111', 'Tu nombre': 'Ana Ruiz', 'Correo': 'ana@tienda.co',
  'Contraseña': 'clave-segura', 'Repite la contraseña': 'clave-segura',
}

function Llegada() {
  const { pathname, state } = useLocation()
  return <p>{`llegó a ${pathname} con ${JSON.stringify(state)}`}</p>
}
function pintar() {
  return render(
    <MemoryRouter initialEntries={['/registro']}>
      <Routes>
        <Route path="/registro" element={<Registro />} />
        <Route path="*" element={<Llegada />} />
      </Routes>
    </MemoryRouter>,
  )
}

const campo = (nombre) => screen.getByLabelText(nombre)
const casilla = () => screen.getByRole('checkbox', { name: /^Acepto los términos de uso y la política de datos/ })
const boton = () => screen.getByRole('button', { name: 'Crear mi cuenta' })

/** Llena todo bien, salvo lo que se cambie; `terminos: false` deja la casilla sin marcar. */
function llenar(cambios = {}, { terminos = true } = {}) {
  for (const [nombre, valor] of Object.entries({ ...BIEN, ...cambios })) {
    fireEvent.change(campo(nombre), { target: { value: valor } })
  }
  if (casilla().checked !== terminos) fireEvent.click(casilla())
}
async function enviar(cambios, opciones) {
  llenar(cambios, opciones)
  await userEvent.click(boton())
}
/** El motivo que se lee junto a un control, por su descripción accesible. */
const seLee = (control, texto) => {
  expect(control).toHaveAttribute('aria-invalid', 'true')
  expect(control).toHaveAccessibleDescription(texto)
}

beforeEach(() => {
  vi.resetAllMocks()
  sessionStorage.clear()
  vaciarEmpresaActual()
  vaciarLogo()
  // Lo que el armazón pida por su cuenta (el contador de la prueba) no llega a ninguna red.
  global.fetch = vi.fn().mockRejectedValue(new TypeError('Failed to fetch'))
  api.registrar.mockResolvedValue(SESION)
  api.panel.mockResolvedValue(PANEL_VACIO)
  api.informe.mockResolvedValue({ totales: { neto: 0 } })
  api.empresa.mockRejectedValue(new Error('sin datos'))
})

describe('la pantalla', () => {
  it('tiene un solo h1, dos grupos con su nombre y su propio título de pestaña', () => {
    const { unmount } = pintar()
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1)
    expect(screen.getByRole('heading', { level: 1, name: 'Crea tu cuenta gratis' })).toBeInTheDocument()
    expect(screen.getByText('30 días con todo incluido. Sin tarjeta.')).toBeInTheDocument()
    const negocio = screen.getByRole('group', { name: 'Tu negocio' })
    expect(within(negocio).getByLabelText('Documento')).toHaveValue('NIT')
    const cuenta = screen.getByRole('group', { name: 'Tu cuenta de administrador' })
    expect(within(cuenta).getByLabelText('Contraseña')).toHaveAccessibleDescription('Al menos 8 caracteres.')
    expect(document.title).toBe('Crea tu cuenta · SGIP')
    unmount()
    expect(document.title).toBe('SGIP')
  })

  it('lleva la marca: la «S» de SGIP, decorativa, con el nombre a la vista', () => {
    const { container } = pintar()
    const s = container.querySelector('img[src="/marca/sgip-s.svg"]')
    expect(s).toHaveAttribute('alt', '')
    expect(within(s.closest('.marca-sgip')).getByText('SGIP')).toBeVisible()
  })

  it('en el HTML el panel de marca va antes que el formulario, en el mismo orden en que se ven', () => {
    const { container } = pintar()
    const panel = container.querySelector('.acceso-marca')
    const formulario = container.querySelector('.acceso-formulario')
    expect(panel.compareDocumentPosition(formulario) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('los términos se abren en otra pestaña, y el enlace lo dice', () => {
    pintar()
    const enlace = screen.getByRole('link', { name: 'términos de uso y la política de datos (se abre en otra pestaña)' })
    expect(enlace).toHaveAttribute('href', '/terminos')
    expect(enlace).toHaveAttribute('target', '_blank')
    expect(enlace.getAttribute('rel')).toMatch(/noopener/)
  })

  it('quien ya tiene cuenta puede ir a iniciar sesión', () => {
    pintar()
    expect(screen.getByRole('link', { name: 'Inicia sesión' })).toHaveAttribute('href', '/acceso')
  })
})

describe('lo que se envía', () => {
  it('manda exactamente lo que pide el servidor, sin la repetición de la clave', async () => {
    pintar()
    await enviar({ 'Nombre del negocio': ' Tienda Ana ', 'Ciudad (opcional)': ' Bucaramanga ', 'Tu nombre': ' Ana Ruiz ' })
    expect(api.registrar.mock.calls).toHaveLength(1)
    expect(api.registrar.mock.calls[0]).toStrictEqual([{
      razonSocial: 'Tienda Ana', tipoDocumento: 'NIT', nit: '900123456', ciudad: 'Bucaramanga', telefono: '6076111111',
      nombre: 'Ana Ruiz', correo: 'ana@tienda.co', clave: 'clave-segura', terminosVersion: TERMINOS.version,
    }])
  })

  it('la ciudad y el teléfono en blanco van nulos, y la contraseña va tal como se escribió', async () => {
    pintar()
    fireEvent.change(campo('Documento'), { target: { value: 'CC' } })
    await enviar({
      'Ciudad (opcional)': '   ', 'Teléfono (opcional)': '', 'Contraseña': ' clave con espacios ', 'Repite la contraseña': ' clave con espacios ',
    })
    expect(api.registrar.mock.calls[0][0]).toMatchObject({
      ciudad: null, telefono: null, tipoDocumento: 'CC', clave: ' clave con espacios ',
    })
  })

  it('un espacio duro o invisible en los bordes del correo, de pegarlo, se quita antes de enviar', async () => {
    pintar()
    const duro = String.fromCharCode(0xa0)
    const invisible = String.fromCharCode(0xfeff)
    await enviar({ 'Correo': `${duro}ana@tienda.co${invisible}` })
    expect(api.registrar.mock.calls[0][0].correo).toBe('ana@tienda.co')
  })
})

describe('la validación en la pantalla', () => {
  it('vacío no llama al servidor, dice el motivo en cada obligatorio y lleva el foco al primero', async () => {
    pintar()
    await userEvent.click(boton())
    expect(api.registrar).not.toHaveBeenCalled()
    seLee(campo('Nombre del negocio'), 'Escribe el nombre del negocio.')
    seLee(campo('Número'), 'Escribe el número del documento.')
    seLee(campo('Tu nombre'), 'Escribe tu nombre.')
    seLee(campo('Correo'), 'Escribe tu correo.')
    seLee(campo('Contraseña'), 'Escribe una contraseña.')
    seLee(campo('Repite la contraseña'), 'Escribe otra vez la contraseña.')
    seLee(casilla(), 'Para crear tu cuenta tienes que aceptar los términos.')
    expect(campo('Ciudad (opcional)')).not.toHaveAttribute('aria-invalid')
    expect(campo('Teléfono (opcional)')).not.toHaveAttribute('aria-invalid')
    expect(campo('Nombre del negocio')).toHaveFocus()
  })

  it('antes de enviar no reclama nada', () => {
    pintar()
    fireEvent.change(campo('Correo'), { target: { value: 'juan@' } })
    expect(campo('Correo')).not.toHaveAttribute('aria-invalid')
  })

  it.each([
    ['Correo', 'juan@gmail', 'Escribe un correo completo, como nombre@tienda.com.'],
    ['Correo', 'juan@gmail.c', 'Escribe un correo completo, como nombre@tienda.com.'],
    ['Correo', 'juan..perez@gmail.com', 'Escribe un correo completo, como nombre@tienda.com.'],
    ['Correo', `${'a'.repeat(60)}@${'b'.repeat(57)}.com`, 'El correo no puede pasar de 120 caracteres.'],
    ['Número', '900123456-1', 'Escribe solo el número, sin el dígito de verificación.'],
    ['Número', '1234', 'El número debe tener solo dígitos, entre 5 y 15.'],
    ['Número', '1'.repeat(16), 'El número debe tener solo dígitos, entre 5 y 15.'],
    ['Número', '90012A456', 'El número debe tener solo dígitos, entre 5 y 15.'],
    ['Nombre del negocio', 'a'.repeat(161), 'El nombre del negocio no puede pasar de 160 caracteres.'],
    ['Nombre del negocio', '   ', 'Escribe el nombre del negocio.'],
    ['Ciudad (opcional)', 'a'.repeat(81), 'La ciudad no puede pasar de 80 caracteres.'],
    ['Teléfono (opcional)', '3'.repeat(21), 'El teléfono no puede pasar de 20 caracteres.'],
    ['Tu nombre', 'a'.repeat(121), 'Tu nombre no puede pasar de 120 caracteres.'],
    ['Contraseña', '1234567', 'La contraseña debe tener al menos 8 caracteres.'],
    ['Contraseña', ' '.repeat(8), 'Escribe una contraseña.'],
    ['Contraseña', 'a'.repeat(101), 'La contraseña no puede pasar de 100 caracteres.'],
    ['Repite la contraseña', 'otra-clave', 'Las contraseñas no coinciden.'],
  ])('%s = «%s»: lo marca, lo enfoca y no envía', async (nombre, valor, motivo) => {
    pintar()
    const cambios = { [nombre]: valor }
    if (nombre === 'Contraseña') cambios['Repite la contraseña'] = valor
    await enviar(cambios)
    seLee(campo(nombre), motivo)
    expect(campo(nombre)).toHaveFocus()
    expect(document.querySelectorAll('[aria-invalid="true"]')).toHaveLength(1)
    expect(api.registrar).not.toHaveBeenCalled()
  })

  it('sin aceptar los términos no envía, y el motivo se quita al aceptarlos', async () => {
    pintar()
    await enviar({}, { terminos: false })
    seLee(casilla(), 'Para crear tu cuenta tienes que aceptar los términos.')
    expect(casilla()).toHaveFocus()
    expect(api.registrar).not.toHaveBeenCalled()
    await userEvent.click(casilla())
    expect(casilla()).not.toHaveAttribute('aria-invalid')
  })
})

describe('lo que responde el servidor', () => {
  it.each([
    [409, 'urn:sgip:nit-repetido', 'Ya hay un negocio registrado con ese número de documento.'],
    [400, 'urn:sgip:empresa:documento-invalido', 'El número de documento debe tener solo dígitos.'],
  ])('%s %s marca el documento', async (estado, tipo, texto) => {
    api.registrar.mockRejectedValue(new ErrorApi(estado, texto, tipo))
    pintar()
    await enviar()
    await waitFor(() => expect(campo('Número')).toHaveFocus())
    seLee(campo('Número'), texto)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('el correo repetido se marca y ofrece «Iniciar sesión»; al corregirlo se puede volver a enviar', async () => {
    api.registrar.mockRejectedValueOnce(
      new ErrorApi(409, 'Ese correo ya tiene una cuenta. Inicia sesión o recupera tu contraseña.', 'urn:sgip:correo-repetido'))
    pintar()
    await enviar()
    await waitFor(() => expect(campo('Correo')).toHaveFocus())
    seLee(campo('Correo'), /^Ese correo ya tiene una cuenta\./)
    expect(screen.getByRole('link', { name: 'Iniciar sesión' })).toHaveAttribute('href', '/acceso')
    fireEvent.change(campo('Correo'), { target: { value: 'otra@tienda.co' } })
    expect(campo('Correo')).not.toHaveAttribute('aria-invalid')
    expect(screen.queryByRole('link', { name: 'Iniciar sesión' })).not.toBeInTheDocument()
    await userEvent.click(boton())
    expect(api.registrar).toHaveBeenCalledTimes(2)
  })

  it.each([
    ['429', new ErrorApi(429, 'Hiciste muchos intentos de registro.', 'urn:sgip:registro:limite'), 'Hiciste muchos intentos de registro.', false],
    ['los términos cambiaron', new ErrorApi(400, 'Los términos cambiaron.', 'urn:sgip:registro:terminos'), 'Los términos cambiaron.', false],
    ['un 400 de validación', new ErrorApi(400, 'correo: Escribe un correo completo', 'about:blank'), 'correo: Escribe un correo completo', false],
    // El duplicado que solo vio la base: otro registro con el mismo correo o documento terminó primero.
    ['un 409 de dato repetido', new ErrorApi(409, 'Ya existe un registro con esos datos.', 'urn:sgip:dato-repetido'), 'Ya existe un registro con esos datos.', true],
    // Un interbloqueo o una espera agotada: no hay ninguna cuenta con la que entrar.
    ['un 409 sin type', new ErrorApi(409, 'Otra persona estaba guardando estos datos al mismo tiempo. Vuelve a intentarlo.'), 'Vuelve a intentarlo.', false],
    ['un 409 about:blank', new ErrorApi(409, 'Vuelve a intentarlo.', 'about:blank'), 'Vuelve a intentarlo.', false],
    ['un fallo del servidor (500)', new ErrorApi(500, 'No se pudo completar la operación.'), 'No se pudo completar la operación.', false],
    ['sin conexión', new TypeError('Failed to fetch'), 'No se pudo conectar con el servidor.', false],
  ])('%s sale arriba, con el foco en el aviso', async (_, error, texto, ofreceEntrar) => {
    api.registrar.mockRejectedValue(error)
    pintar()
    await enviar()
    const aviso = await screen.findByRole('alert')
    expect(aviso).toHaveTextContent(texto)
    expect(aviso.parentElement).toHaveFocus()
    expect(document.querySelector('[aria-invalid="true"]')).toBeNull()
    expect(within(aviso).queryAllByRole('link', { name: 'Iniciar sesión' })).toHaveLength(ofreceEntrar ? 1 : 0)
  })

  it('un error no borra nada de lo escrito, tampoco las contraseñas, y deja reintentar', async () => {
    api.registrar.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    pintar()
    await enviar()
    await screen.findByRole('alert')
    for (const [nombre, valor] of Object.entries(BIEN)) expect(campo(nombre)).toHaveValue(valor)
    expect(casilla()).toBeChecked()
    await userEvent.click(boton())
    expect(api.registrar).toHaveBeenCalledTimes(2)
  })

  it('dos clics crean una sola cuenta, y el botón dice que está en eso', async () => {
    let responder
    api.registrar.mockReturnValue(new Promise((r) => { responder = r }))
    pintar()
    llenar()
    const formulario = boton().closest('form')
    // Dos envíos en el mismo instante, antes de que React vuelva a pintar el botón deshabilitado.
    act(() => { fireEvent.submit(formulario); fireEvent.submit(formulario) })
    expect(screen.getByRole('button', { name: 'Creando tu cuenta…' })).toBeDisabled()
    expect(api.registrar).toHaveBeenCalledTimes(1)
    await act(async () => { responder(SESION) })
  })
})

describe('al terminar', () => {
  const sembrarLoDeOtraPersona = async () => {
    guardarVentaPendiente({ clave: 'k', cuerpo: { claveIdempotencia: 'k' }, motivos: [] })
    guardarLogo({ usuarioId: 31, promesa: Promise.resolve(null), url: null })
    api.empresa.mockResolvedValue({ nombreComercial: 'La de antes' })
    await obtenerEmpresaActual(31)
    api.empresa.mockClear()
  }
  const quedaLoDeOtraPersona = async () => {
    await obtenerEmpresaActual(31)
    return { venta: leerVentaPendiente() !== null, logo: estadoDelLogo().promesa !== null, empresa: api.empresa.mock.calls.length === 0 }
  }

  it('guarda la sesión sin el token y va al panel con la bienvenida', async () => {
    pintar()
    await enviar()
    expect(await screen.findByText('llegó a /panel con {"bienvenida":true}')).toBeInTheDocument()
    expect(leerSesion()).toEqual({ ...SESION, token: undefined })
    expect(leerSesion()).not.toHaveProperty('token')
  })

  it('la clave no se guarda en el navegador, ni al terminar bien ni tras un error', async () => {
    const guardado = () => JSON.stringify([{ ...sessionStorage }, { ...localStorage }])
    api.registrar.mockRejectedValueOnce(new ErrorApi(500, 'No se pudo completar la operación.'))
    pintar()
    await enviar()
    await screen.findByRole('alert')
    expect(guardado()).not.toContain('clave-segura')
    await userEvent.click(boton())
    await screen.findByText(/llegó a \/panel/)
    expect(guardado()).toContain('ana@tienda.co')
    expect(guardado()).not.toContain('clave-segura')
  })

  it('al terminar bien no pinta ningún motivo de error, ni por un instante', async () => {
    const { container } = pintar()
    llenar()
    // El enrutador cambia de página en una transición: entre vaciar las claves y salir hay una pintada de más.
    const pintado = []
    const anotar = (cambios) => cambios.forEach((c) => pintado.push(c.target.textContent, ...[...c.addedNodes].map((n) => n.textContent)))
    const observador = new MutationObserver(anotar)
    observador.observe(container, { childList: true, characterData: true, subtree: true })
    await userEvent.click(boton())
    await screen.findByText(/llegó a \/panel/)
    anotar(observador.takeRecords())
    observador.disconnect()
    expect(pintado).toContain('Creando tu cuenta…')
    expect(pintado.filter((t) => /Escribe una contraseña|Escribe otra vez/.test(t))).toEqual([])
  })

  it('no queda nada de quien usó antes el navegador: ni venta pendiente, ni logo, ni empresa', async () => {
    await sembrarLoDeOtraPersona()
    pintar()
    await enviar()
    await screen.findByText(/llegó a \/panel/)
    expect(await quedaLoDeOtraPersona()).toEqual({ venta: false, logo: false, empresa: false })
  })

  it('si el registro no termina, lo que había no se toca', async () => {
    await sembrarLoDeOtraPersona()
    api.registrar.mockRejectedValue(new ErrorApi(429, 'Espera una hora.', 'urn:sgip:registro:limite'))
    pintar()
    await enviar()
    await screen.findByRole('alert')
    expect(await quedaLoDeOtraPersona()).toEqual({ venta: true, logo: true, empresa: true })
  })

  it('en la aplicación real, la bienvenida se ve en el panel y «atrás» no vuelve al formulario', async () => {
    let atras
    function Atras() {
      const navegar = useNavigate()
      atras = () => navegar(-1)
      return null
    }
    render(<MemoryRouter initialEntries={['/terminos', '/registro']} initialIndex={1}><Atras /><App /></MemoryRouter>)
    await enviar()
    expect(await screen.findByText('Tu cuenta quedó lista. Tienes todo SGIP gratis por 30 días.')).toBeInTheDocument()
    expect(await screen.findByRole('region', { name: 'Indicadores' })).toBeInTheDocument()
    expect(screen.getByText('Tu cuenta quedó lista. Tienes todo SGIP gratis por 30 días.')).toBeInTheDocument()
    act(() => atras())
    expect(await screen.findByRole('heading', { level: 1, name: 'Términos de uso y política de datos' })).toBeInTheDocument()
  })
})
