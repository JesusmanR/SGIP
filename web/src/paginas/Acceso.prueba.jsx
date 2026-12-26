/**
 * Pantalla P-01 · Acceso.
 *
 * Dos de estas pruebas protegen decisiones, no comportamiento. Que el
 * mensaje de error no diga cuál de los dos campos falló es una decisión
 * de seguridad —distinguirlos confirma qué correos están registrados— y
 * es la clase de cosa que alguien «arregla» con buena intención al
 * intentar ser más útil con el usuario.
 */
import { readFileSync } from 'node:fs'
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import Acceso from './Acceso.jsx'
import { api, ErrorApi } from '../servicios/api.js'
import { leerSesion } from '../servicios/sesion.js'

const navegar = vi.fn()
vi.mock('react-router', async (original) => ({
  ...(await original()),
  useNavigate: () => navegar,
}))

vi.mock('../servicios/api.js', async (original) => {
  // ErrorApi es la clase real: la pantalla decide con `instanceof`, y una
  // copia local no lo cumpliría con los errores que lanza la API real.
  const real = await original()
  return { api: { entrar: vi.fn(), entrarConGoogle: vi.fn() }, ErrorApi: real.ErrorApi }
})

// El botón real depende de la configuración y del script de Google; aquí basta uno que entregue una credencial.
vi.mock('../componentes/comun/BotonGoogle.jsx', () => ({
  default: ({ accion, alRecibir }) => (
    <button type="button" data-accion={accion} onClick={() => alRecibir('cred-prueba')}>Cuenta de prueba</button>
  ),
}))

async function entrar(correo = 'ana@bsp.com.co', clave = 'secreta') {
  const teclado = userEvent.setup()
  await teclado.type(screen.getByLabelText(/correo/i), correo)
  await teclado.type(screen.getByLabelText(/contraseña/i), clave)
  await teclado.click(screen.getByRole('button', { name: /iniciar sesión/i }))
}

describe('pantalla de acceso', () => {
  beforeEach(() => {
    sessionStorage.clear()
    render(<MemoryRouter><Acceso /></MemoryRouter>)
  })
  afterEach(() => vi.clearAllMocks())

  it('pone su propio título a la pestaña', () => {
    expect(document.title).toBe('Acceso · SGIP')
  })

  it('al salir de la pantalla devuelve el título de la aplicación', () => {
    cleanup()
    expect(document.title).toBe('SGIP')
  })

  it('guarda la sesión y el vendedor entra a la caja', async () => {
    api.entrar.mockResolvedValue({ token: 'abc', nombre: 'Ana', rol: 'VENDEDOR' })
    await entrar()
    await waitFor(() => expect(leerSesion()?.nombre).toBe('Ana'))
    expect(navegar).toHaveBeenCalledWith('/caja', { replace: true })
  })

  it('al administrador lo lleva al panel, que es su primera pantalla', async () => {
    // No es una preferencia de navegación: la especificación de P-02
    // dice que el panel «es la primera pantalla tras el acceso del
    // administrador». La regla vive en `inicioSegunRol` porque tres
    // sitios la deciden —el acceso, la ruta comodín y la barra— y basta
    // olvidar uno para que entrar y recargar lleven a sitios distintos.
    api.entrar.mockResolvedValue({ token: 'abc', nombre: 'Ana', rol: 'ADMINISTRADOR' })
    await entrar()
    await waitFor(() => expect(navegar).toHaveBeenCalledWith('/panel', { replace: true }))
  })

  it('al super administrador no, porque el panel es de una empresa', async () => {
    // El panel enseña el inventario y el capital de UNA empresa, y el
    // super administrador no pertenece a ninguna (ADR-0020). Llevarlo
    // allí le mostraría un panel en cero que no significa nada. Tampoco
    // el catálogo, que lee de la empresa de la sesión: va a la plataforma.
    api.entrar.mockResolvedValue({ token: 'abc', nombre: 'Raíz', rol: 'SUPER_ADMIN' })
    await entrar()
    await waitFor(() => expect(navegar).toHaveBeenCalledWith('/plataforma/empresas', { replace: true }))
  })

  it('con la contraseña inicial pendiente, lo lleva a cambiarla antes que a trabajar', async () => {
    // Vale para cualquier rol: el administrador tampoco pasa por el panel
    // hasta cambiarla. El servidor lo exige igual; esto evita que la
    // primera pantalla sea un muro de 403.
    api.entrar.mockResolvedValue({
      token: 'abc', nombre: 'Ana', rol: 'ADMINISTRADOR', debeCambiarClave: true,
    })
    await entrar()
    await waitFor(() => expect(navegar).toHaveBeenCalledWith('/cambiar-clave', { replace: true }))
    expect(leerSesion().debeCambiarClave).toBe(true)
  })

  it('el enlace «¿Olvidaste tu contraseña?» lleva a /recuperar-clave', () => {
    expect(screen.getByRole('link', { name: '¿Olvidaste tu contraseña?' }))
      .toHaveAttribute('href', '/recuperar-clave')
  })

  it('muestra el motivo que da el servidor', async () => {
    api.entrar.mockRejectedValue(new ErrorApi(401, 'Correo o contraseña incorrectos.'))
    await entrar()
    await waitFor(() => expect(screen.getByRole('alert'))
      .toHaveTextContent('Correo o contraseña incorrectos.'))
  })

  it('unas credenciales rechazadas no se presentan como sesión expirada', async () => {
    // Aquí el módulo de la API está sustituido, así que la prueba usa la
    // implementación real con un fetch simulado: lo que importa es el
    // texto que llega al usuario tras un 401 del login.
    const real = await vi.importActual('../servicios/api.js')
    api.entrar.mockImplementation(real.api.entrar)
    global.fetch = vi.fn().mockResolvedValue({
      ok: false,
      status: 401,
      json: async () => ({
        detail: 'El correo o la contraseña no son correctos. Si te equivocas varias veces, '
          + 'la cuenta se bloquea durante 15 minutos.',
      }),
    })
    await entrar()
    const aviso = await screen.findByRole('alert')
    // El servidor dice siempre cuánto dura el bloqueo (ADR-0028): la pantalla
    // muestra su texto tal cual, para que quien no entra sepa que esperar sirve.
    expect(aviso).toHaveTextContent('El correo o la contraseña no son correctos.')
    expect(aviso).toHaveTextContent('se bloquea durante 15 minutos')
    expect(aviso.textContent).not.toMatch(/sesión expiró/i)
  })

  it('no dice cuál de los dos campos falló', async () => {
    api.entrar.mockRejectedValue(new ErrorApi(401, 'Correo o contraseña incorrectos.'))
    await entrar()
    const aviso = await screen.findByRole('alert')
    // Decir «ese correo no existe» confirma qué correos están
    // registrados, que es la mitad del trabajo de quien va a probar
    // contraseñas.
    expect(aviso.textContent).not.toMatch(/no existe|no registrad|contraseña incorrecta\b/i)
  })

  it('un fallo de red no se confunde con unas credenciales malas', async () => {
    api.entrar.mockRejectedValue(new TypeError('Failed to fetch'))
    await entrar()
    await waitFor(() => expect(screen.getByRole('alert'))
      .toHaveTextContent(/no se pudo conectar/i))
    expect(leerSesion()).toBeNull()
  })

  it('no deja reenviar mientras la petición está en vuelo', async () => {
    let resolver
    api.entrar.mockReturnValue(new Promise((r) => { resolver = r }))
    await entrar()
    const boton = screen.getByRole('button', { name: /iniciando sesión/i })
    expect(boton).toBeDisabled()
    await act(async () => { resolver({ token: 'abc', nombre: 'Ana' }) })
  })

  it('y vuelve a dejar intentarlo cuando falla', async () => {
    api.entrar.mockRejectedValue(new ErrorApi(401, 'Correo o contraseña incorrectos.'))
    await entrar()
    await screen.findByRole('alert')
    // Si el botón se quedara inhabilitado, un error de tecleo obligaría a
    // recargar la página.
    expect(screen.getByRole('button', { name: /iniciar sesión/i })).toBeEnabled()
  })

  describe('con Google', () => {
    const SIN_CUENTA = 'Aún no tienes un negocio creado con esta cuenta de Google.'
    const CON_CLAVE = 'Ese correo ya tiene una cuenta con contraseña. Entra con tu correo y tu contraseña.'
    const conGoogle = () => userEvent.setup().click(screen.getByRole('button', { name: 'Cuenta de prueba' }))

    it('el botón de Google es el de ingreso y va bajo el botón de entrar, antes del pie', () => {
      const google = screen.getByRole('button', { name: 'Cuenta de prueba' })
      expect(google).toHaveAttribute('data-accion', 'ingreso')
      const entrarBoton = screen.getByRole('button', { name: /iniciar sesión/i })
      expect(entrarBoton.compareDocumentPosition(google) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
      const pie = screen.getByText(/¿No tienes cuenta\?/)
      expect(google.compareDocumentPosition(pie) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    })

    it('con la credencial y un 200 guarda la sesión y el vendedor entra a la caja', async () => {
      api.entrarConGoogle.mockResolvedValue({ token: 'abc', usuarioId: 9, nombre: 'Ana', rol: 'VENDEDOR' })
      await conGoogle()
      expect(api.entrarConGoogle).toHaveBeenCalledWith('cred-prueba')
      await waitFor(() => expect(navegar).toHaveBeenCalledWith('/caja', { replace: true }))
      expect(leerSesion()).toMatchObject({ nombre: 'Ana', rol: 'VENDEDOR' })
      expect(leerSesion()).not.toHaveProperty('token')
    })

    it('al administrador lo lleva al panel, como el ingreso con contraseña', async () => {
      api.entrarConGoogle.mockResolvedValue({ usuarioId: 9, nombre: 'Ana', rol: 'ADMINISTRADOR' })
      await conGoogle()
      await waitFor(() => expect(navegar).toHaveBeenCalledWith('/panel', { replace: true }))
    })

    it('sin cuenta pasa al registro en modo Google, con la credencial, el correo y el nombre', async () => {
      api.entrarConGoogle.mockRejectedValue(new ErrorApi(404, SIN_CUENTA, undefined, 'Sin cuenta', 'SIN_CUENTA',
        { detail: SIN_CUENTA, codigo: 'SIN_CUENTA', correo: 'ana@gmail.com', nombre: 'Ana Ruiz' }))
      await conGoogle()
      await waitFor(() => expect(navegar).toHaveBeenCalledWith('/registro', {
        state: { google: { credencial: 'cred-prueba', correo: 'ana@gmail.com', nombre: 'Ana Ruiz' } },
      }))
      expect(leerSesion()).toBeNull()
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })

    it('con 409 muestra el texto exacto de CUENTA_CON_CLAVE en el aviso', async () => {
      api.entrarConGoogle.mockRejectedValue(new ErrorApi(409, CON_CLAVE, undefined, 'El correo ya tiene cuenta', 'CUENTA_CON_CLAVE',
        { detail: CON_CLAVE, codigo: 'CUENTA_CON_CLAVE' }))
      await conGoogle()
      expect(await screen.findByRole('alert')).toHaveTextContent(CON_CLAVE)
      expect(navegar).not.toHaveBeenCalled()
    })

    it.each([
      ['CREDENCIAL_GOOGLE', 'No pudimos confirmar tu cuenta de Google. Vuelve a intentarlo.'],
      ['SIN_AUTORIDAD_GOOGLE', 'Usa una cuenta de Gmail o de Google Workspace.'],
      ['CUENTA_NO_USABLE', 'No pudimos iniciar sesión con esa cuenta de Google.'],
    ])('con 401 %s muestra el texto del servidor y deja volver a intentarlo', async (codigo, texto) => {
      api.entrarConGoogle.mockRejectedValue(new ErrorApi(401, texto, undefined, 'x', codigo, { detail: texto, codigo }))
      await conGoogle()
      expect(await screen.findByRole('alert')).toHaveTextContent(texto)
      expect(screen.getByRole('button', { name: /iniciar sesión/i })).toBeEnabled()
    })

    it('un fallo de red con Google se dice como tal', async () => {
      api.entrarConGoogle.mockRejectedValue(new TypeError('Failed to fetch'))
      await conGoogle()
      expect(await screen.findByRole('alert')).toHaveTextContent(/no se pudo conectar/i)
    })

    it('mientras entra con Google no deja enviar la contraseña a la vez', async () => {
      let resolver
      api.entrarConGoogle.mockReturnValue(new Promise((r) => { resolver = r }))
      await conGoogle()
      expect(screen.getByRole('button', { name: /iniciando sesión/i })).toBeDisabled()
      // El botón deshabilitado no basta: un envío del formulario (Enter, un guion) tampoco debe llegar a /auth/login.
      fireEvent.change(screen.getByLabelText(/correo/i), { target: { value: 'ana@bsp.com.co' } })
      fireEvent.change(screen.getByLabelText(/contraseña/i), { target: { value: 'secreta' } })
      act(() => { fireEvent.submit(screen.getByRole('button', { name: /iniciando sesión/i }).closest('form')) })
      expect(api.entrar).not.toHaveBeenCalled()
      await act(async () => { resolver({ usuarioId: 9, nombre: 'Ana', rol: 'VENDEDOR' }) })
      expect(navegar).toHaveBeenCalledTimes(1)
      expect(navegar).toHaveBeenCalledWith('/caja', { replace: true })
    })

    it('un SIN_CUENTA sin correo no pasa al registro: pide volver a intentarlo', async () => {
      api.entrarConGoogle.mockRejectedValue(new ErrorApi(404, SIN_CUENTA, undefined, 'Sin cuenta', 'SIN_CUENTA',
        { detail: SIN_CUENTA, codigo: 'SIN_CUENTA', nombre: 'Ana Ruiz' }))
      await conGoogle()
      expect(await screen.findByRole('alert')).toHaveTextContent('No pudimos confirmar tu cuenta de Google. Vuelve a intentarlo.')
      expect(navegar).not.toHaveBeenCalled()
    })
  })

  describe('diseño y teclado', () => {
    it('tiene un único h1 que dice qué se hace aquí', () => {
      const titulos = screen.getAllByRole('heading', { level: 1 })
      expect(titulos).toHaveLength(1)
      expect(titulos[0]).toHaveTextContent(/inicia sesión en tu cuenta/i)
    })

    it('la contraseña va oculta y un botón la muestra y la vuelve a ocultar', async () => {
      const teclado = userEvent.setup()
      const campo = screen.getByLabelText(/contraseña/i)
      expect(campo).toHaveAttribute('type', 'password')
      await teclado.click(screen.getByRole('button', { name: /mostrar contraseña/i }))
      expect(campo).toHaveAttribute('type', 'text')
      await teclado.click(screen.getByRole('button', { name: /ocultar contraseña/i }))
      expect(campo).toHaveAttribute('type', 'password')
    })

    it('ofrece crear la cuenta, y no otros accesos que no existen', () => {
      // Google sí existe (ADR-0041): su botón es el de `BotonGoogle`, que aquí está simulado.
      expect(screen.queryByText(/mantener sesión|demostración/i)).not.toBeInTheDocument()
      expect(screen.getByText(/¿No tienes cuenta\?/)).toBeInTheDocument()
      expect(screen.getByRole('link', { name: 'Créala gratis' })).toHaveAttribute('href', '/registro')
      // Aparte de la marca (una en el panel y otra en el formulario), que lleva a la página principal.
      const enlaces = screen.getAllByRole('link').filter((a) => !a.classList.contains('marca-sgip'))
      expect(enlaces.map((a) => a.getAttribute('href'))).toEqual(['/recuperar-clave', '/registro'])
    })

    it('«¿Olvidaste tu contraseña?» va junto al campo de la contraseña, pero tras él para no estorbar al teclear', () => {
      const olvido = screen.getByRole('link', { name: '¿Olvidaste tu contraseña?' })
      const campo = olvido.closest('.acceso-campo-clave')
      expect(campo).not.toBeNull()
      expect(campo.contains(screen.getByLabelText(/contraseña/i))).toBe(true)
      expect(olvido.compareDocumentPosition(screen.getByLabelText(/contraseña/i)) & Node.DOCUMENT_POSITION_PRECEDING).toBeTruthy()
    })

    it('lleva un rótulo sobre el título y otro sobre el titular de la marca', () => {
      const titulo = screen.getByRole('heading', { level: 1 })
      expect(titulo.previousElementSibling).toHaveTextContent('Bienvenido de nuevo')
      expect(titulo.previousElementSibling).toHaveClass('acceso-rotulo')
      const lema = document.querySelector('.acceso-lema')
      expect(lema.previousElementSibling).toHaveTextContent('Inventario inteligente')
      expect(lema.previousElementSibling).toHaveClass('acceso-rotulo')
    })

    it('con el teclado se recorre correo, contraseña, mostrar, olvidé y entrar, y Enter envía', async () => {
      api.entrar.mockResolvedValue({ token: 'abc', nombre: 'Ana', rol: 'VENDEDOR' })
      const teclado = userEvent.setup()
      await teclado.type(screen.getByLabelText(/correo/i), 'ana@bsp.com.co')
      await teclado.tab()
      expect(screen.getByLabelText(/contraseña/i)).toHaveFocus()
      await teclado.keyboard('secreta')
      await teclado.tab()
      expect(screen.getByRole('button', { name: /mostrar contraseña/i })).toHaveFocus()
      await teclado.tab()
      expect(screen.getByRole('link', { name: '¿Olvidaste tu contraseña?' })).toHaveFocus()
      await teclado.tab()
      expect(screen.getByRole('button', { name: /iniciar sesión/i })).toHaveFocus()
      await teclado.keyboard('{Enter}')
      await waitFor(() => expect(api.entrar).toHaveBeenCalledWith('ana@bsp.com.co', 'secreta'))
    })

    it('el error se anuncia como alerta y no vacía lo escrito', async () => {
      api.entrar.mockRejectedValue(new ErrorApi(401, 'Correo o contraseña incorrectos.'))
      await entrar()
      expect(await screen.findByRole('alert')).toBeInTheDocument()
      expect(screen.getByLabelText(/correo/i)).toHaveValue('ana@bsp.com.co')
    })
  })

  describe('ronda 1: entrada de contraseña y contraste', () => {
    it('al enviar, la contraseña mostrada vuelve a ocultarse', async () => {
      api.entrar.mockRejectedValue(new ErrorApi(401, 'Correo o contraseña incorrectos.'))
      await userEvent.setup().click(screen.getByRole('button', { name: /mostrar contraseña/i }))
      expect(screen.getByLabelText(/contraseña/i)).toHaveAttribute('type', 'text')
      await entrar()
      await screen.findByRole('alert')
      expect(screen.getByLabelText(/contraseña/i)).toHaveAttribute('type', 'password')
    })

    it('la contraseña no se corrige ni se capitaliza', () => {
      const campo = screen.getByLabelText(/contraseña/i)
      expect(campo).toHaveAttribute('spellcheck', 'false')
      expect(campo).toHaveAttribute('autocapitalize', 'none')
      expect(campo).toHaveAttribute('autocorrect', 'off')
    })

    it('en el HTML el panel va antes que el formulario: el teclado encuentra la marca donde se ve, al principio', () => {
      const panel = document.querySelector('.acceso-marca')
      const formulario = document.querySelector('.acceso-formulario')
      expect(panel.compareDocumentPosition(formulario) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    })

    it('el formulario lleva la «S» de SGIP y el panel oscuro el ícono de la app, ambos decorativos', () => {
      const formulario = document.querySelector('.acceso-formulario')
      const enFormulario = formulario.querySelector('.marca-sgip img[src="/marca/sgip-s.svg"]')
      expect(enFormulario).toHaveAttribute('alt', '')
      expect(formulario.querySelector('.marca-sgip')).toHaveTextContent('SGIP')
      const panel = document.querySelector('.acceso-marca')
      // Sobre --chrome el morado de la «S» contrasta poco: ahí va la «S» clara sobre su cuadrado.
      expect(panel.querySelector('img[src="/marca/sgip-s.svg"]')).toBeNull()
      expect(panel.querySelector('.marca-sgip img[src="/icono.svg"]')).toHaveAttribute('alt', '')
      expect(panel.querySelector('.marca-sgip')).toHaveTextContent('SGIP')
    })

    it('la marca del acceso conserva su sitio: margen propio y oculta en el formulario de pantalla ancha', () => {
      const css = readFileSync('src/estilos/acceso.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
      expect(css).not.toMatch(/acceso-logo/)
      expect(css).toMatch(/\.acceso \.marca-sgip--acceso\s*\{[^}]*margin:\s*0 0 var\(--espacio-5\)/)
      expect(css).toMatch(/\.acceso--ingreso \.acceso-formulario \.marca-sgip--acceso\s*\{\s*display:\s*none/)
      expect(css).toMatch(/\.acceso--ingreso \.acceso-marca \.marca-sgip--acceso\s*\{[^}]*color:\s*var\(--sobre-chrome\)/)
    })

    it('el texto del panel de marca usa un token de texto sobre fondo oscuro, con contraste AA', () => {
      const css = readFileSync('src/estilos/acceso.css', 'utf8')
      const tokens = readFileSync('src/estilos/tokens.css', 'utf8')
      const color = (nombre) => tokens.match(new RegExp(`--${nombre}:\\s*(#[0-9A-Fa-f]{6})`))[1]
      const luz = (hex) => {
        const [r, g, b] = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
          .map((c) => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4))
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
      }
      const razon = (a, b) => {
        const [x, y] = [luz(a), luz(b)].sort((p, q) => q - p)
        return (x + 0.05) / (y + 0.05)
      }
      const regla = css.match(/\.acceso--ingreso \.acceso-descripcion\s*\{[^}]*color:\s*var\(--([\w-]+)\)/)
      expect(regla, 'la descripción debe declarar color con un token').not.toBeNull()
      expect(regla[1]).toBe('sobre-chrome')
      expect(razon(color(regla[1]), color('chrome'))).toBeGreaterThanOrEqual(4.5)
    })
  })

  it('muestra el aviso de éxito que trae la navegación desde recuperar', () => {
    cleanup()
    render(
      <MemoryRouter initialEntries={[{ pathname: '/acceso', state: { aviso: 'Listo. Ya puedes entrar con tu contraseña nueva.' } }]}>
        <Acceso />
      </MemoryRouter>,
    )
    expect(screen.getByText('Listo. Ya puedes entrar con tu contraseña nueva.').closest('[role="status"]'))
      .not.toBeNull()
  })

  it('tras mostrar el aviso de éxito limpia el estado para que no reaparezca al recargar', () => {
    cleanup()
    navegar.mockClear()
    render(
      <MemoryRouter initialEntries={[{ pathname: '/acceso', state: { aviso: 'Listo. Ya puedes entrar con tu contraseña nueva.' } }]}>
        <Acceso />
      </MemoryRouter>,
    )
    expect(navegar).toHaveBeenCalledWith('/acceso', { replace: true, state: null })
    expect(screen.getByText('Listo. Ya puedes entrar con tu contraseña nueva.')).toBeInTheDocument()
  })
})
