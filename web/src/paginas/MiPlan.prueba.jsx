/**
 * «Mi plan» (/mi-plan): el plan de la empresa, lo que lleva usado y los tres planes para pedir otro.
 * El módulo de API va simulado; la empresa llega por el servicio compartido (`useEmpresaActual`).
 */
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../servicios/api.js', () => ({
  api: { empresa: vi.fn(), solicitarPlan: vi.fn() },
  ErrorApi: class extends Error {},
}))
vi.mock('../servicios/api/prueba.js', () => ({ apiPrueba: { estado: vi.fn() } }))

import MiPlan from './MiPlan.jsx'
import { api } from '../servicios/api.js'
import { apiPrueba } from '../servicios/api/prueba.js'
import { invalidarEmpresaActual, vaciarEmpresaActual } from '../servicios/empresaActual.js'
import { guardarSesion } from '../servicios/sesion.js'

const TODAS = ['IMPORTAR_PRECIOS', 'INFORMES', 'DOMICILIOS', 'ENCARGOS', 'ORDENES_COMPRA', 'CATALOGO_QR']
const plan = (cambios = {}) => ({
  actual: 'CRECE', efectivo: 'CRECE', enPrueba: false, funciones: TODAS.slice(0, 4),
  limites: { usuarios: 5, productos: 5000 }, uso: { usuarios: 3, productos: 48 },
  solicitado: null, solicitadoEn: null, ...cambios,
})
const empresa = (miPlan) => ({ nombreComercial: 'Tienda', razonSocial: 'Tienda S.A.S.', logoUrl: null, plan: 'Crece', miPlan })

function montar() {
  return render(<MemoryRouter><MiPlan /></MemoryRouter>)
}
const tarjeta = (nombre) => screen.getByRole('article', { name: `Plan ${nombre}` })

afterEach(() => vi.useRealTimers())

beforeEach(() => {
  sessionStorage.clear()
  guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
  vaciarEmpresaActual()
  api.empresa.mockReset()
  api.solicitarPlan.mockReset()
  apiPrueba.estado.mockReset()
  apiPrueba.estado.mockResolvedValue({ estado: 'ACTIVA', venceEn: null, segundosRestantes: null })
  api.empresa.mockResolvedValue(empresa(plan()))
})

describe('Mi plan: estado', () => {
  it('carga y luego dice el plan actual con un solo título', async () => {
    montar()
    expect(screen.getByRole('status')).toHaveTextContent(/cargando/i)
    expect(await screen.findByRole('heading', { level: 1, name: 'Mi plan' })).toBeInTheDocument()
    expect(screen.getByText(/tu plan actual es/i)).toHaveTextContent('Tu plan actual es Crece.')
  })

  it('si no se puede leer la empresa, dice qué pasó y deja reintentar', async () => {
    api.empresa.mockRejectedValueOnce(new Error('Falló la base'))
    montar()
    expect(await screen.findByRole('alert')).toHaveTextContent('Falló la base')
    await userEvent.click(screen.getByRole('button', { name: /reintentar/i }))
    expect(await screen.findByText('Tu plan actual es Crece.')).toBeInTheDocument()
  })

  it('con la prueba vigente dice que tiene todo el plan Pro hasta la fecha en que vence', async () => {
    api.empresa.mockResolvedValue(empresa(plan({ actual: 'EMPRENDE', efectivo: 'PRO', enPrueba: true, funciones: TODAS, limites: { usuarios: 15, productos: null } })))
    apiPrueba.estado.mockResolvedValue({ estado: 'PRUEBA', venceEn: '2027-01-30T12:00:00-05:00', segundosRestantes: 3000000 })
    montar()
    expect(await screen.findByText(/tienes todo el plan pro hasta 30 ene 2027/i)).toBeInTheDocument()
    // Lo guardado sigue siendo Emprende: es el plan que quedará al terminar la prueba.
    expect(screen.getByText('Tu plan actual es Emprende.')).toBeInTheDocument()
  })

  it('con la prueba vigente y sin poder leer la fecha, no inventa ninguna', async () => {
    api.empresa.mockResolvedValue(empresa(plan({ efectivo: 'PRO', enPrueba: true })))
    apiPrueba.estado.mockRejectedValue(new Error('No'))
    montar()
    expect(await screen.findByText(/tienes todo el plan pro durante tu prueba gratuita/i)).toBeInTheDocument()
  })

  it('fuera de la prueba no habla de prueba y no pregunta por ella', async () => {
    montar()
    await screen.findByText('Tu plan actual es Crece.')
    expect(screen.queryByText(/prueba gratuita/i)).not.toBeInTheDocument()
    expect(apiPrueba.estado).not.toHaveBeenCalled()
  })
})

describe('Mi plan: uso', () => {
  it('dice cuánto lleva de cada límite', async () => {
    montar()
    const uso = await screen.findByRole('region', { name: /lo que usas/i })
    expect(within(uso).getByText('3 de 5 usuarios')).toBeInTheDocument()
    expect(within(uso).getByText('48 de 5.000 productos')).toBeInTheDocument()
  })

  it('sin tope de productos lo dice con palabras', async () => {
    api.empresa.mockResolvedValue(empresa(plan({ actual: 'PRO', efectivo: 'PRO', limites: { usuarios: 15, productos: null }, uso: { usuarios: 1, productos: 1200 } })))
    montar()
    const uso = await screen.findByRole('region', { name: /lo que usas/i })
    expect(within(uso).getByText('1 de 15 usuarios')).toBeInTheDocument()
    expect(within(uso).getByText('1.200 productos, sin límite')).toBeInTheDocument()
  })
})

describe('Mi plan: los tres planes', () => {
  it('muestra los tres con los textos de la landing', async () => {
    montar()
    await screen.findByText('Tu plan actual es Crece.')
    expect(within(tarjeta('Emprende')).getByText('Hasta 1.000 productos')).toBeInTheDocument()
    expect(within(tarjeta('Crece')).getByText('Importar listas de precios')).toBeInTheDocument()
    expect(within(tarjeta('Pro')).getByText('Productos ilimitados')).toBeInTheDocument()
  })

  it('«Solicitar este plan» no aparece en el plan actual, y la tarjeta lo marca', async () => {
    montar()
    await screen.findByText('Tu plan actual es Crece.')
    expect(within(tarjeta('Crece')).queryByRole('button')).not.toBeInTheDocument()
    expect(within(tarjeta('Crece')).getByText(/tu plan actual/i)).toBeInTheDocument()
    expect(within(tarjeta('Emprende')).getByRole('button', { name: 'Solicitar este plan (plan Emprende)' })).toBeInTheDocument()
    expect(within(tarjeta('Pro')).getByRole('button', { name: 'Solicitar este plan (plan Pro)' })).toBeInTheDocument()
  })

  it('ningún botón habla de pagar, cobrar o comprar', async () => {
    montar()
    await screen.findByText('Tu plan actual es Crece.')
    for (const boton of screen.getAllByRole('button')) expect(boton).not.toHaveAccessibleName(/pag|cobr|compr|precio/i)
  })

  it('solicitar un plan llama al servidor, dice que quedó pendiente y lleva el foco al mensaje', async () => {
    api.solicitarPlan.mockResolvedValue(null)
    montar()
    await screen.findByText('Tu plan actual es Crece.')
    await userEvent.click(within(tarjeta('Pro')).getByRole('button', { name: 'Solicitar este plan (plan Pro)' }))
    expect(api.solicitarPlan).toHaveBeenCalledExactlyOnceWith('PRO')
    const mensaje = await screen.findByText(/solicitaste el plan pro el .+\. quedará activo cuando lo confirmemos\./i)
    expect(mensaje.closest('[role="status"]')).not.toBeNull()
    await waitFor(() => expect(mensaje.closest('[tabindex="-1"]')).toHaveFocus())
    // Ya está pedido: no se vuelve a ofrecer sobre esa tarjeta.
    expect(within(tarjeta('Pro')).queryByRole('button')).not.toBeInTheDocument()
    expect(within(tarjeta('Pro')).getByText(/plan solicitado/i)).toBeInTheDocument()
  })

  it('con una solicitud pendiente del servidor, la muestra con su fecha', async () => {
    api.empresa.mockResolvedValue(empresa(plan({ solicitado: 'PRO', solicitadoEn: '2026-12-10T09:30:00' })))
    montar()
    expect(await screen.findByText('Solicitaste el plan Pro el 10 dic 2026. Quedará activo cuando lo confirmemos.')).toBeInTheDocument()
    expect(within(tarjeta('Emprende')).getByRole('button', { name: 'Solicitar este plan (plan Emprende)' })).toBeInTheDocument()
  })

  it('si el servidor rechaza la solicitud, lo dice, lleva el foco al error y deja volver a intentar', async () => {
    api.solicitarPlan.mockRejectedValueOnce(Object.assign(new Error('Ese ya es tu plan.'), { estado: 400 }))
    montar()
    await screen.findByText('Tu plan actual es Crece.')
    await userEvent.click(within(tarjeta('Emprende')).getByRole('button', { name: 'Solicitar este plan (plan Emprende)' }))
    const alerta = await screen.findByRole('alert')
    expect(alerta).toHaveTextContent('Ese ya es tu plan.')
    await waitFor(() => expect(alerta.closest('[tabindex="-1"]')).toHaveFocus())
    expect(within(tarjeta('Emprende')).getByRole('button', { name: 'Solicitar este plan (plan Emprende)' })).toBeEnabled()
    expect(screen.queryByText(/solicitaste el plan/i)).not.toBeInTheDocument()
  })

  it('no envía dos veces la misma solicitud mientras espera', async () => {
    let terminar
    api.solicitarPlan.mockReturnValue(new Promise((r) => { terminar = r }))
    montar()
    await screen.findByText('Tu plan actual es Crece.')
    const boton = within(tarjeta('Pro')).getByRole('button', { name: 'Solicitar este plan (plan Pro)' })
    await userEvent.click(boton)
    await userEvent.click(within(tarjeta('Pro')).getByRole('button'))
    expect(api.solicitarPlan).toHaveBeenCalledTimes(1)
    terminar(null)
    await screen.findByText(/solicitaste el plan pro/i)
  })

  it('la fecha de la solicitud es la de Colombia: a las 8 p. m. del 12 (01:00 UTC del 13) sigue siendo 12 dic', async () => {
    api.solicitarPlan.mockResolvedValue(null)
    montar()
    await screen.findByText('Tu plan actual es Crece.')
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date('2026-12-13T01:00:00Z'))
    await userEvent.click(within(tarjeta('Pro')).getByRole('button', { name: 'Solicitar este plan (plan Pro)' }))
    expect(await screen.findByText('Solicitaste el plan Pro el 12 dic 2026. Quedará activo cuando lo confirmemos.')).toBeInTheDocument()
  })

  it('cuando llega la solicitud del servidor, manda su fecha sobre la del momento del clic', async () => {
    api.solicitarPlan.mockImplementation(async () => {
      api.empresa.mockResolvedValue(empresa(plan({ solicitado: 'PRO', solicitadoEn: '2026-12-10T09:30:00' })))
      invalidarEmpresaActual()
      return null
    })
    montar()
    await screen.findByText('Tu plan actual es Crece.')
    await userEvent.click(within(tarjeta('Pro')).getByRole('button', { name: 'Solicitar este plan (plan Pro)' }))
    expect(await screen.findByText('Solicitaste el plan Pro el 10 dic 2026. Quedará activo cuando lo confirmemos.')).toBeInTheDocument()
  })

  it('los dos botones tienen nombres distintos', async () => {
    montar()
    await screen.findByText('Tu plan actual es Crece.')
    expect(screen.getAllByRole('button').map((b) => b.textContent)).toEqual(['Solicitar este plan (plan Emprende)', 'Solicitar este plan (plan Pro)'])
  })
})

describe('Mi plan: por elegir (la empresa está en prueba, vigente o vencida)', () => {
  const PEDIR = 'Pide el plan que necesitas. Lo activamos cuando lo confirmemos; mientras tanto sigues con el actual.'
  const ELEGIR = 'Elige el plan con el que quieres seguir. Puedes cambiarlo hasta que lo activemos.'
  const vigente = (cambios) => plan({
    actual: 'EMPRENDE', efectivo: 'PRO', enPrueba: true, porElegir: true, funciones: TODAS,
    limites: { usuarios: 15, productos: null }, ...cambios,
  })
  const vencida = (cambios) => plan({
    actual: 'EMPRENDE', efectivo: 'EMPRENDE', enPrueba: false, porElegir: true, funciones: [],
    limites: { usuarios: 2, productos: 1000 }, ...cambios,
  })
  const tuPlan = () => screen.findByRole('region', { name: 'Tu plan' })
  const botones = () => screen.getAllByRole('button').map((b) => b.textContent)
  const TRES = ['Elegir este plan (plan Emprende)', 'Elegir este plan (plan Crece)', 'Elegir este plan (plan Pro)']

  beforeEach(() => {
    apiPrueba.estado.mockResolvedValue({ estado: 'PRUEBA', venceEn: '2027-01-30T12:00:00-05:00', segundosRestantes: 3000000 })
  })

  /** Ninguna tarjeta es «la actual»: en prueba todavía no se ha contratado nada. */
  function nadaEsElActual() {
    expect(screen.queryByText(/tu plan actual/i)).not.toBeInTheDocument()
    expect(document.querySelector('.mi-plan-tarjeta--actual')).toBeNull()
  }

  it('sin porElegir pide como siempre', async () => {
    api.empresa.mockResolvedValue(empresa(plan({ porElegir: false })))
    montar()
    expect(await screen.findByText('Tu plan actual es Crece.')).toBeInTheDocument()
    expect(within(tarjeta('Crece')).getByText('Tu plan actual')).toBeInTheDocument()
    expect(screen.getByText(PEDIR)).toBeInTheDocument()
    expect(botones()).toEqual(['Solicitar este plan (plan Emprende)', 'Solicitar este plan (plan Pro)'])
  })

  it('con la prueba vigente invita a elegir hasta la fecha, y los tres planes se pueden elegir', async () => {
    api.empresa.mockResolvedValue(empresa(vigente()))
    montar()
    expect(await screen.findByText('Tienes todo el plan Pro hasta el 30 ene 2027. Elige con cuál quieres seguir.')).toBeInTheDocument()
    expect(screen.queryByText(/al terminar, tu plan será/i)).not.toBeInTheDocument()
    expect(screen.getByText(ELEGIR)).toBeInTheDocument()
    nadaEsElActual()
    expect(botones()).toEqual(TRES)
  })

  it('con la prueba vigente y sin poder leer la fecha, no inventa ninguna', async () => {
    apiPrueba.estado.mockRejectedValue(new Error('No'))
    api.empresa.mockResolvedValue(empresa(vigente()))
    montar()
    expect(await screen.findByText('Tienes todo el plan Pro durante tu prueba gratuita. Elige con cuál quieres seguir.')).toBeInTheDocument()
  })

  it('con la prueba vencida dice para qué elegir, y los tres planes se pueden elegir', async () => {
    api.empresa.mockResolvedValue(empresa(vencida()))
    montar()
    expect(await screen.findByText('Tu prueba terminó. Elige un plan para volver a registrar ventas y cambios.')).toBeInTheDocument()
    expect(screen.queryByText(/tienes todo el plan pro/i)).not.toBeInTheDocument()
    expect(screen.getByText(ELEGIR)).toBeInTheDocument()
    nadaEsElActual()
    expect(botones()).toEqual(TRES)
  })

  it('ya eligió el plan que tiene guardado: lo dice sin repetir «Elige…» y deja cambiar a los otros dos', async () => {
    api.empresa.mockResolvedValue(empresa(vigente({ solicitado: 'EMPRENDE', solicitadoEn: '2026-12-21T09:30:00' })))
    montar()
    const region = await tuPlan()
    expect(within(region).getByText('Elegiste el plan Emprende el 21 dic 2026. Te escribiremos para el pago y activarlo.')).toBeInTheDocument()
    expect(await within(region).findByText('Tienes todo el plan Pro hasta el 30 ene 2027.')).toBeInTheDocument()
    expect(region).not.toHaveTextContent(/elige /i)
    expect(within(tarjeta('Emprende')).getByText('Plan elegido')).toBeInTheDocument()
    nadaEsElActual()
    expect(botones()).toEqual([TRES[1], TRES[2]])
  })

  it('ya eligió y la prueba venció: tampoco repite «Elige…»', async () => {
    api.empresa.mockResolvedValue(empresa(vencida({ solicitado: 'CRECE', solicitadoEn: '2026-12-21T09:30:00' })))
    montar()
    const region = await tuPlan()
    expect(within(region).getByText('Elegiste el plan Crece el 21 dic 2026. Te escribiremos para el pago y activarlo.')).toBeInTheDocument()
    expect(within(region).getByText('Tu prueba terminó.')).toBeInTheDocument()
    expect(region).not.toHaveTextContent(/elige /i)
    expect(within(tarjeta('Crece')).getByText('Plan elegido')).toBeInTheDocument()
    expect(botones()).toEqual([TRES[0], TRES[2]])
  })

  it('elegir el plan guardado lo manda al servidor, dice qué sigue y lleva el foco al mensaje', async () => {
    api.solicitarPlan.mockResolvedValue(null)
    api.empresa.mockResolvedValue(empresa(vigente()))
    montar()
    await tuPlan()
    await userEvent.click(screen.getByRole('button', { name: TRES[0] }))
    expect(api.solicitarPlan).toHaveBeenCalledExactlyOnceWith('EMPRENDE')
    const mensaje = await screen.findByText(/^Elegiste el plan Emprende el .+\. Te escribiremos para el pago y activarlo\.$/)
    await waitFor(() => expect(mensaje.closest('[tabindex="-1"]')).toHaveFocus())
    expect(within(tarjeta('Emprende')).getByText('Plan elegido')).toBeInTheDocument()
  })

  it('cuando la plataforma activa el plan elegido, ya no dice que está pendiente', async () => {
    api.solicitarPlan.mockResolvedValue(null)
    api.empresa.mockResolvedValue(empresa(vigente()))
    montar()
    await tuPlan()
    await userEvent.click(screen.getByRole('button', { name: TRES[1] }))
    await screen.findByText(/^Elegiste el plan Crece/)

    api.empresa.mockResolvedValue(empresa(plan({ porElegir: false })))
    act(() => invalidarEmpresaActual())

    const actual = await screen.findByText('Tu plan actual es Crece.')
    expect(actual.closest('section')).not.toHaveTextContent(/elegiste|solicitaste|quedará activo/i)
    expect(within(tarjeta('Crece')).getByText('Tu plan actual')).toBeInTheDocument()
  })

  it('con la prueba vencida y más de lo que permite el plan guardado, no dice que se puede seguir trabajando', async () => {
    api.empresa.mockResolvedValue(empresa(vencida({ uso: { usuarios: 3, productos: 1200 } })))
    montar()
    const uso = await screen.findByRole('region', { name: /lo que usas/i })
    expect(within(uso).getByText('Tienes más usuarios activos de los que permite el plan Emprende. Con ese plan no podrás crear más hasta desactivar alguno.')).toBeInTheDocument()
    expect(within(uso).getByText('Tienes más productos de los que permite el plan Emprende. Con ese plan no podrás crear más.')).toBeInTheDocument()
    expect(screen.queryByText(/seguir trabajando/i)).not.toBeInTheDocument()
  })
})

describe('Mi plan: más de lo que permite el plan', () => {
  const PASADO = 'Tienes más usuarios activos de los que permite tu plan. Puedes seguir trabajando, pero no crear más hasta desactivar alguno o mejorar tu plan.'
  const PASADOS = 'Tienes más productos de los que permite tu plan. Puedes seguir trabajando, pero no crear más hasta mejorar tu plan.'

  it('con más usuarios que el límite lo dice junto al uso', async () => {
    api.empresa.mockResolvedValue(empresa(plan({ limites: { usuarios: 2, productos: 1000 }, uso: { usuarios: 3, productos: 48 } })))
    montar()
    const uso = await screen.findByRole('region', { name: /lo que usas/i })
    expect(within(uso).getByText('3 de 2 usuarios')).toBeInTheDocument()
    expect(within(uso).getByText(PASADO)).toBeInTheDocument()
    expect(within(uso).queryByText(PASADOS)).not.toBeInTheDocument()
  })

  it('con más productos que el límite lo dice junto al uso', async () => {
    api.empresa.mockResolvedValue(empresa(plan({ limites: { usuarios: 5, productos: 1000 }, uso: { usuarios: 1, productos: 1200 } })))
    montar()
    const uso = await screen.findByRole('region', { name: /lo que usas/i })
    expect(within(uso).getByText(PASADOS)).toBeInTheDocument()
    expect(within(uso).queryByText(PASADO)).not.toBeInTheDocument()
  })

  it('justo en el límite, por debajo o con productos sin tope no avisa nada', async () => {
    api.empresa.mockResolvedValue(empresa(plan({ limites: { usuarios: 3, productos: 48 }, uso: { usuarios: 3, productos: 48 } })))
    const { unmount } = montar()
    await screen.findByRole('region', { name: /lo que usas/i })
    expect(screen.queryByText(/tienes más/i)).not.toBeInTheDocument()
    unmount()
    vaciarEmpresaActual()
    api.empresa.mockResolvedValue(empresa(plan({ limites: { usuarios: 15, productos: null }, uso: { usuarios: 2, productos: 99999 } })))
    montar()
    await screen.findByRole('region', { name: /lo que usas/i })
    expect(screen.queryByText(/tienes más/i)).not.toBeInTheDocument()
  })
})
