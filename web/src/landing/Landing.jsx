// Landing pública de SGIP: lo que ve quien abre la dirección principal sin sesión. Presenta el
// producto con una captura real del panel, el video corto y los planes, y lleva a «Comenzar gratis»
// (/registro) o a «Iniciar sesión» (/acceso). Va fuera del armazón: sin menú lateral ni sesión.
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import BotonTema from '../componentes/BotonTema.jsx'
import Icono from '../componentes/comun/Icono.jsx'
import MarcaSgip from '../componentes/comun/MarcaSgip.jsx'
import { useMedia } from '../hooks/useMedia.js'
import { useTemaOscuro } from '../hooks/useTemaOscuro.js'
import { PESOS, pesosAbreviados } from '../servicios/formato.js'
import { BENEFICIOS, MODULOS } from './contenido.js'
import { PLANES } from './planes.js'
// El estilo de `.boton-tema` vive en el armazón: se importa aquí para no depender de que App lo cargue antes.
import '../estilos/armazon.css'
import '../estilos/landing.css'

const VIDEO = '/media/sgip-demo.mp4'
const SUBTITULOS = '/media/sgip-demo.vtt'

/** La marca de la aplicación a la medida de la landing; ya es la página principal, así que solo sube al inicio. */
function Marca() {
  return <MarcaSgip variante="landing" destino="#inicio" />
}

/** El llamado principal: siempre lleva al registro. */
function ComenzarGratis({ className = '' }) {
  return (
    <Link to="/registro" className={`landing-boton ${className}`}>
      Comenzar gratis <Icono nombre="arrow" tamano={18} />
    </Link>
  )
}

/**
 * La captura del panel en el tema de la página: la portada y el póster del video la comparten. Sigue a
 * `data-tema` (`useTemaOscuro`) y no a prefers-color-scheme, porque lo elegido a mano manda sobre el sistema.
 */
function capturaDelPanel(oscuro) {
  return oscuro ? '/landing/panel-oscuro.png' : '/landing/panel-claro.png'
}

function Cabecera() {
  const [abierto, setAbierto] = useState(false)
  const botonMenu = useRef(null)
  // El botón de tema se ve junto a «Menú» en el celular y al final en escritorio. Va en el HTML en ese mismo
  // lugar, para que Tab siga el orden de la vista. La consulta es la del menú plegable de landing.css.
  const enCelular = useMedia('(max-width: 60rem)')

  // Escape cierra el menú del celular, como cualquier menú desplegable, y el foco vuelve al botón
  // que lo abrió: si se quedara en un enlace que acaba de ocultarse, el teclado no sabría dónde está.
  useEffect(() => {
    if (!abierto) return undefined
    const alTeclear = (evento) => {
      if (evento.key !== 'Escape') return
      setAbierto(false)
      botonMenu.current?.focus()
    }
    document.addEventListener('keydown', alTeclear)
    return () => document.removeEventListener('keydown', alTeclear)
  }, [abierto])

  // Elegir un destino del menú lo cierra: en el celular el panel taparía la sección a la que se va.
  const alElegir = (evento) => { if (evento.target.closest('a')) setAbierto(false) }

  return (
    <header className="landing-cabecera">
      <div className="landing-ancho landing-cabecera-fila">
        <Marca />
        {/* Fuera del menú plegable: se ve en el celular sin abrir «Menú». */}
        {enCelular && <BotonTema />}
        <button
          ref={botonMenu}
          type="button"
          className="landing-boton-menu"
          aria-expanded={abierto}
          aria-controls="landing-menu"
          onClick={() => setAbierto((a) => !a)}
        >
          <Icono nombre={abierto ? 'close' : 'menu'} tamano={20} />
          Menú
        </button>
        <div id="landing-menu" className={`landing-menu${abierto ? ' landing-menu-abierto' : ''}`} onClick={alElegir}>
          <nav aria-label="Principal">
            <ul className="landing-menu-enlaces">
              <li><a href="#beneficios">Producto</a></li>
              <li><a href="#video">Cómo funciona</a></li>
              <li><a href="#planes">Planes</a></li>
            </ul>
          </nav>
          <div className="landing-menu-acciones">
            <Link to="/acceso" className="landing-boton landing-boton-secundario landing-boton-compacto">Iniciar sesión</Link>
            <ComenzarGratis className="landing-boton-compacto" />
          </div>
        </div>
        {!enCelular && <BotonTema />}
      </div>
    </header>
  )
}

function Portada() {
  const oscuro = useTemaOscuro()
  return (
    <section className="landing-portada" id="inicio" aria-labelledby="landing-titulo">
      <div className="landing-ancho landing-portada-rejilla">
        <div className="landing-portada-texto">
          <p className="landing-pildora"><span className="landing-pildora-punto" aria-hidden="true" />30 días gratis · Sin tarjeta de crédito</p>
          <h1 id="landing-titulo">
            Tu inventario en orden.
            <span className="landing-titulo-acento">Tu negocio creciendo.</span>
          </h1>
          <p className="landing-entrada">
            SGIP reúne inventario, caja, cotizaciones e informes en una sola plataforma, pensada para los
            pequeños comercios de Colombia.
          </p>
          <div className="landing-acciones">
            <ComenzarGratis />
            <a href="#video" className="landing-boton landing-boton-secundario">Ver cómo funciona</a>
          </div>
          <ul className="landing-pruebas">
            <li><Icono nombre="check" tamano={16} />Listo en minutos</li>
            <li><Icono nombre="check" tamano={16} />En español, con pesos y precios con IVA</li>
          </ul>
        </div>

        <div className="landing-vitrina">
          <div className="landing-ventana">
            <div className="landing-ventana-barra" aria-hidden="true"><i /><i /><i /></div>
            <img
              src={capturaDelPanel(oscuro)}
              width="1440"
              height="900"
              alt="Panel de SGIP de un comercio de ejemplo: ventas de los últimos 6 meses, estado del inventario y referencias con existencia crítica."
              fetchpriority="high"
            />
          </div>
          {/* Las cifras salen de la misma captura: el texto alternativo ya las cuenta. */}
          <div className="landing-flotante landing-flotante-ventas" aria-hidden="true">
            <span className="landing-ficha landing-ficha-verde"><Icono nombre="trend" tamano={18} /></span>
            <span><small>Ventas de los últimos 6 meses</small><strong>{pesosAbreviados(26900000)}</strong></span>
          </div>
          <div className="landing-flotante landing-flotante-existencia" aria-hidden="true">
            <span className="landing-ficha landing-ficha-naranja"><Icono nombre="box" tamano={18} /></span>
            <span><small>Existencia crítica</small><strong>1</strong></span>
          </div>
        </div>
      </div>
    </section>
  )
}

function Franja() {
  return (
    <section className="landing-franja" aria-labelledby="landing-franja-titulo">
      <div className="landing-ancho landing-franja-fila">
        <h2 id="landing-franja-titulo" className="landing-franja-titulo">Todo lo que necesitas para operar mejor</h2>
        <ul className="landing-modulos">
          {MODULOS.map(([icono, nombre]) => (
            <li key={nombre}><Icono nombre={icono} tamano={18} />{nombre}</li>
          ))}
        </ul>
      </div>
    </section>
  )
}

function Beneficios() {
  return (
    <section className="landing-seccion" id="beneficios" aria-labelledby="landing-beneficios-titulo">
      <div className="landing-ancho">
        <div className="landing-intro">
          <p className="landing-antetitulo">SIMPLE DESDE EL PRIMER DÍA</p>
          <h2 id="landing-beneficios-titulo">Menos hojas de cálculo. Más control de tu negocio.</h2>
        </div>
        <ul className="landing-beneficios">
          {BENEFICIOS.map(({ icono, tono, titulo, texto }) => (
            <li key={titulo} className="landing-beneficio">
              <span className={`landing-ficha landing-ficha-${tono}`}><Icono nombre={icono} tamano={22} /></span>
              <h3>{titulo}</h3>
              <p>{texto}</p>
            </li>
          ))}
        </ul>
      </div>
    </section>
  )
}

function Video() {
  const oscuro = useTemaOscuro()
  const [falla, setFalla] = useState(false)
  const [focoAlAviso, setFocoAlAviso] = useState(false)
  const aviso = useRef(null)
  const poster = capturaDelPanel(oscuro)

  // Si el video tenía el foco cuando falló, al desmontarse el foco caería al <body>: pasa al aviso.
  useEffect(() => {
    if (falla && focoAlAviso) aviso.current?.focus()
  }, [falla, focoAlAviso])

  const alFallar = (evento) => {
    setFocoAlAviso(document.activeElement === evento.currentTarget)
    setFalla(true)
  }

  return (
    <section className="landing-seccion landing-video" id="video" aria-labelledby="landing-video-titulo">
      <div className="landing-ancho landing-video-rejilla">
        <div className="landing-intro">
          <p className="landing-antetitulo">CONOCE SGIP EN 2 MINUTOS</p>
          <h2 id="landing-video-titulo">Tan fácil que puedes empezar hoy</h2>
          <p className="landing-intro-texto">Mira cómo un comercio organiza su catálogo, vende en la caja y revisa sus informes.</p>
        </div>
        <div className="landing-reproductor">
          {falla ? (
            <img className="landing-video-falla" src={poster} width="1440" height="900" alt="" loading="lazy" />
          ) : (
            // `src` va en el propio <video>: si fuera en un <source>, el error lo recibiría el <source>
            // y el aviso nunca saldría. Sin `autoplay`: el video solo arranca cuando lo piden.
            <video
              controls
              preload="none"
              playsInline
              poster={poster}
              src={VIDEO}
              aria-label="Recorrido por SGIP en 2 minutos"
              onError={alFallar}
            >
              <track kind="captions" src={SUBTITULOS} srcLang="es" label="Español" />
            </video>
          )}
          {/* La región de estado existe desde el principio: un lector de pantalla solo anuncia lo que
              cambia dentro de una región que ya conocía. */}
          <div className="landing-video-aviso" role="status">
            {falla && <p ref={aviso} tabIndex={-1}>El video estará disponible muy pronto.</p>}
          </div>
        </div>
      </div>
    </section>
  )
}

function TarjetaPlan({ plan }) {
  return (
    <article
      className={`landing-plan${plan.destacado ? ' landing-plan-destacado' : ''}`}
      aria-label={`Plan ${plan.nombre}`}
    >
      {plan.destacado && <p className="landing-plan-etiqueta">MÁS ELEGIDO</p>}
      <h3>{plan.nombre}</h3>
      <p className="landing-precio">
        <span className="landing-precio-valor">{PESOS.format(plan.precio)}</span>
        <span className="landing-precio-periodo">/ mes</span>
      </p>
      <p className="landing-plan-descripcion">{plan.descripcion}</p>
      <ul className="landing-plan-lista">
        {plan.caracteristicas.map((c) => (
          <li key={c}><Icono nombre="check" tamano={16} />{c}</li>
        ))}
      </ul>
      <ComenzarGratis className={plan.destacado ? 'landing-boton-ancho' : 'landing-boton-secundario landing-boton-ancho'} />
    </article>
  )
}

function Planes() {
  return (
    <section className="landing-seccion landing-planes" id="planes" aria-labelledby="landing-planes-titulo">
      <div className="landing-ancho">
        <div className="landing-intro landing-intro-centrada">
          <p className="landing-antetitulo">PLANES PARA CADA ETAPA</p>
          <h2 id="landing-planes-titulo">Empieza gratis. Crece a tu ritmo.</h2>
          <p className="landing-intro-texto">Prueba todas las funciones del plan Pro durante 30 días, sin tarjeta de crédito.</p>
        </div>
        <div className="landing-planes-rejilla">
          {PLANES.map((plan) => <TarjetaPlan key={plan.nombre} plan={plan} />)}
        </div>
        <p className="landing-planes-nota">Precios mensuales en pesos colombianos. No incluyen IVA. Puedes cancelar cuando quieras.</p>
      </div>
    </section>
  )
}

function Llamado() {
  return (
    <section className="landing-ancho landing-llamado-margen" aria-labelledby="landing-llamado-titulo">
      <div className="landing-llamado">
        <div>
          <p className="landing-antetitulo">TU NEGOCIO MERECE MÁS CONTROL</p>
          <h2 id="landing-llamado-titulo">Empieza a organizar tu negocio hoy</h2>
          <p className="landing-llamado-texto">30 días con todas las funciones, sin costo y sin compromisos.</p>
        </div>
        <ComenzarGratis className="landing-boton-claro" />
      </div>
    </section>
  )
}

function Pie() {
  return (
    <footer className="landing-pie">
      <div className="landing-ancho">
        <div className="landing-pie-fila">
          <div className="landing-pie-marca">
            <Marca />
            <p>Gestión simple para pequeños comercios.</p>
          </div>
          <nav aria-label="Pie de página">
            <ul className="landing-pie-enlaces">
              <li><a href="#planes">Planes</a></li>
              <li><a href="#video">Cómo funciona</a></li>
              <li><Link to="/acceso">Iniciar sesión</Link></li>
              <li><Link to="/terminos">Términos y política de datos</Link></li>
            </ul>
          </nav>
        </div>
        <p className="landing-pie-derechos">© 2026 SGIP · Black Steel Parts</p>
      </div>
    </footer>
  )
}

/** La página completa, de arriba abajo. */
export default function Landing() {
  return (
    <div className="landing-pagina">
      <a className="landing-saltar" href="#landing-contenido">Saltar al contenido</a>
      <Cabecera />
      <main id="landing-contenido">
        <Portada />
        <Franja />
        <Beneficios />
        <Video />
        <Planes />
        <Llamado />
      </main>
      <Pie />
    </div>
  )
}
