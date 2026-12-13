import { afterEach, describe, expect, it, vi } from 'vitest'
import { CLAVE_MENU_PLEGADO, guardarMenuPlegado, leerMenuPlegado } from './menuPlegado.js'

describe('preferencia del menú plegado', () => {
  afterEach(() => { vi.restoreAllMocks(); localStorage.clear() })

  it('usa la clave sgip.menu.plegado', () => {
    expect(CLAVE_MENU_PLEGADO).toBe('sgip.menu.plegado')
  })

  it('arranca desplegado si no hay nada guardado o lo guardado no vale', () => {
    expect(leerMenuPlegado()).toBe(false)
    localStorage.setItem(CLAVE_MENU_PLEGADO, 'quizá')
    expect(leerMenuPlegado()).toBe(false)
  })

  it('guarda "1" al plegar y "0" al desplegar, y lo lee', () => {
    guardarMenuPlegado(true)
    expect(localStorage.getItem(CLAVE_MENU_PLEGADO)).toBe('1')
    expect(leerMenuPlegado()).toBe(true)
    guardarMenuPlegado(false)
    expect(localStorage.getItem(CLAVE_MENU_PLEGADO)).toBe('0')
    expect(leerMenuPlegado()).toBe(false)
  })

  it('si localStorage lanza, no rompe: lee desplegado y guardar no hace nada', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('bloqueado') })
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('bloqueado') })
    expect(leerMenuPlegado()).toBe(false)
    expect(() => guardarMenuPlegado(true)).not.toThrow()
  })
})
