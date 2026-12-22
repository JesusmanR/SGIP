import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { useEmpresaActual } from '../hooks/useEmpresaActual.js'
import { apiPrueba } from '../servicios/api/prueba.js'
import { invalidarEmpresaActual } from '../servicios/empresaActual.js'
import Icono from './comun/Icono.jsx'
import '../estilos/contador-prueba.css'

// Segundos en un día; el sondeo al servidor es cada 5 minutos y el contador visible se repinta cada segundo.
const DIA = 86_400
const CADA_CINCO_MINUTOS = 5 * 60 * 1000
const CADA_SEGUNDO = 1000
// En el último segundo el servidor todavía puede contestar PRUEBA con 0: se
// espera un poco antes de volver a preguntar, para no pedir en bucle.
const MARGEN_AL_LLEGAR_A_CERO = 2000

// En los últimos 5 días la insignia toma el color de aviso: hay tiempo de elegir plan antes de que venza.
const POR_TERMINAR = 5 * DIA

const ROLES = new Set(['ADMINISTRADOR', 'VENDEDOR'])
const MODO_CONSULTA = 'Tu empresa está en modo consulta: puedes ver toda tu información, pero no registrar cambios.'

/** El tiempo restante en palabras: días mientras falte más de uno, después horas y minutos. */
export function textoDePrueba(segundos) {
  const dias = Math.floor(segundos / DIA)
  if (dias >= 2) return `Quedan ${dias} días de prueba`
  if (dias === 1) return 'Queda 1 día de prueba'
  const horas = Math.floor(segundos / 3600)
  const minutos = Math.floor((segundos % 3600) / 60)
  return horas > 0 ? `Quedan ${horas} h ${minutos} min de prueba` : `Quedan ${minutos} min de prueba`
}

/** Lo mismo, para el celular: «5 h 20 min», «12 días». */
function tiempoCorto(segundos) {
  const dias = Math.floor(segundos / DIA)
  if (dias >= 2) return `${dias} días`
  if (dias === 1) return '1 día'
  const horas = Math.floor(segundos / 3600)
  const minutos = Math.floor((segundos % 3600) / 60)
  return horas > 0 ? `${horas} h ${minutos} min` : `${minutos} min`
}

/** El plan contratado, legible: «CRECE» → «Plan Crece». Sin plan conocido, «Cuenta activa» (el rótulo ya dice «plan contratado»). */
function textoDePlan(plan) {
  const nombre = typeof plan === 'string' ? plan.trim().replace(/^plan\s+/i, '').replaceAll('_', ' ') : ''
  if (!nombre) return 'Cuenta activa'
  const bonito = nombre.toLowerCase().replace(/(^|\s)\p{L}/gu, (letra) => letra.toUpperCase())
  return `Plan ${bonito}`
}

/** La caja de la insignia: un enlace a «Mi plan» con «Elige tu plan», o solo la caja si no hay nada que elegir. */
function Insignia({ elegir, className, children }) {
  if (!elegir) return <div className={className}>{children}</div>
  return (
    <Link to="/mi-plan" className={className}>
      {children}
      {/* El espacio separa las palabras en el nombre del enlace; en pantalla no ocupa sitio. */}
      {' '}<span className="contador-prueba-ayuda">Elige tu plan</span>
    </Link>
  )
}

/**
 * Cuánto le queda a la prueba gratuita (RF-73, ADR-0031).
 *
 * El servidor dice los segundos que quedan; entre una petición y otra se
 * descuentan con `performance.now()`, que mide el tiempo desde que se abrió la
 * página y no cambia si alguien adelanta o atrasa la hora del equipo.
 * `Date.now()` sí cambiaría, y por eso no se usa.
 *
 * Es la insignia de la cuenta en la barra superior: «PRUEBA GRATUITA» con el
 * tiempo, o «PLAN CONTRATADO» con el plan de la empresa activa (el nombre del plan
 * sale de `useEmpresaActual`; si no se conoce, dice «Cuenta activa»).
 *
 * Para el administrador en prueba, vigente o vencida, toda la insignia es un enlace a «Mi plan»: en el celular
 * no cabe «Elige tu plan», pero la insignia se toca y el lector sí lo lee. Los textos largo y corto van los dos en
 * la página y la hoja de estilos deja el que cabe: así el nombre del enlace lleva siempre lo que se ve. El vendedor no puede elegir: la ve sin enlace.
 *
 * Nunca estorba: con otro rol o si la petición falla, no pinta nada. La escritura la decide el servidor, no esta pantalla.
 *
 * Solo vuelve a preguntar en PRUEBA y en PRUEBA_VENCIDA (quien eligió plan espera a que lo activen): con
 * ACTIVA o DESACTIVADA no hay nada que esperar. Y esas preguntas no alargan la sesión
 * (lo decide el servidor), de modo que una pestaña olvidada sigue caducando.
 *
 * El contador visible no es una región viva: el último día cambia cada
 * minuto y un lector de pantalla lo leería cada vez. Lo que se anuncia, en una
 * región aparte y oculta a la vista, es el cambio de estado (por ejemplo, que
 * la prueba venció), una sola vez.
 */
export default function ContadorPrueba({ rol }) {
  const pregunta = ROLES.has(rol)
  const { empresa } = useEmpresaActual(pregunta ? rol : null)
  const [datos, setDatos] = useState(null)
  const [, setPulso] = useState(0)
  const [anunciado, setAnunciado] = useState('')
  // Si se sigue preguntando. Lo decide la última respuesta buena: un fallo
  // pasajero no apaga el sondeo, solo esconde el contador.
  const [sondear, setSondear] = useState(false)
  const estadoAnterior = useRef(null)

  /** Pide al servidor el estado de la prueba y recuerda cuándo llegó (con `performance.now()`) para descontar el tiempo localmente. */
  const cargar = useCallback(async () => {
    try {
      const r = await apiPrueba.estado()
      setDatos(r ? { ...r, recibido: performance.now() } : null)
      setSondear(r?.estado === 'PRUEBA' || r?.estado === 'PRUEBA_VENCIDA')
    } catch {
      setDatos(null)
    }
  }, [])

  useEffect(() => {
    // Efecto 1: solo administradores y vendedores consultan, y lo hacen al montar.
    if (pregunta) cargar()
  }, [pregunta, cargar])

  const estado = datos?.estado ?? null

  useEffect(() => {
    if (!sondear) return undefined
    // Efecto 2: mientras la empresa esté en prueba, vigente o vencida, se vuelve a preguntar cada cinco minutos.
    const periodica = setInterval(cargar, CADA_CINCO_MINUTOS)
    return () => clearInterval(periodica)
  }, [sondear, cargar])

  useEffect(() => {
    if (estado !== 'PRUEBA') return undefined
    // Efecto 3: un pulso por segundo para repintar el contador.
    // Solo vuelve a pintar; la cuenta sale de performance.now() en cada pintada.
    const pulso = setInterval(() => setPulso((n) => n + 1), CADA_SEGUNDO)
    return () => clearInterval(pulso)
  }, [estado])

  // Se anuncia el paso de un estado a otro, no la primera carga ni el minuto.
  useEffect(() => {
    // Efecto 4: anuncia a lectores de pantalla el paso a modo consulta (una sola vez) y pide otra vez la
    // empresa: al vencer la prueba o activarse la cuenta, el plan guardado en el navegador ya no es el que rige.
    // Una consulta fallida no es un cambio de estado: se compara con el último conocido.
    if (estado === null) return
    const anterior = estadoAnterior.current
    estadoAnterior.current = estado
    if (anterior === null || anterior === estado) return
    invalidarEmpresaActual()
    setAnunciado(estado === 'PRUEBA_VENCIDA' || estado === 'DESACTIVADA' ? MODO_CONSULTA : '')
  }, [estado])

  // Cálculo de lo que queda: lo que dijo el servidor menos los segundos transcurridos desde que llegó.
  const enPrueba = datos?.estado === 'PRUEBA' && typeof datos.segundosRestantes === 'number'
  const restante = enPrueba
    ? Math.max(0, datos.segundosRestantes - Math.floor((performance.now() - datos.recibido) / 1000))
    : null
  const agotada = enPrueba && restante === 0

  useEffect(() => {
    if (!agotada) return undefined
    const espera = setTimeout(cargar, MARGEN_AL_LLEGAR_A_CERO)
    return () => clearTimeout(espera)
  }, [agotada, datos, cargar])

  // Con otro rol, sin datos o con la empresa activa no se pinta nada.
  if (!pregunta || !datos) return null
  const administrador = rol === 'ADMINISTRADOR'
  const region = <p className="oculto-visualmente" role="status">{anunciado}</p>

  if (enPrueba) {
    const porTerminar = restante < POR_TERMINAR
    return (
      <>
        <Insignia
          elegir={administrador}
          className={`contador-prueba account-badge account-badge--prueba${porTerminar ? ' contador-prueba--por-terminar' : ''}`}
        >
          <Icono nombre="trend" tamano={16} />
          <span className="account-badge-texto">
            <small>PRUEBA GRATUITA</small>{' '}
            <strong className="contador-prueba-tiempo">
              <span className="contador-prueba-corto">{`Prueba · ${tiempoCorto(restante)}`}</span>{' '}
              <span className="contador-prueba-largo">{textoDePrueba(restante)}</span>
            </strong>
          </span>
        </Insignia>
        {region}
      </>
    )
  }

  if (datos.estado === 'PRUEBA_VENCIDA' || datos.estado === 'DESACTIVADA') {
    return (
      <>
        <Insignia
          elegir={administrador && datos.estado === 'PRUEBA_VENCIDA'}
          className="contador-prueba contador-prueba--consulta account-badge account-badge--consulta"
        >
          <Icono nombre="clock" tamano={16} />
          <span className="account-badge-texto">
            <strong className="contador-prueba-tiempo">
              <span className="contador-prueba-corto">Modo consulta</span>{' '}
              <span className="contador-prueba-largo">{MODO_CONSULTA}</span>
            </strong>
          </span>
        </Insignia>
        {region}
      </>
    )
  }

  if (datos.estado === 'ACTIVA') {
    const plan = textoDePlan(empresa?.miPlan?.actual ?? empresa?.plan)
    return (
      <>
        <div className="contador-prueba account-badge account-badge--plan">
          <Icono nombre="shield" tamano={16} />
          <span className="account-badge-texto">
            <small>PLAN CONTRATADO</small>
            <strong className="contador-prueba-tiempo">{plan}</strong>
          </span>
        </div>
        {region}
      </>
    )
  }

  return null
}
