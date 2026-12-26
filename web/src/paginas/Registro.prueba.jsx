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
  Object.assign(real.api, {
    registrar: vi.fn(), panel: vi.fn(), informe: vi.fn(), empresa: vi.fn(), entrarConGoogle: vi.fn(), registrarConGoogle: vi.fn(),
  })
  return real
})

// El botón real depende de la configuración y del script de Google; aquí basta uno que entregue una credencial.
vi.mock('../componentes/comun/BotonGoogle.jsx', () => ({
  default: ({ accion, alRecibir }) => (
    <button type="button" data-accion={accion} onClick={() => alRecibir('cred-prueba')}>Cuenta de prueba</button>
  ),
}))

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
/** El estado de la navegación de la página en la que se está, para ver que el de Google se limpia. */
function EstadoDeLaNavegacion() {
  const { pathname, state } = useLocation()
  return <output data-prueba="estado">{`${pathname} ${JSON.stringify(state)}`}</output>
}
function pintar(estado) {
  return render(
    <MemoryRouter initialEntries={[estado === undefined ? '/registro' : { pathname: '/registro', state: estado }]}>
      <Routes>
        <Route path="/registro" element={<><Registro /><EstadoDeLaNavegacion /></>} />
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

describe('con Google', () => {
  const GOOGLE = { credencial: 'cred-prueba', correo: 'ana@gmail.com', nombre: 'Ana Ruiz' }
  const SIN_CUENTA = 'Aún no tienes un negocio creado con esta cuenta de Google.'
  const CON_CLAVE = 'Ese correo ya tiene una cuenta con contraseña. Entra con tu correo y tu contraseña.'
  const NEGOCIO = {
    'Nombre del negocio': 'Tienda Ana', 'Número': '900.123.456', 'Ciudad (opcional)': 'Bucaramanga',
    'Teléfono (opcional)': '6076111111',
  }
  const error = (estado, texto, codigo, extra = {}) =>
    new ErrorApi(estado, texto, undefined, 'x', codigo, { detail: texto, codigo, ...extra })
  const sinCuenta = (correo = 'ana@gmail.com', nombre = 'Ana Ruiz') => error(404, SIN_CUENTA, 'SIN_CUENTA', { correo, nombre })
  const conClave = () => error(409, CON_CLAVE, 'CUENTA_CON_CLAVE')
  const botonGoogle = () => screen.queryByRole('button', { name: 'Cuenta de prueba' })
  const cuentaDeGoogle = () => screen.queryByText('Tu cuenta de Google: ana@gmail.com')
  const llenarNegocio = (cambios = {}) => {
    for (const [nombre, valor] of Object.entries({ ...NEGOCIO, ...cambios })) {
      fireEvent.change(campo(nombre), { target: { value: valor } })
    }
    if (!casilla().checked) fireEvent.click(casilla())
  }
  const enviarGoogle = async (cambios) => {
    llenarNegocio(cambios)
    await userEvent.click(boton())
  }
  const enModoNormal = () => {
    expect(cuentaDeGoogle()).not.toBeInTheDocument()
    expect(campo('Correo')).toBeInTheDocument()
    expect(campo('Contraseña')).toBeInTheDocument()
    expect(campo('Repite la contraseña')).toBeInTheDocument()
    expect(document.querySelector('[aria-invalid="true"]')).toBeNull()
  }

  beforeEach(() => {
    api.registrarConGoogle.mockResolvedValue(SESION)
    api.entrarConGoogle.mockRejectedValue(sinCuenta())
  })

  describe('el modo Google, al llegar con state.google', () => {
    it('muestra la cuenta como texto fijo, sin correo ni contraseñas, y el nombre prellenado', () => {
      pintar({ google: GOOGLE })
      expect(cuentaDeGoogle()).toBeInTheDocument()
      expect(cuentaDeGoogle().closest('.acceso-cuenta')).toHaveClass('acceso-cuenta--correo')
      expect(screen.queryByLabelText('Correo')).not.toBeInTheDocument()
      expect(screen.queryByLabelText('Contraseña')).not.toBeInTheDocument()
      expect(screen.queryByLabelText('Repite la contraseña')).not.toBeInTheDocument()
      expect(campo('Tu nombre')).toHaveValue('Ana Ruiz')
      expect(screen.getByRole('button', { name: 'Usar otro correo' })).toBeInTheDocument()
      // Ya se eligió la cuenta: el botón de Google no se vuelve a ofrecer.
      expect(botonGoogle()).not.toBeInTheDocument()
    })

    it('la fila de la cuenta ocupa el sitio del botón de Google, arriba del formulario', () => {
      pintar({ google: GOOGLE })
      // Quien elige su cuenta ve de inmediato, donde estaba el botón, que quedó elegida.
      expect(cuentaDeGoogle().compareDocumentPosition(campo('Nombre del negocio')) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    })

    it('state.google se limpia tras leerse, y el modo se queda', async () => {
      pintar({ google: GOOGLE })
      await waitFor(() => expect(document.querySelector('[data-prueba="estado"]')).toHaveTextContent('/registro null'))
      expect(cuentaDeGoogle()).toBeInTheDocument()
    })

    it('un state.google sin credencial no cuenta: queda el formulario normal', () => {
      pintar({ google: { correo: 'ana@gmail.com' } })
      enModoNormal()
    })

    it('enviar llama a /auth/registro/google con la credencial, sin correo ni clave, y va al panel con la bienvenida', async () => {
      pintar({ google: GOOGLE })
      await enviarGoogle()
      expect(api.registrar).not.toHaveBeenCalled()
      expect(api.registrarConGoogle.mock.calls).toHaveLength(1)
      expect(api.registrarConGoogle.mock.calls[0]).toStrictEqual([{
        credencial: 'cred-prueba', razonSocial: 'Tienda Ana', tipoDocumento: 'NIT', nit: '900123456', ciudad: 'Bucaramanga',
        telefono: '6076111111', nombre: 'Ana Ruiz', terminosVersion: TERMINOS.version,
      }])
      expect(await screen.findByText('llegó a /panel con {"bienvenida":true}')).toBeInTheDocument()
      expect(leerSesion()).toEqual({ ...SESION, token: undefined })
    })

    it('vacío no pide correo ni contraseñas: solo lo del negocio, el nombre y los términos', async () => {
      pintar({ google: { ...GOOGLE, nombre: '' } })
      await userEvent.click(boton())
      expect(api.registrarConGoogle).not.toHaveBeenCalled()
      seLee(campo('Nombre del negocio'), 'Escribe el nombre del negocio.')
      seLee(campo('Tu nombre'), 'Escribe tu nombre.')
      seLee(casilla(), 'Para crear tu cuenta tienes que aceptar los términos.')
      expect(document.querySelectorAll('[aria-invalid="true"]')).toHaveLength(4)
    })

    it('«Usar otro correo» sale del modo: vuelven el correo, las contraseñas y el botón de Google, sin marcas rojas', async () => {
      pintar({ google: GOOGLE })
      await userEvent.click(boton())
      await userEvent.click(screen.getByRole('button', { name: 'Usar otro correo' }))
      enModoNormal()
      expect(campo('Correo')).toHaveValue('')
      // El foco no se pierde con la fila que desaparece: va al campo que aparece en su lugar.
      expect(campo('Correo')).toHaveFocus()
      expect(campo('Tu nombre')).toHaveValue('Ana Ruiz')
      expect(botonGoogle()).toBeInTheDocument()
      llenar()
      await userEvent.click(boton())
      expect(api.registrar).toHaveBeenCalledTimes(1)
      expect(api.registrarConGoogle).not.toHaveBeenCalled()
    })

    it('«Usar otro correo» se lleva el aviso de la cuenta que se deja', async () => {
      api.registrarConGoogle.mockRejectedValue(conClave())
      pintar({ google: GOOGLE })
      await enviarGoogle()
      expect(await screen.findByRole('alert')).toHaveTextContent(CON_CLAVE)
      await userEvent.click(screen.getByRole('button', { name: 'Usar otro correo' }))
      expect(screen.queryByText(CON_CLAVE, { exact: false })).not.toBeInTheDocument()
      enModoNormal()
      expect(campo('Correo')).toHaveFocus()
    })
  })

  describe('el botón de Google en el registro', () => {
    it('es el de registro y va arriba del formulario', () => {
      pintar()
      expect(botonGoogle()).toHaveAttribute('data-accion', 'registro')
      expect(botonGoogle().compareDocumentPosition(campo('Nombre del negocio')) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    })

    it('si la cuenta ya existe, entra a su inicio sin la bienvenida y sin nada de quien usó antes el navegador', async () => {
      guardarVentaPendiente({ clave: 'k', cuerpo: { claveIdempotencia: 'k' }, motivos: [] })
      api.entrarConGoogle.mockResolvedValue({ ...SESION, rol: 'ADMINISTRADOR' })
      pintar()
      await userEvent.click(botonGoogle())
      expect(api.entrarConGoogle).toHaveBeenCalledWith('cred-prueba')
      expect(await screen.findByText('llegó a /panel con null')).toBeInTheDocument()
      expect(leerSesion()).toEqual({ ...SESION, token: undefined })
      expect(leerVentaPendiente()).toBeNull()
    })

    it('un vendedor que ya tiene cuenta va a la caja', async () => {
      api.entrarConGoogle.mockResolvedValue({ ...SESION, rol: 'VENDEDOR' })
      pintar()
      await userEvent.click(botonGoogle())
      expect(await screen.findByText('llegó a /caja con null')).toBeInTheDocument()
    })

    it('sin cuenta pasa al modo Google con lo que mandó el servidor, y luego se puede enviar', async () => {
      pintar()
      await userEvent.click(botonGoogle())
      expect(await screen.findByText('Tu cuenta de Google: ana@gmail.com')).toBeInTheDocument()
      expect(campo('Tu nombre')).toHaveValue('Ana Ruiz')
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
      await enviarGoogle()
      expect(api.registrarConGoogle).toHaveBeenCalledTimes(1)
      expect(api.registrarConGoogle.mock.calls[0][0].credencial).toBe('cred-prueba')
    })

    it('un nombre ya escrito no se cambia por el de Google, y un nombre vacío de Google no borra nada', async () => {
      pintar()
      fireEvent.change(campo('Tu nombre'), { target: { value: 'Ana María' } })
      await userEvent.click(botonGoogle())
      await screen.findByText('Tu cuenta de Google: ana@gmail.com')
      expect(campo('Tu nombre')).toHaveValue('Ana María')
    })

    it('tras un correo repetido en el formulario normal, el modo Google no queda bloqueado', async () => {
      api.registrar.mockRejectedValueOnce(
        new ErrorApi(409, 'Ese correo ya tiene una cuenta. Inicia sesión o recupera tu contraseña.', 'urn:sgip:correo-repetido'))
      pintar()
      await enviar()
      await waitFor(() => expect(campo('Correo')).toHaveFocus())
      await userEvent.click(botonGoogle())
      await screen.findByText('Tu cuenta de Google: ana@gmail.com')
      expect(document.querySelector('[aria-invalid="true"]')).toBeNull()
      await userEvent.click(boton())
      expect(api.registrarConGoogle).toHaveBeenCalledTimes(1)
    })

    it('un 409 CUENTA_CON_CLAVE se ve en el aviso general, ofrece «Iniciar sesión» y no cambia de modo', async () => {
      api.entrarConGoogle.mockRejectedValue(conClave())
      pintar()
      await userEvent.click(botonGoogle())
      const aviso = await screen.findByRole('alert')
      expect(aviso).toHaveTextContent(CON_CLAVE)
      expect(within(aviso).getByRole('link', { name: 'Iniciar sesión' })).toHaveAttribute('href', '/acceso')
      expect(aviso.parentElement).toHaveFocus()
      expect(cuentaDeGoogle()).not.toBeInTheDocument()
    })

    it('al pasar al modo Google el foco va a la fila de la cuenta, que confirma cuál se eligió', async () => {
      pintar()
      await userEvent.click(botonGoogle())
      const fila = await screen.findByRole('group', { name: 'Tu cuenta de Google: ana@gmail.com' })
      expect(fila).toHaveClass('acceso-cuenta')
      expect(fila).toHaveAttribute('tabindex', '-1')
      expect(fila).toHaveFocus()
    })

    it('un SIN_CUENTA sin correo no entra al modo Google: pide volver a intentarlo', async () => {
      api.entrarConGoogle.mockRejectedValue(error(404, SIN_CUENTA, 'SIN_CUENTA', { nombre: 'Ana Ruiz' }))
      pintar()
      await userEvent.click(botonGoogle())
      expect(await screen.findByRole('alert')).toHaveTextContent('No pudimos confirmar tu cuenta de Google. Vuelve a intentarlo.')
      expect(screen.queryByText(/Tu cuenta de Google/)).not.toBeInTheDocument()
      expect(campo('Correo')).toBeInTheDocument()
    })

    it('un 401 se ve en el aviso general', async () => {
      api.entrarConGoogle.mockRejectedValue(error(401, 'Usa una cuenta de Gmail o de Google Workspace.', 'SIN_AUTORIDAD_GOOGLE'))
      pintar()
      await userEvent.click(botonGoogle())
      expect(await screen.findByRole('alert')).toHaveTextContent('Usa una cuenta de Gmail o de Google Workspace.')
    })

    it('sin conexión lo dice, y el formulario sigue funcionando', async () => {
      api.entrarConGoogle.mockRejectedValue(new TypeError('Failed to fetch'))
      pintar()
      await userEvent.click(botonGoogle())
      expect(await screen.findByRole('alert')).toHaveTextContent('No se pudo conectar con el servidor.')
      await enviar()
      expect(api.registrar).toHaveBeenCalledTimes(1)
    })
  })

  describe('lo que responde /auth/registro/google', () => {
    it('un 409 CUENTA_CON_CLAVE reintenta una vez entrar; si tampoco, sale en el aviso general y un segundo envío vuelve a llamar', async () => {
      api.registrarConGoogle.mockRejectedValue(conClave())
      api.entrarConGoogle.mockRejectedValue(conClave())
      pintar({ google: GOOGLE })
      await enviarGoogle()
      const aviso = await screen.findByRole('alert')
      expect(aviso).toHaveTextContent(CON_CLAVE)
      expect(within(aviso).getByRole('link', { name: 'Iniciar sesión' })).toHaveAttribute('href', '/acceso')
      expect(aviso.parentElement).toHaveFocus()
      expect(api.entrarConGoogle).toHaveBeenCalledTimes(1)
      expect(api.entrarConGoogle).toHaveBeenCalledWith('cred-prueba')
      expect(cuentaDeGoogle()).toBeInTheDocument()
      expect(boton()).toBeEnabled()
      await userEvent.click(boton())
      expect(api.registrarConGoogle).toHaveBeenCalledTimes(2)
    })

    it('si el reintento entra (el alta se hizo y se perdió la respuesta), va al inicio sin la bienvenida', async () => {
      api.registrarConGoogle.mockRejectedValue(conClave())
      api.entrarConGoogle.mockResolvedValue({ ...SESION, rol: 'ADMINISTRADOR' })
      pintar({ google: GOOGLE })
      await enviarGoogle()
      expect(await screen.findByText('llegó a /panel con null')).toBeInTheDocument()
      expect(leerSesion()).toEqual({ ...SESION, token: undefined })
      expect(api.entrarConGoogle).toHaveBeenCalledTimes(1)
    })

    it.each([
      ['un 401', () => error(401, 'No pudimos iniciar sesión con esa cuenta de Google.', 'CUENTA_NO_USABLE')],
      ['sin conexión', () => new TypeError('Failed to fetch')],
    ])('si el reintento falla con %s, el aviso es el de CUENTA_CON_CLAVE', async (_, fallo) => {
      api.registrarConGoogle.mockRejectedValue(conClave())
      api.entrarConGoogle.mockRejectedValue(fallo())
      pintar({ google: GOOGLE })
      await enviarGoogle()
      expect(await screen.findByRole('alert')).toHaveTextContent(CON_CLAVE)
      expect(cuentaDeGoogle()).toBeInTheDocument()
      expect(leerSesion()).toBeNull()
    })

    it('un 401 sale del modo Google y pide volver a elegir la cuenta, sin marcas rojas', async () => {
      api.registrarConGoogle.mockRejectedValue(error(401, 'No pudimos confirmar tu cuenta de Google. Vuelve a intentarlo.', 'CREDENCIAL_GOOGLE'))
      pintar({ google: GOOGLE })
      await enviarGoogle()
      const aviso = await screen.findByRole('alert')
      expect(aviso).toHaveTextContent('Vuelve a elegir tu cuenta de Google')
      expect(aviso.parentElement).toHaveFocus()
      enModoNormal()
      expect(botonGoogle()).toBeInTheDocument()
      expect(campo('Nombre del negocio')).toHaveValue('Tienda Ana')
      expect(api.entrarConGoogle).not.toHaveBeenCalled()
    })

    it.each([
      ['un 400 de validación', new ErrorApi(400, 'nombre: Escribe tu nombre', 'about:blank'), 'nombre: Escribe tu nombre'],
      ['un correo repetido (su campo no está a la vista)', new ErrorApi(409, 'Ese correo ya tiene una cuenta.', 'urn:sgip:correo-repetido'), 'Ese correo ya tiene una cuenta.'],
      ['un 429', new ErrorApi(429, 'Hiciste muchos intentos de registro.', 'urn:sgip:registro:limite'), 'Hiciste muchos intentos de registro.'],
    ])('%s sale en el aviso general y deja volver a enviar', async (_, fallo, texto) => {
      api.registrarConGoogle.mockRejectedValueOnce(fallo)
      pintar({ google: GOOGLE })
      await enviarGoogle()
      expect(await screen.findByRole('alert')).toHaveTextContent(texto)
      expect(document.querySelector('[aria-invalid="true"]')).toBeNull()
      expect(cuentaDeGoogle()).toBeInTheDocument()
      await userEvent.click(boton())
      expect(api.registrarConGoogle).toHaveBeenCalledTimes(2)
    })

    it('el documento repetido se sigue marcando en su campo', async () => {
      api.registrarConGoogle.mockRejectedValue(
        new ErrorApi(409, 'Ya hay un negocio registrado con ese número de documento.', 'urn:sgip:nit-repetido'))
      pintar({ google: GOOGLE })
      await enviarGoogle()
      await waitFor(() => expect(campo('Número')).toHaveFocus())
      seLee(campo('Número'), 'Ya hay un negocio registrado con ese número de documento.')
    })
  })
})
