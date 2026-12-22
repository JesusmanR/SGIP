/**
 * El contador de la prueba gratuita (RF-73, ADR-0031).
 *
 * El tiempo lo da el servidor; entre una petición y otra se descuenta con
 * `performance.now()`, un reloj que no cambia cuando alguien toca la hora del
 * equipo. Por eso las pruebas mueven `performance.now()` a mano y comprueban
 * que mover `Date` no cambia nada.
 */
import { readFileSync } from 'node:fs'
import { act, render, screen, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import ContadorPrueba, { textoDePrueba } from './ContadorPrueba.jsx'
import Armazon from './Armazon.jsx'
import { apiPrueba } from '../servicios/api/prueba.js'
import { api } from '../servicios/api.js'
import { vaciarEmpresaActual } from '../servicios/empresaActual.js'
import { guardarSesion } from '../servicios/sesion.js'

vi.mock('../servicios/api/prueba.js', () => ({ apiPrueba: { estado: vi.fn() } }))
vi.mock('../servicios/api.js', () => ({ api: { salir: vi.fn(), empresa: vi.fn() }, ErrorApi: class extends Error {} }))

const DIA = 86_400
const AVISO_CONSULTA = 'Tu empresa está en modo consulta: puedes ver toda tu información, pero no registrar cambios.'
const ELEGIR = 'Elige tu plan'

let monotono = 0

/** La empresa tal como la devuelve GET /empresa; `plan` puede ser null. */
function empresaConPlan(plan) {
  vi.mocked(api.empresa).mockResolvedValue({
    id: 1, nit: '900123456-7', razonSocial: 'Tornillos del Sur S.A.S.', logoUrl: null, tipoDocumento: 'NIT',
    nombreComercial: 'Tornillos del Sur', direccion: 'Cra 5 # 10-20', ciudad: 'Bucaramanga',
    telefono: '6075550000', correoContacto: 'info@tornillos.test', plan,
  })
}

/** La empresa con `miPlan`: la insignia toma el plan de ahí. */
function empresaConMiPlan(actual, plan = null) {
  vi.mocked(api.empresa).mockResolvedValue({
    id: 1, nombreComercial: 'Tornillos del Sur', logoUrl: null, plan,
    miPlan: { actual, efectivo: actual, enPrueba: false, funciones: [] },
  })
}

/** La insignia dentro de un enrutador: para el administrador en prueba es un enlace. */
function pintar(elemento) {
  return render(elemento, { wrapper: MemoryRouter })
}

/** El contador visible. No es una región viva: el anuncio va aparte. */
function contador() {
  return document.querySelector('.contador-prueba')
}

/** La región oculta que anuncia los cambios de estado. */
function anuncio() {
  return screen.getByRole('status')
}

/** Deja que la promesa de la petición se resuelva y React pinte. */
async function esperarPeticion() {
  await act(async () => {})
}

function responde(estado, segundosRestantes = null) {
  vi.mocked(apiPrueba.estado).mockResolvedValue({
    estado,
    venceEn: segundosRestantes === null ? null : '2026-12-10T23:59:59-05:00',
    segundosRestantes,
  })
}

/** Pasa el tiempo monótono y deja correr los temporizadores. */
function pasan(segundos) {
  monotono += segundos * 1000
  act(() => { vi.advanceTimersByTime(segundos * 1000) })
}

beforeEach(() => {
  monotono = 1_000
  vi.spyOn(performance, 'now').mockImplementation(() => monotono)
  // Se simulan los temporizadores y Date; performance.now() lo mueve la prueba.
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'setInterval', 'clearInterval', 'Date'] })
  vi.setSystemTime(new Date('2026-12-01T12:00:00-05:00'))
  vi.mocked(apiPrueba.estado).mockReset()
  vaciarEmpresaActual()
  vi.mocked(api.empresa).mockReset()
  empresaConPlan('CRECE')
})

afterEach(() => {
  vi.useRealTimers()
  vi.restoreAllMocks()
})

describe('formato del tiempo restante', () => {
  it.each([
    [12 * DIA, 'Quedan 12 días de prueba'],
    [2 * DIA, 'Quedan 2 días de prueba'],
    [DIA + 5, 'Queda 1 día de prueba'],
    [2 * DIA - 1, 'Queda 1 día de prueba'],
    [5 * 3600 + 20 * 60 + 59, 'Quedan 5 h 20 min de prueba'],
    [DIA - 1, 'Quedan 23 h 59 min de prueba'],
    [45 * 60 + 10, 'Quedan 45 min de prueba'],
    [30, 'Quedan 0 min de prueba'],
  ])('%i s → «%s»', (segundos, texto) => {
    expect(textoDePrueba(segundos)).toBe(texto)
  })
})

describe('visibilidad por rol y por estado', () => {
  it('el administrador ve el tiempo y «Elige tu plan»', async () => {
    responde('PRUEBA', 12 * DIA)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    expect(contador()).toHaveTextContent('Quedan 12 días de prueba')
    expect(contador()).toHaveTextContent(ELEGIR)
  })

  it('el vendedor ve el tiempo sin «Elige tu plan» y sin enlace', async () => {
    responde('PRUEBA', 12 * DIA)
    pintar(<ContadorPrueba rol="VENDEDOR" />)
    await esperarPeticion()

    expect(contador()).toHaveTextContent('Quedan 12 días de prueba')
    expect(screen.queryByText(ELEGIR)).not.toBeInTheDocument()
    expect(screen.queryByRole('link')).not.toBeInTheDocument()
  })

  it.each(['CLIENTE', 'SUPER_ADMIN', undefined])('%s no ve nada ni pregunta al servidor', async (rol) => {
    responde('PRUEBA', 12 * DIA)
    const { container } = pintar(<ContadorPrueba rol={rol} />)
    await esperarPeticion()

    expect(container).toBeEmptyDOMElement()
    expect(apiPrueba.estado).not.toHaveBeenCalled()
  })

  it('con la empresa activa la insignia toma el plan de miPlan.actual', async () => {
    empresaConMiPlan('PRO', 'CRECE')
    responde('ACTIVA')
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()
    expect(contador()).toHaveTextContent('Plan Pro')
  })

  it('con la empresa activa y plan Crece muestra «PLAN CONTRATADO» y «Plan Crece»', async () => {
    responde('ACTIVA')
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    expect(contador()).toHaveTextContent('PLAN CONTRATADO')
    expect(contador()).toHaveTextContent('Plan Crece')
    expect(contador()).not.toHaveTextContent('PRUEBA GRATUITA')
  })

  it('si el plan ya empieza por «Plan» no se repite', async () => {
    empresaConPlan('Plan Crece')
    responde('ACTIVA')
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    expect(contador().textContent).toMatch(/Plan Crece/)
    expect(contador().textContent).not.toMatch(/Plan Plan/)
  })

  it('con la empresa activa y plan en mayúsculas lo escribe legible', async () => {
    empresaConPlan('OPERADOR')
    responde('ACTIVA')
    pintar(<ContadorPrueba rol="VENDEDOR" />)
    await esperarPeticion()

    expect(contador()).toHaveTextContent('Plan Operador')
  })

  it('con la empresa activa y plan null dice «Cuenta activa» sin repetir ni decir null', async () => {
    empresaConPlan(null)
    responde('ACTIVA')
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    const texto = contador().textContent
    expect(texto.match(/PLAN CONTRATADO/g)).toHaveLength(1)
    expect(texto.match(/Cuenta activa/g)).toHaveLength(1)
    expect(texto).not.toMatch(/Plan contratado/)
    expect(contador()).not.toHaveTextContent(/null/i)
  })

  it('si /empresa falla, la empresa activa dice «Cuenta activa»', async () => {
    vi.mocked(api.empresa).mockRejectedValue(new Error('500'))
    responde('ACTIVA')
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    expect(contador()).toHaveTextContent('Cuenta activa')
  })

  it('con prueba vigente muestra «PRUEBA GRATUITA» y el texto del tiempo', async () => {
    responde('PRUEBA', 12 * DIA)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    expect(contador()).toHaveTextContent('PRUEBA GRATUITA')
    expect(contador()).toHaveTextContent(textoDePrueba(12 * DIA))
    expect(contador()).toHaveTextContent('Prueba · 12 días')
  })

  it('la versión corta para el celular da horas y minutos el último día', async () => {
    responde('PRUEBA', 5 * 3600 + 20 * 60 + 30)
    pintar(<ContadorPrueba rol="VENDEDOR" />)
    await esperarPeticion()

    expect(contador()).toHaveTextContent('Prueba · 5 h 20 min')
  })

  it('con la empresa activa el vendedor no ve «Elige tu plan»', async () => {
    responde('ACTIVA')
    pintar(<ContadorPrueba rol="VENDEDOR" />)
    await esperarPeticion()

    expect(screen.queryByText(ELEGIR)).not.toBeInTheDocument()
  })

  it.each(['PRUEBA_VENCIDA', 'DESACTIVADA'])('con %s el contador se sustituye por el aviso de modo consulta', async (estado) => {
    responde(estado, estado === 'PRUEBA_VENCIDA' ? 0 : null)
    pintar(<ContadorPrueba rol="VENDEDOR" />)
    await esperarPeticion()

    expect(contador()).toHaveTextContent(AVISO_CONSULTA)
    expect(screen.queryByText(/de prueba$/)).not.toBeInTheDocument()
  })

  it('con la prueba vencida el administrador ve además «Elige tu plan»', async () => {
    responde('PRUEBA_VENCIDA', 0)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    expect(contador()).toHaveTextContent(ELEGIR)
  })

  it('si el endpoint falla no se muestra nada', async () => {
    vi.mocked(apiPrueba.estado).mockRejectedValue(new Error('sin red'))
    const { container } = pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    expect(container).toBeEmptyDOMElement()
  })
})

/**
 * Pone la hoja real de la insignia: qué texto se ve, y por tanto qué nombre tiene el enlace, depende del ancho.
 * jsdom no evalúa las consultas de ancho: para el celular se añaden sus reglas al final, como hace el navegador.
 */
function conEstilos(ancho) {
  const css = readFileSync('src/estilos/contador-prueba.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
  const bloque = /@media \(max-width: 48rem\) \{((?:[^{}]*\{[^{}]*\})*)[^{}]*\}/
  const hoja = document.createElement('style')
  hoja.textContent = css.replace(/@media[^{]*\{(?:[^{}]*\{[^{}]*\})*[^{}]*\}/g, '') + (ancho === 'celular' ? bloque.exec(css)[1] : '')
  document.head.append(hoja)
}

describe('enlace a «Mi plan»', () => {
  afterEach(() => document.head.querySelectorAll('style').forEach((hoja) => hoja.remove()))

  // El nombre lleva, tal cual, lo que se ve (WCAG 2.5.3): quien maneja la voz dice lo que lee en pantalla.
  it.each([
    ['PRUEBA', 'escritorio', 12 * DIA, 'PRUEBA GRATUITA Quedan 12 días de prueba Elige tu plan'],
    ['PRUEBA', 'celular', 12 * DIA, 'Prueba · 12 días Elige tu plan'],
    ['PRUEBA_VENCIDA', 'escritorio', 0, `${AVISO_CONSULTA} Elige tu plan`],
    ['PRUEBA_VENCIDA', 'celular', 0, `Modo consulta ${AVISO_CONSULTA} Elige tu plan`],
  ])('con %s, en %s, toda la insignia del administrador lleva a /mi-plan y se llama como se lee', async (estado, ancho, segundos, nombre) => {
    conEstilos(ancho)
    responde(estado, segundos)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    const enlace = screen.getByRole('link')
    expect(enlace).toBe(contador())
    expect(enlace).toHaveAttribute('href', '/mi-plan')
    expect(enlace).toHaveAccessibleName(nombre)
  })

  it('la región que anuncia los cambios queda fuera del enlace', async () => {
    responde('PRUEBA', 12 * DIA)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    expect(screen.getByRole('link')).not.toContainElement(anuncio())
  })

  it.each([
    ['ADMINISTRADOR', 'DESACTIVADA', null],
    ['ADMINISTRADOR', 'ACTIVA', null],
    ['VENDEDOR', 'PRUEBA_VENCIDA', 0],
  ])('%s con %s ve la insignia sin enlace', async (rol, estado, segundos) => {
    responde(estado, segundos)
    pintar(<ContadorPrueba rol={rol} />)
    await esperarPeticion()

    expect(contador()).toBeInTheDocument()
    expect(screen.queryByRole('link')).not.toBeInTheDocument()
    expect(screen.queryByText(ELEGIR)).not.toBeInTheDocument()
  })
})

describe('los últimos 5 días', () => {
  it.each([[5 * DIA - 1, true], [5 * DIA, false]])('con %i s la insignia toma el color de aviso: %s', async (segundos, avisa) => {
    responde('PRUEBA', segundos)
    pintar(<ContadorPrueba rol="VENDEDOR" />)
    await esperarPeticion()

    expect(contador().classList.contains('contador-prueba--por-terminar')).toBe(avisa)
  })
})

describe('anuncio accesible', () => {
  it('el contador visible no es una región viva', async () => {
    responde('PRUEBA', 12 * DIA)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    expect(contador()).not.toHaveAttribute('role')
    expect(contador()).not.toHaveAttribute('aria-live')
    expect(contador().querySelector('[role], [aria-live]')).toBeNull()
  })

  it('la región de estado está oculta a la vista y no repite el contador al cargar', async () => {
    responde('PRUEBA', 12 * DIA)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    expect(anuncio()).toHaveClass('oculto-visualmente')
    expect(anuncio()).toHaveTextContent('')
    expect(anuncio()).not.toHaveAttribute('aria-live')
  })

  it('el último día, pasar un minuto no cambia el texto de la región', async () => {
    responde('PRUEBA', 5 * 3600 + 20 * 60 + 30)
    pintar(<ContadorPrueba rol="VENDEDOR" />)
    await esperarPeticion()
    const antes = anuncio().textContent

    pasan(60)

    expect(contador()).toHaveTextContent('Quedan 5 h 19 min de prueba')
    expect(anuncio().textContent).toBe(antes)
  })

  it('cuando la prueba vence, la región anuncia el modo consulta una vez', async () => {
    responde('PRUEBA', 90)
    pintar(<ContadorPrueba rol="VENDEDOR" />)
    await esperarPeticion()

    responde('PRUEBA_VENCIDA', 0)
    pasan(95)
    pasan(2)
    await esperarPeticion()

    expect(anuncio()).toHaveTextContent(AVISO_CONSULTA)
    pasan(60)
    expect(anuncio()).toHaveTextContent(AVISO_CONSULTA)
  })
})

describe('el plan guardado en el navegador', () => {
  it('si la plataforma activa la cuenta con la página abierta, muestra el plan nuevo y no el de antes', async () => {
    empresaConMiPlan('EMPRENDE')
    responde('PRUEBA', 12 * DIA)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    empresaConMiPlan('CRECE')
    responde('ACTIVA')
    pasan(5 * 60)
    await esperarPeticion()

    expect(contador()).toHaveTextContent('Plan Crece')
  })

  it('al vencer la prueba se vuelve a pedir la empresa, para que «Mi plan» no diga que sigue vigente', async () => {
    responde('PRUEBA', 90)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()
    expect(api.empresa).toHaveBeenCalledTimes(1)

    responde('PRUEBA_VENCIDA', 0)
    pasan(95)
    pasan(2)
    await esperarPeticion()

    expect(api.empresa).toHaveBeenCalledTimes(2)
  })

  it('un fallo pasajero justo antes de vencer no pierde el cambio: se vuelve a pedir la empresa y se anuncia', async () => {
    responde('PRUEBA', 12 * DIA)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()
    vi.mocked(apiPrueba.estado).mockRejectedValueOnce(new Error('sin red'))
    pasan(5 * 60)
    await esperarPeticion()
    expect(contador()).toBeNull()

    responde('PRUEBA_VENCIDA', 0)
    pasan(5 * 60)
    await esperarPeticion()

    expect(api.empresa).toHaveBeenCalledTimes(2)
    expect(anuncio()).toHaveTextContent(AVISO_CONSULTA)
  })

  it('mientras el estado no cambia no se vuelve a pedir la empresa', async () => {
    responde('PRUEBA', 12 * DIA)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()
    pasan(5 * 60)
    await esperarPeticion()

    expect(apiPrueba.estado).toHaveBeenCalledTimes(2)
    expect(api.empresa).toHaveBeenCalledTimes(1)
  })
})

describe('el reloj', () => {
  it('descuenta con performance.now() y no con la hora del equipo', async () => {
    const dateNow = vi.spyOn(Date, 'now')
    responde('PRUEBA', 5 * 3600 + 20 * 60 + 30)
    pintar(<ContadorPrueba rol="VENDEDOR" />)
    await esperarPeticion()
    expect(contador()).toHaveTextContent('Quedan 5 h 20 min de prueba')

    pasan(21 * 60)
    expect(contador()).toHaveTextContent('Quedan 4 h 59 min de prueba')

    // Adelantar el reloj del equipo un mes no cambia el contador.
    act(() => { vi.setSystemTime(new Date('2027-01-01T12:00:00-05:00')) })
    pasan(1)
    expect(contador()).toHaveTextContent('Quedan 4 h 59 min de prueba')
    expect(dateNow).not.toHaveBeenCalled()
  })

  it('vuelve a preguntar al servidor cada 5 minutos', async () => {
    responde('PRUEBA', 12 * DIA)
    pintar(<ContadorPrueba rol="VENDEDOR" />)
    await esperarPeticion()
    expect(apiPrueba.estado).toHaveBeenCalledTimes(1)

    pasan(5 * 60)
    await esperarPeticion()
    expect(apiPrueba.estado).toHaveBeenCalledTimes(2)
  })

  it('con la prueba vencida sigue preguntando cada 5 minutos: al activarse la cuenta sale del modo consulta', async () => {
    responde('PRUEBA_VENCIDA', 0)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()
    pasan(5 * 60 - 1)
    await esperarPeticion()
    expect(apiPrueba.estado).toHaveBeenCalledTimes(1)

    responde('ACTIVA')
    pasan(1)
    await esperarPeticion()
    expect(contador()).toHaveTextContent('Plan Crece')

    pasan(10 * 60)
    await esperarPeticion()
    expect(apiPrueba.estado).toHaveBeenCalledTimes(2)
  })

  it('al salir del modo consulta la región ya no dice que se está en él', async () => {
    responde('PRUEBA', 90)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()
    responde('PRUEBA_VENCIDA', 0)
    pasan(95)
    pasan(2)
    await esperarPeticion()
    expect(anuncio()).toHaveTextContent(AVISO_CONSULTA)

    responde('ACTIVA')
    pasan(5 * 60)
    await esperarPeticion()
    expect(contador()).toHaveTextContent('Plan Crece')
    expect(anuncio()).toHaveTextContent('')
    expect(anuncio().textContent).toBe('')
  })

  it.each(['ACTIVA', 'DESACTIVADA'])('con %s no vuelve a preguntar a los 5 minutos', async (estado) => {
    responde(estado)
    pintar(<ContadorPrueba rol="ADMINISTRADOR" />)
    await esperarPeticion()

    pasan(5 * 60)
    await esperarPeticion()
    pasan(5 * 60)
    await esperarPeticion()

    expect(apiPrueba.estado).toHaveBeenCalledTimes(1)
  })

  it('en PRUEBA, un fallo pasajero esconde el contador pero no apaga el sondeo', async () => {
    responde('PRUEBA', 12 * DIA)
    pintar(<ContadorPrueba rol="VENDEDOR" />)
    await esperarPeticion()

    vi.mocked(apiPrueba.estado).mockRejectedValueOnce(new Error('sin red'))
    pasan(5 * 60)
    await esperarPeticion()
    expect(contador()).toBeNull()

    pasan(5 * 60)
    await esperarPeticion()
    expect(apiPrueba.estado).toHaveBeenCalledTimes(3)
    expect(contador()).toHaveTextContent('Quedan 12 días de prueba')
  })

  it('al llegar a cero vuelve a preguntar y muestra lo que diga el servidor', async () => {
    responde('PRUEBA', 90)
    pintar(<ContadorPrueba rol="VENDEDOR" />)
    await esperarPeticion()
    expect(contador()).toHaveTextContent('Quedan 1 min de prueba')

    responde('PRUEBA_VENCIDA', 0)
    pasan(95)
    expect(contador()).toHaveTextContent('Quedan 0 min de prueba')
    // Un pequeño margen antes de volver a preguntar: en el último segundo el
    // servidor todavía puede contestar PRUEBA con 0.
    pasan(2)
    await esperarPeticion()

    expect(apiPrueba.estado).toHaveBeenCalledTimes(2)
    expect(contador()).toHaveTextContent(AVISO_CONSULTA)
  })

  it('al desmontarse deja de preguntar', async () => {
    responde('PRUEBA', 12 * DIA)
    const { unmount } = pintar(<ContadorPrueba rol="VENDEDOR" />)
    await esperarPeticion()
    unmount()

    pasan(15 * 60)
    expect(apiPrueba.estado).toHaveBeenCalledTimes(1)
  })
})

describe('en el armazón', () => {
  function montar() {
    return render(
      <MemoryRouter initialEntries={['/catalogo']}>
        <Routes>
          <Route element={<Armazon />}>
            <Route path="*" element={<h1>Contenido de la página</h1>} />
          </Route>
        </Routes>
      </MemoryRouter>,
    )
  }

  beforeEach(() => {
    sessionStorage.clear()
    guardarSesion({ token: 'abc', nombre: 'Ana', rol: 'ADMINISTRADOR' })
  })

  it('va en el encabezado', async () => {
    responde('PRUEBA', 12 * DIA)
    montar()
    await esperarPeticion()

    expect(within(screen.getByRole('banner')).getByText('Quedan 12 días de prueba')).toBeInTheDocument()
  })

  it('el buscador de productos va en el encabezado', async () => {
    responde('PRUEBA', 12 * DIA)
    montar()
    await esperarPeticion()

    expect(within(screen.getByRole('banner')).getByRole('search')).toBeInTheDocument()
  })

  it('el administrador de la plataforma no ve el buscador de productos', async () => {
    sessionStorage.clear()
    guardarSesion({ token: 'abc', nombre: 'Plataforma', rol: 'SUPER_ADMIN' })
    responde('PRUEBA', 12 * DIA)
    montar()
    await esperarPeticion()

    expect(within(screen.getByRole('banner')).queryByRole('search')).not.toBeInTheDocument()
  })

  it('si el contador falla el armazón sigue funcionando', async () => {
    vi.mocked(apiPrueba.estado).mockRejectedValue(new Error('500'))
    montar()
    await esperarPeticion()

    expect(screen.getByRole('heading', { name: 'Contenido de la página' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: /principal/i })).toBeInTheDocument()
    expect(within(screen.getByRole('banner')).queryByRole('status')).not.toBeInTheDocument()
  })
})
