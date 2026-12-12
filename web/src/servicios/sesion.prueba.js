import { beforeEach, describe, expect, it, vi } from 'vitest'
import { estadoDelLogo, guardarLogo } from './logoEnMemoria.js'
import {
  borrarSesion, esAdministrador, guardarSesion, haySesion, inicioSegunRol, leerSesion,
} from './sesion.js'

describe('sesión del navegador', () => {
  beforeEach(() => { sessionStorage.clear() })

  it('guarda y recupera', () => {
    guardarSesion({ token: 'abc', nombre: 'Ana' })
    expect(leerSesion().nombre).toBe('Ana')
    expect(haySesion()).toBe(true)
  })

  it('no guarda el token aunque el ingreso lo traiga', () => {
    guardarSesion({ token: 'secreto', usuarioId: 7, nombre: 'Ana' })
    expect(leerSesion()).toEqual({ usuarioId: 7, nombre: 'Ana' })
    expect(sessionStorage.getItem('sgip.sesion')).not.toContain('secreto')
  })

  it('una sesión guardada con token por una versión anterior se lee sin él', () => {
    sessionStorage.setItem('sgip.sesion', JSON.stringify({ token: 'viejo', usuarioId: 7, nombre: 'Ana' }))
    expect(leerSesion()).toEqual({ usuarioId: 7, nombre: 'Ana' })
  })

  it('una sesión vieja con token se vuelve a guardar sin él al leerla', () => {
    sessionStorage.setItem('sgip.sesion', JSON.stringify({ token: 'viejo', usuarioId: 7, nombre: 'Ana' }))
    leerSesion()
    expect(JSON.parse(sessionStorage.getItem('sgip.sesion'))).toEqual({ usuarioId: 7, nombre: 'Ana' })
  })

  it('un "null" guardado no cuenta como sesión', () => {
    sessionStorage.setItem('sgip.sesion', 'null')
    expect(leerSesion()).toBeNull()
    expect(haySesion()).toBe(false)
  })

  it('guardar una sesión nula no deja nada guardado', () => {
    guardarSesion(null)
    expect(sessionStorage.getItem('sgip.sesion')).toBeNull()
    expect(haySesion()).toBe(false)
  })

  it('sin sesión devuelve nulo', () => {
    expect(leerSesion()).toBeNull()
    expect(haySesion()).toBe(false)
  })

  it('un valor corrupto no deja la aplicación inservible', () => {
    sessionStorage.setItem('sgip.sesion', 'esto no es json')
    expect(leerSesion()).toBeNull()
    // Y además lo limpia, para no repetir el fallo en cada lectura.
    expect(sessionStorage.getItem('sgip.sesion')).toBeNull()
  })

  it('borrar también suelta la venta ambigua guardada: no pasa a quien entre después en la misma pestaña', () => {
    sessionStorage.setItem('sgip.venta-pendiente', '{}')
    guardarSesion({ token: 'abc' })
    borrarSesion()
    expect(sessionStorage.getItem('sgip.venta-pendiente')).toBeNull()
  })

  it('borrar vacía el logo en memoria: no pasa a quien entre después', () => {
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
    guardarLogo({ usuarioId: 1, promesa: Promise.resolve('blob:a'), url: 'blob:a' })
    borrarSesion()
    expect(estadoDelLogo()).toMatchObject({ promesa: null, url: null })
  })

  it('borrar deja la sesión vacía', () => {
    guardarSesion({ token: 'abc' })
    borrarSesion()
    expect(haySesion()).toBe(false)
  })
})

describe('inicio según el rol', () => {
  it.each([
    ['ADMINISTRADOR', '/panel'],
    // Quien vende empieza donde vende: en la caja.
    ['VENDEDOR', '/caja'],
    ['CLIENTE', '/catalogo'],
    // El backend no le sirve catálogo a quien no pertenece a una empresa.
    ['SUPER_ADMIN', '/plataforma/empresas'],
  ])('%s entra en %s', (rol, destino) => {
    expect(inicioSegunRol({ rol })).toBe(destino)
  })

  it('con la clave pendiente va a cambiarla, sea cual sea el rol', () => {
    expect(inicioSegunRol({ rol: 'SUPER_ADMIN', debeCambiarClave: true })).toBe('/cambiar-clave')
  })
})

describe('esAdministrador', () => {
  beforeEach(() => { sessionStorage.clear() })

  it.each([
    ['ADMINISTRADOR', true],
    ['VENDEDOR', false],
    ['CLIENTE', false],
    // Quien administra la plataforma no es el administrador de una tienda: no ve costos.
    ['SUPER_ADMIN', false],
  ])('%s: %s', (rol, esperado) => {
    expect(esAdministrador({ rol })).toBe(esperado)
  })

  it('sin sesión no lo es', () => {
    expect(esAdministrador()).toBe(false)
    expect(esAdministrador(null)).toBe(false)
  })

  it('por omisión mira la sesión abierta', () => {
    guardarSesion({ token: 't', rol: 'ADMINISTRADOR' })
    expect(esAdministrador()).toBe(true)
  })
})
