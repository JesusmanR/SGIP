import { useCallback, useRef, useState } from 'react'
import { ErrorApi } from '../../servicios/api.js'
import { CLAVE_EN_USO, registrarVenta } from '../../servicios/api/caja.js'
import { borrarVentaPendiente, guardarVentaPendiente, leerVentaPendiente } from '../../servicios/ventaPendiente.js'
import { nuevaClaveDeVenta } from './venta.js'

export const MENSAJE_AMBIGUO = 'No sabemos si se registró. Reintenta: no se cobrará dos veces.'
export const MENSAJE_CLAVE_EN_USO = 'Esta venta ya se registró con otros datos. Revisa las ventas del turno.'

/** Los `type` de los 403 que se arreglan con otro PIN o pidiéndolo otra vez (contrato del backend). */
const TIPOS_DE_PIN = new Set([
  'urn:sgip:caja:pin-invalido',
  'urn:sgip:caja:pin-bloqueado',
  'urn:sgip:caja:autorizacion-requerida',
])

/**
 * Si un 403 viene del PIN (se puede volver a intentar) y no de otra causa, como una empresa sin permiso de
 * escritura. Se reconoce por el `type` del problema; solo sin tipo (o `about:blank`) se decide por el texto.
 */
function esErrorDePin(error) {
  if (error.tipo && error.tipo !== 'about:blank') return TIPOS_DE_PIN.has(error.tipo)
  return /\bPIN\b/i.test(error.message ?? '')
}

/** Un error que no deja claro si el servidor llegó a registrar la venta: sin respuesta, 5xx o tiempo agotado. */
function esAmbiguo(error) {
  if (!(error instanceof ErrorApi)) return true
  return error.estado >= 500 || error.estado === 408
}

/**
 * El envío de la venta en curso y su clave de idempotencia.
 *
 * - La clave es una por venta: se conserva en cada reintento y solo se renueva cuando el servidor
 *   confirma la venta o la venta se abandona.
 * - Si el resultado es ambiguo (sin respuesta, 5xx, 408) la venta queda en estado «ambiguo»: el
 *   cuerpo exacto que se envió se guarda en memoria y «enviar» lo reenvía tal cual con la misma
 *   clave (el servidor responde 201 si no la tenía o 200 con la venta si ya la había registrado).
 *   La pantalla congela el carrito mientras tanto.
 * - La autorización (con el PIN) viaja en el envío y no se guarda en ese cuerpo: un reintento la
 *   pide de nuevo.
 * - Recargar la pestaña no pierde una venta ambigua (M12-R1): la clave, el cuerpo exacto y los
 *   motivos de autorización se guardan en sessionStorage y, al volver, la venta arranca
 *   «ambigua» y `restaurada`. Se guardan ANTES de enviar (una recarga con el envío en vuelo también se
 *   recupera) y se borran al confirmarse, ante un error definitivo, una clave en uso
 *   o al abandonar. Un PIN rechazado en una venta restaurada no borra nada: el cajero ya no tiene
 *   el carrito para armarla de nuevo, así que lo único que tiene es ese cuerpo. Otro 403 (una empresa sin
 *   permiso de escritura, por ejemplo) no se arregla reintentando: se descarta y el resultado trae
 *   `descartada: true`, para no dejar a la pantalla en bucle.
 * - Un error definitivo (400, 403, 409 de existencia…) quiere decir que no se registró: la venta
 *   queda libre y conserva su clave. El 409 de clave en uso (otro cuerpo con la misma clave) no se
 *   puede reintentar: solo queda empezar otra venta.
 *
 * `enviar(construir, autorizacion, motivos)` devuelve `{ venta }`, `{ error }` o `{ ignorado: true }` (había otro envío en vuelo).
 */
export default function useVentaEnCurso() {
  // Lo guardado antes de recargar, leído una sola vez al nacer el hook.
  // Estado del envío: `estado` es libre | ambiguo | claveEnUso; las referencias (`useRef`) guardan lo que los reintentos deben leer sin esperar un render.
  const [guardada] = useState(leerVentaPendiente)
  const [clave, setClave] = useState(() => guardada?.clave ?? nuevaClaveDeVenta())
  const [estado, setEstado] = useState(guardada ? 'ambiguo' : 'libre') // libre | ambiguo | claveEnUso
  const [enviando, setEnviando] = useState(false)
  const [restaurada, setRestaurada] = useState(Boolean(guardada))
  const [motivos, setMotivos] = useState(guardada?.motivos ?? [])
  const claveActual = useRef(clave)
  const pendiente = useRef(guardada?.cuerpo ?? null)
  const restauradaAhora = useRef(Boolean(guardada))
  const motivosAhora = useRef(guardada?.motivos ?? [])
  const ocupado = useRef(false)

  /** Suelta el cuerpo guardado, en memoria y en el almacenamiento. */
  const soltar = useCallback(() => {
    pendiente.current = null
    restauradaAhora.current = false
    borrarVentaPendiente()
    setRestaurada(false)
    setMotivos([])
  }, [])

  /** Empieza una venta nueva: nueva clave de idempotencia, cuerpo guardado olvidado y estado «libre». */
  const renovar = useCallback(() => {
    const nueva = nuevaClaveDeVenta()
    claveActual.current = nueva
    soltar()
    setClave(nueva)
    setEstado('libre')
  }, [soltar])

  /**
   * Envía la venta. 1. Evita dobles envíos, 2. arma (o reutiliza) el cuerpo y lo guarda ANTES de enviar,
   * 3. registra la venta, 4. clasifica el resultado: éxito (renueva la clave), clave en uso, error definitivo (la venta
   * queda libre) o ambiguo (se congela y se reintenta con la misma clave).
   */
  const enviar = useCallback(async (construir, autorizacion, motivosDelEnvio) => {
    // Un segundo envío con otro en vuelo no es un éxito ni un error: se ignora con un valor propio.
    if (ocupado.current) return { ignorado: true }
    ocupado.current = true
    setEnviando(true)
    try {
      // Se guarda antes de enviar: si la respuesta no llega, este es el cuerpo que se reenvía.
      let cuerpo
      try {
        cuerpo = pendiente.current ?? construir(claveActual.current)
      } catch {
        // No es un resultado ambiguo: nada salió hacia el servidor.
        return { error: 'No se pudo preparar la venta. Revisa los datos e inténtalo otra vez.' }
      }
      pendiente.current = cuerpo
      if (motivosDelEnvio) motivosAhora.current = motivosDelEnvio
      // Antes de enviar y no después: si la pestaña se recarga con la petición en vuelo, la venta se puede
      // reintentar con la misma clave. El PIN no va aquí.
      guardarVentaPendiente({ clave: claveActual.current, cuerpo, motivos: motivosAhora.current })
      const venta = await registrarVenta(autorizacion ? { ...cuerpo, autorizacion } : cuerpo)
      renovar()
      return { venta }
    } catch (error) {
      if (error instanceof ErrorApi && error.estado === 409 && error.tipo === CLAVE_EN_USO) {
        soltar()
        setEstado('claveEnUso')
        return { error: MENSAJE_CLAVE_EN_USO }
      }
      if (!esAmbiguo(error)) {
        // Una venta restaurada no tiene carrito del que volver a armarla: si solo falló el PIN, el
        // cuerpo guardado es lo único que queda y se conserva para intentarlo otra vez.
        const eraRestaurada = restauradaAhora.current
        if (eraRestaurada && autorizacion && error.estado === 403 && esErrorDePin(error)) return { error: error.message }
        soltar()
        setEstado('libre')
        return eraRestaurada ? { error: error.message, descartada: true } : { error: error.message }
      }
      // Ambiguo: lo exacto que se envió se guarda por si la pestaña se recarga. El PIN no va aquí.
      setMotivos(motivosAhora.current)
      setEstado('ambiguo')
      return { error: MENSAJE_AMBIGUO }
    } finally {
      ocupado.current = false
      setEnviando(false)
    }
  }, [renovar, soltar])

  return { clave, estado, enviando, enviar, abandonar: renovar, restaurada, motivos }
}
