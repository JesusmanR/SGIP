import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { imprimirRecibo } from './imprimir.js'

function montarRecibo(extra = '') {
  document.body.innerHTML = `<div id="root"><div class="recibo">${extra}<p>Black Steel Parts</p></div></div>`
}

/** Una imagen del recibo que aún no termina de cargar. */
function imagenSinCargar() {
  const img = document.createElement('img')
  img.className = 'recibo-logo'
  Object.defineProperty(img, 'complete', { value: false, configurable: true })
  document.querySelector('.recibo').prepend(img)
  return img
}

describe('imprimirRecibo', () => {
  beforeEach(() => { montarRecibo(); window.print = vi.fn() })
  afterEach(() => {
    vi.useRealTimers()
    window.dispatchEvent(new Event('afterprint'))
    document.body.innerHTML = ''
    document.head.querySelectorAll('style').forEach((s) => s.remove())
  })

  it('fija una página de 80 mm de ancho y de alto igual al recibo (CSS válido, sin "auto")', async () => {
    await imprimirRecibo()
    const css = [...document.head.querySelectorAll('style[data-impresion-recibo]')].map((s) => s.textContent).join('')
    expect(css).toMatch(/@page\s*\{\s*size:\s*80mm\s+\d+(\.\d+)?mm/)
    expect(css).not.toMatch(/auto/)
  })

  it('llama a window.print una sola vez, con una copia del recibo lista para imprimir', async () => {
    await imprimirRecibo()
    expect(window.print).toHaveBeenCalledTimes(1)
    expect(document.querySelectorAll('.recibo-impresion .recibo')).toHaveLength(1)
  })

  it('quita el estilo y la copia al terminar de imprimir', async () => {
    await imprimirRecibo()
    window.dispatchEvent(new Event('afterprint'))
    expect(document.head.querySelector('style[data-impresion-recibo]')).toBeNull()
    expect(document.querySelector('.recibo-impresion')).toBeNull()
  })

  it('si el navegador nunca avisa del fin, lo quita por el plazo de seguridad', async () => {
    vi.useFakeTimers()
    await imprimirRecibo()
    vi.advanceTimersByTime(60_000)
    expect(document.head.querySelector('style[data-impresion-recibo]')).toBeNull()
  })

  it('si no hay recibo en pantalla no imprime nada', async () => {
    document.body.innerHTML = ''
    await imprimirRecibo()
    expect(window.print).not.toHaveBeenCalled()
  })

  it('si print lanza un error, limpia igual y la promesa se rechaza', async () => {
    window.print = vi.fn(() => { throw new Error('x') })
    await expect(imprimirRecibo()).rejects.toThrow('x')
    expect(document.head.querySelector('style[data-impresion-recibo]')).toBeNull()
    expect(document.querySelector('.recibo-impresion')).toBeNull()
  })

  it('con una imagen sin cargar imprime a los 2 s y no antes', async () => {
    vi.useFakeTimers()
    imagenSinCargar()
    const promesa = imprimirRecibo()
    await vi.advanceTimersByTimeAsync(1999)
    expect(window.print).not.toHaveBeenCalled()
    await vi.advanceTimersByTimeAsync(1)
    await promesa
    expect(window.print).toHaveBeenCalledTimes(1)
  })

  it('al vencer el plazo de 2 s quita los oyentes load y error de la imagen pendiente', async () => {
    vi.useFakeTimers()
    const img = imagenSinCargar()
    const quitar = vi.spyOn(img, 'removeEventListener')
    const promesa = imprimirRecibo()
    expect(quitar).not.toHaveBeenCalled()
    await vi.advanceTimersByTimeAsync(2000)
    await promesa
    const tipos = quitar.mock.calls.map(([tipo]) => tipo)
    expect(tipos).toEqual(expect.arrayContaining(['load', 'error']))
  })

  it('si la imagen dispara load, imprime en seguida', async () => {
    vi.useFakeTimers()
    const img = imagenSinCargar()
    const promesa = imprimirRecibo()
    img.dispatchEvent(new Event('load'))
    await promesa
    expect(window.print).toHaveBeenCalledTimes(1)
  })

  it('si la imagen falla (error), imprime igual en seguida', async () => {
    vi.useFakeTimers()
    const img = imagenSinCargar()
    const promesa = imprimirRecibo()
    img.dispatchEvent(new Event('error'))
    await promesa
    expect(window.print).toHaveBeenCalledTimes(1)
  })

  it('dos llamadas seguidas imprimen una sola vez y devuelven la misma promesa', async () => {
    const a = imprimirRecibo()
    const b = imprimirRecibo()
    expect(b).toBe(a)
    await a
    expect(window.print).toHaveBeenCalledTimes(1)
  })

  it('terminada una impresión, otra llamada imprime de nuevo', async () => {
    await imprimirRecibo()
    await imprimirRecibo()
    expect(window.print).toHaveBeenCalledTimes(2)
  })
})
