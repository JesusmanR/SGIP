import { useEffect, useRef } from 'react'
import { Link, useLocation } from 'react-router'
import { iniciales } from './comun/Avatar.jsx'
import Icono from './comun/Icono.jsx'
import MarcaSgip from './comun/MarcaSgip.jsx'
import TarjetaNegocio from './TarjetaNegocio.jsx'
import { useMiPlan } from '../hooks/useMiPlan.js'
import { useInstalacion } from '../servicios/useInstalacion.js'
import { etiquetaDeRol, seccionDe, seccionesDe } from '../secciones.js'
import { incluye } from '../servicios/plan.js'
import { inicioSegunRol, leerSesion } from '../servicios/sesion.js'

/** Agrupa conservando el orden de la tabla: el grupo aparece donde aparece su primera sección. */
function agrupar(lista) {
  const grupos = []
  for (const s of lista) {
    let g = grupos.find((x) => x.nombre === s.grupo)
    if (!g) { g = { nombre: s.grupo, items: [] }; grupos.push(g) }
    g.items.push(s)
  }
  return grupos
}

/**
 * Menú lateral: marca, negocio actual, enlaces del rol agrupados, «Instalar SGIP» (si el navegador lo
 * ofrece) y perfil con «Salir». Los mismos elementos sirven a escritorio y al cajón del celular: cambia
 * solo el CSS, así que no hay dos copias que mantener ni leer. En escritorio `plegado` lo reduce a una
 * columna de íconos; los rótulos quedan en el DOM (texto oculto solo a la vista) para el lector.
 */
export default function MenuLateral({ id, rol, abierto, plegado = false, nombre, alSalir, alCerrar, alPlegar }) {
  const raiz = useRef(null)
  const { pathname } = useLocation()
  const miPlan = useMiPlan()
  const instalacion = useInstalacion()
  // Solo se resalta la sección más específica de la ruta: «Caja» no se enciende en Devoluciones.
  const rutaActiva = seccionDe(pathname)?.ruta
  // La marca va directo al inicio del rol, no a «/»: pasar por «/» desmonta el armazón, y la venta sin cobrar
  // de la Caja vive en memoria.
  const inicio = inicioSegunRol(leerSesion())

  // Con el menú más alto que la ventana, el enlace activo no se queda fuera de la vista.
  useEffect(() => {
    raiz.current?.querySelector('a[aria-current="page"]')?.scrollIntoView?.({ block: 'nearest' })
  }, [rutaActiva])

  // Abierto como cajón, Tab da la vuelta dentro de él: lo de atrás está inerte,
  // pero así el foco no se escapa a la barra del navegador a mitad del menú.
  /** Con el cajón abierto, mantiene Tab dentro del menú (del último enlace vuelve al primero y al revés). */
  function alTeclear(e) {
    if (!abierto || e.key !== 'Tab') return
    // 1. Se toman los enlaces y botones del menú; 2. se envuelve el foco en los extremos.
    // Solo lo que se pinta: el botón de plegar es display:none en el celular y no puede ser un extremo.
    const dentro = [...raiz.current.querySelectorAll('a[href], button:not([disabled])')]
      .filter((el) => getComputedStyle(el).display !== 'none')
    const primero = dentro[0]
    const ultimo = dentro[dentro.length - 1]
    // Con el foco en el propio menú (lo deja ahí «Instalar SGIP»), Tab entra por un extremo u otro.
    if (document.activeElement === raiz.current) { e.preventDefault(); (e.shiftKey ? ultimo : primero).focus() }
    else if (e.shiftKey && document.activeElement === primero) { e.preventDefault(); ultimo.focus() }
    else if (!e.shiftKey && document.activeElement === ultimo) { e.preventDefault(); primero.focus() }
  }

  /**
   * El botón de instalar desaparece en cuanto se pulsa (el aviso del navegador sirve una sola vez): antes
   * de que se vaya, el foco pasa al propio menú, para que el teclado no vuelva al principio de la página.
   * No a «Salir», su vecino: cierra la sesión sin confirmar, y un Enter mantenido o el Enter o Espacio
   * que siguen a cancelar el diálogo la cerrarían. El menú no hace nada al pulsarlo.
   */
  function alInstalar() {
    raiz.current?.focus()
    instalacion.instalar()
  }

  return (
    <aside ref={raiz} id={id} tabIndex={-1} className={`menu-lateral${abierto ? ' abierto' : ''}${plegado ? ' plegado' : ''}`} onKeyDown={alTeclear}>
      <div className="menu-cabeza">
        {/* Plegado solo se ve la «S»: el title dice adónde lleva, como en los demás enlaces del riel. */}
        <MarcaSgip
          variante="menu" destino={inicio} titulo={plegado ? 'SGIP, ir a la página principal' : undefined}
          // Si ya se está en el inicio no hay cambio de ruta que cierre el cajón del celular.
          alPulsar={abierto && pathname === inicio ? alCerrar : undefined}
        />
        <button
          type="button" className="menu-plegar" aria-controls={`${id}-nav`} aria-expanded={!plegado}
          aria-label={plegado ? 'Expandir menú' : 'Contraer menú'} onClick={alPlegar}
        >
          <Icono nombre="menu" tamano={18} />
        </button>
        <button type="button" className="menu-cerrar" aria-label="Cerrar navegación" onClick={alCerrar}>
          <span aria-hidden="true">×</span>
        </button>
      </div>
      <TarjetaNegocio rol={rol} />
      {/* Enlaces del rol: `seccionesDe(rol)` ya filtra por permisos y `agrupar` los reparte por grupo. */}
      <nav id={`${id}-nav`} aria-label="Principal">
        {agrupar(seccionesDe(rol)).map((g) => (
          <div className="menu-grupo" role="group" aria-labelledby={`menu-grupo-${g.nombre}`} key={g.nombre}>
            <p className="menu-grupo-titulo menu-rotulo" id={`menu-grupo-${g.nombre}`}>{g.nombre}</p>
            <ul>
              {g.items.map((s) => {
                // Lo que el plan no incluye sigue en el menú (para saber que existe), con candado.
                const bloqueada = Boolean(s.funcion) && !incluye(miPlan, s.funcion)
                return (
                  <li key={s.ruta}>
                    <Link
                      to={s.ruta} aria-current={s.ruta === rutaActiva ? 'page' : undefined}
                      title={plegado ? s.etiqueta : undefined}
                    >
                      <Icono nombre={s.icono} tamano={19} />
                      <span className="menu-rotulo">{s.etiqueta}</span>
                      {bloqueada && (
                        <>
                          <Icono nombre="lock" tamano={14} className="menu-candado" />
                          <span className="oculto-visualmente">no incluida en tu plan</span>
                        </>
                      )}
                    </Link>
                  </li>
                )
              })}
            </ul>
          </div>
        ))}
      </nav>
      {/* Solo donde el navegador ofrece instalar (Chrome y Edge); dentro de la app instalada no sale. */}
      {instalacion.puede && (
        <button
          type="button" className="menu-instalar" onClick={alInstalar}
          aria-label={plegado ? 'Instalar SGIP' : undefined} title={plegado ? 'Instalar SGIP' : undefined}
        >
          <Icono nombre="download" tamano={18} />
          <span className="menu-rotulo">Instalar SGIP</span>
        </button>
      )}
      <section className="menu-perfil" aria-label="Tu perfil">
        <span className="menu-avatar">{iniciales(nombre)}</span>
        <span className="menu-perfil-texto menu-rotulo">
          <strong className="menu-nombre">{nombre}</strong>
          <small>{etiquetaDeRol(rol)}</small>
        </span>
        <button type="button" className="menu-salir" aria-label="Salir" title={plegado ? 'Salir' : undefined} onClick={alSalir}>
          <Icono nombre="logout" tamano={17} />
        </button>
      </section>
    </aside>
  )
}
