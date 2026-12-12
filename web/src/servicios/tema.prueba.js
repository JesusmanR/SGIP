import { readFileSync } from 'node:fs'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { CLAVE_TEMA, aplicarTema, guardarTema, iniciarTema, temaInicial } from './tema.js'

function sistemaOscuro(oscuro) {
  window.matchMedia = vi.fn().mockImplementation((consulta) => ({
    matches: oscuro && consulta === '(prefers-color-scheme: dark)',
    media: consulta,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
  }))
}

describe('tema', () => {
  beforeEach(() => {
    localStorage.clear()
    document.documentElement.removeAttribute('data-tema')
    document.documentElement.style.colorScheme = ''
    sistemaOscuro(false)
  })
  afterEach(() => { vi.restoreAllMocks() })

  it('sin nada guardado y con el sistema oscuro, empieza oscuro', () => {
    sistemaOscuro(true)
    expect(temaInicial()).toBe('oscuro')
  })

  it('sin nada guardado y con el sistema claro, empieza claro', () => {
    expect(temaInicial()).toBe('claro')
  })

  it('lo guardado manda sobre el sistema', () => {
    sistemaOscuro(true)
    localStorage.setItem(CLAVE_TEMA, 'claro')
    expect(temaInicial()).toBe('claro')
    sistemaOscuro(false)
    localStorage.setItem(CLAVE_TEMA, 'oscuro')
    expect(temaInicial()).toBe('oscuro')
  })

  it('un valor guardado inválido se ignora', () => {
    sistemaOscuro(true)
    localStorage.setItem(CLAVE_TEMA, 'morado')
    expect(temaInicial()).toBe('oscuro')
  })

  it('sin matchMedia ni almacenamiento legible, empieza claro', () => {
    window.matchMedia = undefined
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('bloqueado') })
    expect(temaInicial()).toBe('claro')
  })

  it('aplicarTema pone data-tema y el color-scheme', () => {
    aplicarTema('oscuro')
    expect(document.documentElement.getAttribute('data-tema')).toBe('oscuro')
    expect(document.documentElement.style.colorScheme).toBe('dark')
    aplicarTema('claro')
    expect(document.documentElement.getAttribute('data-tema')).toBe('claro')
    expect(document.documentElement.style.colorScheme).toBe('light')
  })

  it('guardarTema recuerda la elección y no falla si el navegador no deja guardar', () => {
    guardarTema('oscuro')
    expect(localStorage.getItem(CLAVE_TEMA)).toBe('oscuro')
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('lleno') })
    expect(() => guardarTema('claro')).not.toThrow()
  })

  it('iniciarTema aplica el tema inicial', () => {
    sistemaOscuro(true)
    iniciarTema()
    expect(document.documentElement.getAttribute('data-tema')).toBe('oscuro')
  })

  it('el tema se aplica antes de pintar React: main.jsx y un script de index.html', () => {
    const main = readFileSync('src/main.jsx', 'utf8')
    expect(main.indexOf('iniciarTema()')).toBeGreaterThan(-1)
    expect(main.indexOf('iniciarTema()')).toBeLessThan(main.indexOf('createRoot('))
    const html = readFileSync('index.html', 'utf8')
    expect(html).toMatch(/<script>[^<]*sgip\.tema[^<]*data-tema[^<]*<\/script>/)
    expect(html.indexOf('sgip.tema')).toBeLessThan(html.indexOf('type="module"'))
    expect(CLAVE_TEMA).toBe('sgip.tema')
  })
})
