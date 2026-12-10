import '../../estilos/comun.css'

const CLASE_DE_TONO = { exito: 'exito', aviso: 'aviso-texto', peligro: 'peligro-cifra' }

/**
 * Fila de tarjetas de cifra: rótulo, valor y, si hay, un pie. El tono (exito, aviso, peligro)
 * colorea el valor; el rótulo escrito va siempre al lado, así que el color nunca va solo.
 * Solo se pinta lo que sale de la API o de datos ya cargados.
 */
// Un cero se distingue de un valor ausente: se usa para dar estilo apagado a las cifras en cero.
const esCero = (valor) => valor === 0 || valor === '0'

export default function ResumenCifras({ cifras, etiqueta, className, ...resto }) {
  return (
    <section className={['tarjetas-cifra', className].filter(Boolean).join(' ')} aria-label={etiqueta} {...resto}>
      {cifras.map((c, i) => (
        <article key={typeof c.rotulo === 'string' ? c.rotulo : i} className="tarjeta cifra">
          <span className="cifra-rotulo">{c.rotulo}</span>
          <span className={['cifra-valor', (esCero(c.valor) ? undefined : CLASE_DE_TONO[c.tono])].filter(Boolean).join(' ')}>{c.valor}</span>
          {c.pie && <span className="cifra-pie">{c.pie}</span>}
        </article>
      ))}
    </section>
  )
}
