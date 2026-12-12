import { useEffect, useId, useRef, useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import Icono from './comun/Icono.jsx'

// Acciones de creación de la barra superior. `roles` es quién la ve: el vendedor no crea productos
// (solo el administrador los da de alta, en el catálogo).
const VENDEN = ['ADMINISTRADOR', 'VENDEDOR']
const ACCIONES = [
  { texto: 'Nueva venta', icono: 'cart', destino: '/caja', roles: VENDEN },
  { texto: 'Nueva cotización', icono: 'invoice', destino: '/cotizaciones/nueva', roles: VENDEN },
  { texto: 'Nuevo producto', icono: 'box', destino: '/catalogo?nuevo=1', roles: ['ADMINISTRADOR'] },
  { texto: 'Nuevo cliente', icono: 'users', destino: '/clientes?nuevo=1', roles: VENDEN },
]

/**
 * Botón «Nuevo» de la barra superior: abre un menú con las acciones de creación del rol.
 * Teclado: Enter o Espacio abren y enfocan la primera opción; flechas, Inicio y Fin se mueven;
 * Esc cierra y devuelve el foco al botón. Un clic fuera también cierra.
 * El cliente y el administrador de la plataforma no crean nada aquí: no se dibuja.
 */
export default function MenuNuevo({ rol }) {
  const navegar = useNavigate()
  const { pathname } = useLocation()
  const id = useId()
  const [abierto, setAbierto] = useState(false)
  const raiz = useRef(null)
  const boton = useRef(null)
  const items = useRef([])
  // Abrir con teclado enfoca la primera opción; abrir con el ratón no.
  const enfocarAlAbrir = useRef(false)
  const acciones = ACCIONES.filter((a) => a.roles.includes(rol))

  useEffect(() => {
    // Efecto 1: abierto el menú, un clic fuera lo cierra.
    if (!abierto) return undefined
    function alPulsar(e) {
      if (!raiz.current?.contains(e.target)) setAbierto(false)
    }
    document.addEventListener('pointerdown', alPulsar)
    return () => document.removeEventListener('pointerdown', alPulsar)
  }, [abierto])

  useEffect(() => {
    // Efecto 2: al abrir con teclado el foco entra en la primera opción.
    if (abierto && enfocarAlAbrir.current) items.current[0]?.focus()
    enfocarAlAbrir.current = false
  }, [abierto])

  if (acciones.length === 0) return null

  function cerrar(devolverFoco) {
    setAbierto(false)
    if (devolverFoco) boton.current?.focus()
  }

  function alTeclearBoton(e) {
    if (e.key === 'Enter' || e.key === ' ' || e.key === 'ArrowDown') {
      // preventDefault evita el clic sintético de Enter/Espacio, que lo cerraría de nuevo.
      e.preventDefault()
      // Ya abierto con el ratón: el foco sigue en el botón y debe pasar a la primera opción.
      if (abierto) items.current[0]?.focus()
      else { enfocarAlAbrir.current = true; setAbierto(true) }
    }
  }

  function alTeclearMenu(e) {
    const total = acciones.length
    const actual = items.current.indexOf(document.activeElement)
    const mover = (i) => { e.preventDefault(); items.current[(i + total) % total]?.focus() }
    if (e.key === 'ArrowDown') mover(actual + 1)
    else if (e.key === 'ArrowUp') mover(actual - 1)
    else if (e.key === 'Home') mover(0)
    else if (e.key === 'End') mover(total - 1)
    else if (e.key === 'Tab') cerrar(false)
  }

  // Esc cierra desde el botón o desde una opción; no llega al resto de la barra.
  function alTeclearRaiz(e) {
    if (e.key === 'Escape' && abierto) { e.preventDefault(); e.stopPropagation(); cerrar(true) }
  }

  function elegir(destino) {
    setAbierto(false)
    // Si la ruta no cambia (Nuevo producto estando en /catalogo) el foco no puede caer al <body>:
    // vuelve al botón, y un diálogo que se abra después lo toma por su cuenta.
    if (destino.split('?')[0] === pathname) boton.current?.focus()
    navegar(destino)
  }

  return (
    <div ref={raiz} className="menu-nuevo" onKeyDown={alTeclearRaiz}>
      <button
        ref={boton}
        type="button"
        className="quick-add"
        id={`${id}-boton`}
        aria-label="Nuevo"
        aria-haspopup="menu"
        aria-expanded={abierto}
        aria-controls={abierto ? id : undefined}
        onKeyDown={alTeclearBoton}
        onClick={() => setAbierto((a) => !a)}
      >
        <Icono nombre="plus" tamano={16} />
        <span className="quick-add-texto" aria-hidden="true">Nuevo</span>
      </button>
      {abierto && (
        <div id={id} role="menu" aria-labelledby={`${id}-boton`} className="menu-nuevo-lista" onKeyDown={alTeclearMenu}>
          {acciones.map((a, i) => (
            <button
              key={a.destino}
              ref={(el) => { items.current[i] = el }}
              type="button"
              role="menuitem"
              className="menu-nuevo-opcion"
              onClick={() => elegir(a.destino)}
            >
              <Icono nombre={a.icono} tamano={16} />
              {a.texto}
            </button>
          ))}
        </div>
      )}
    </div>
  )
}
