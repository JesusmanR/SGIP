import { readFileSync } from 'node:fs'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { CLAVE_TEMA, aplicarTema, guardarTema, iniciarTema, temaInicial } from './tema.js'

// Los colores de la barra se leen de tokens.css (como en instalable.prueba.js): el primer `:root {` es el
// tema claro y el primer `:root[data-tema="oscuro"]`, el oscuro.
const tokens = readFileSync('src/estilos/tokens.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
const lienzo = (selector) => tokens.match(new RegExp(`${selector}\\s*\\{([^}]*)\\}`))[1].match(/--lienzo:\s*(#[0-9A-Fa-f]{6})/)?.[1]
const LIENZO_CLARO = lienzo(':root')
const LIENZO_OSCURO = lienzo(':root\\[data-tema="oscuro"\\]')

/**
 * Ejecuta el script de tema de index.html con dos theme-color como los suyos, un tema guardado y el tema del
 * aparato simulados. Devuelve el tema que puso y el color de cada theme-color.
 */
function correrScriptIndex({ guardado = null, aparatoOscuro = false } = {}) {
  const html = readFileSync('index.html', 'utf8')
  const script = html.match(/<script>([\s\S]*?)<\/script>/)[1]
  const metas = [LIENZO_CLARO, LIENZO_OSCURO].map((content) => ({ content, setAttribute(n, v) { this[n] = v } }))
  const atributos = {}
  const documento = {
    documentElement: { setAttribute: (n, v) => (atributos[n] = v), style: {} },
    querySelectorAll: (selector) => (selector === 'meta[name="theme-color"]' ? metas : []),
  }
  const almacen = { getItem: (clave) => (clave === 'sgip.tema' ? guardado : null) }
  const matchMedia = (consulta) => ({ matches: consulta === '(prefers-color-scheme: dark)' && aparatoOscuro })
  new Function('document', 'localStorage', 'window', 'matchMedia', script)(documento, almacen, { matchMedia }, matchMedia)
  return { tema: atributos['data-tema'], barras: metas.map((m) => m.content) }
}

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

  it('aplicarTema actualiza theme-color', () => {
    // Como index.html: uno por cada preferencia del sistema. La elección a mano manda sobre los dos.
    const metas = ['light', 'dark'].map((esquema) => {
      const m = document.createElement('meta')
      m.setAttribute('name', 'theme-color')
      m.setAttribute('media', `(prefers-color-scheme: ${esquema})`)
      m.setAttribute('content', esquema === 'light' ? LIENZO_CLARO : LIENZO_OSCURO)
      document.head.appendChild(m)
      return m
    })
    try {
      // El color de cada tema es su --lienzo de tokens.css.
      expect(LIENZO_CLARO).toMatch(/^#[0-9A-F]{6}$/i)
      expect(LIENZO_OSCURO).toMatch(/^#[0-9A-F]{6}$/i)
      expect(LIENZO_OSCURO).not.toBe(LIENZO_CLARO)
      aplicarTema('oscuro')
      for (const m of metas) expect(m.getAttribute('content')).toBe(LIENZO_OSCURO)
      aplicarTema('claro')
      for (const m of metas) expect(m.getAttribute('content')).toBe(LIENZO_CLARO)
    } finally {
      for (const m of metas) m.remove()
    }
    expect(document.querySelector('meta[name="theme-color"]')).toBeNull()
    expect(() => aplicarTema('oscuro')).not.toThrow()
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

  it('el script de index.html también pone los dos theme-color del tema elegido', () => {
    const html = readFileSync('index.html', 'utf8')
    // El script busca las etiquetas al correr: tienen que estar antes que él.
    expect(html.indexOf('<meta name="theme-color"')).toBeGreaterThan(-1)
    expect(html.lastIndexOf('<meta name="theme-color"')).toBeLessThan(html.indexOf('<script>'))
    // Lo elegido a mano manda sobre el aparato, como en aplicarTema.
    expect(correrScriptIndex({ guardado: 'oscuro', aparatoOscuro: false })).toEqual({ tema: 'oscuro', barras: [LIENZO_OSCURO, LIENZO_OSCURO] })
    expect(correrScriptIndex({ guardado: 'claro', aparatoOscuro: true })).toEqual({ tema: 'claro', barras: [LIENZO_CLARO, LIENZO_CLARO] })
    expect(correrScriptIndex({ aparatoOscuro: true })).toEqual({ tema: 'oscuro', barras: [LIENZO_OSCURO, LIENZO_OSCURO] })
    expect(correrScriptIndex({ guardado: 'morado' })).toEqual({ tema: 'claro', barras: [LIENZO_CLARO, LIENZO_CLARO] })
  })
})
