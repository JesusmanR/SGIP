// Escribe docs/video/guion.md a partir de escenas.json (y de <trabajo>/tiempos.json, si se pasa, para las duraciones).
// Uso: node guion.mjs [--tiempos <trabajo>/tiempos.json]
import { readFileSync, writeFileSync, existsSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'

const AQUI = dirname(fileURLToPath(import.meta.url))
const i = process.argv.indexOf('--tiempos')
const tiempos = i > 0 && existsSync(process.argv[i + 1]) ? JSON.parse(readFileSync(process.argv[i + 1], 'utf8')) : []
const guion = JSON.parse(readFileSync(join(AQUI, 'escenas.json'), 'utf8'))
const mmss = (s) => `${Math.floor(s / 60)}:${String(Math.round(s % 60)).padStart(2, '0')}`

const PLANTILLAS = {
  portada: 'Lámina de portada (fondo oscuro de la pantalla de acceso, sello de SGIP).',
  cierre: 'Lámina de cierre (fondo oscuro, sello de SGIP).',
  texto: 'Lámina con una lista de puntos.',
  diagrama: 'Lámina con el diagrama PlantUML a la izquierda y sus notas a la derecha.',
  codigo: 'Lámina con el código citado tal cual (números de línea reales, «⋮» donde se omiten líneas), resaltado con los colores de `tokens.css`.',
  tarjetas: 'Lámina con tarjetas de cifras.',
  encender: 'Lámina con la carpeta descomprimida (a la izquierda) y la salida real de la ventana de `INICIAR-SGIP.cmd` (a la derecha).',
}

function queSeVe(e) {
  const v = e.visual
  if (v.tipo === 'lamina') {
    const extra = v.imagen ? ` Imagen: \`${v.imagen}\`.` : v.bloques ? ` Archivos: ${v.bloques.map((b) => `\`${b.archivo}\``).join(', ')}.` : ''
    return PLANTILLAS[v.plantilla] + extra
  }
  const capturas = e.frases.filter((f) => f.pantalla).map((f) => `\`${f.pantalla.split('/').pop()}\``)
  const toma = v.toma ? `Fase B: grabación en vivo «${v.toma}» (Playwright, Chromium) que reemplaza las capturas. ` : ''
  return `${toma}Capturas de respaldo (Fase A), en orden: ${capturas.join(', ')}.`
}

function textoEnPantalla(e) {
  const v = e.visual
  const partes = []
  if (v.plantilla === 'portada') partes.push('SGIP · Sistema de Gestión de Inventario de Productos · Video explicativo · Proyecto final, Tecnología en Análisis y Desarrollo de Software · SENA, Centro Industrial de Mantenimiento Integral, ficha 3234206')
  if (v.plantilla === 'cierre') partes.push('SGIP · Gracias · LEEME-INSTRUCTOR.md y docs/README.md')
  if (v.plantilla === 'encender') partes.push('**Cómo se enciende** — La carpeta descomprimida · La ventana de INICIAR-SGIP')
  if (v.encabezado) partes.push(`**${v.encabezado}**`)
  if (v.puntos) partes.push(v.puntos.map((p) => (Array.isArray(p) ? `${p[0]}: ${p[1]}` : p)).join(' · '))
  if (v.tarjetas) partes.push(v.tarjetas.map(([c, r]) => `${c} ${r}`).join(' · '))
  if (v.pie) partes.push(`_${v.pie}_`)
  if (v.tipo !== 'lamina') partes.push('La propia pantalla de SGIP.')
  return partes.join(' — ')
}

let total = 0
const cuerpo = guion.escenas.map((e, n) => {
  const t = tiempos.find((x) => x.id === e.id)
  if (t) total += t.voz
  const dur = t ? ` (${mmss(t.voz)})` : ''
  const voces = e.frases.filter((f) => f.voz)
  return [
    `### ${n + 1}. ${e.titulo}${dur}`,
    '',
    `- **Qué se ve:** ${queSeVe(e)}`,
    `- **Texto en pantalla:** ${textoEnPantalla(e)}`,
    `- **Narración:**`,
    ...e.frases.map((f) => `  - ${f.texto}`),
    ...(voces.length ? ['', `- **Lo que lee la voz, cuando cambia:** ${voces.map((f) => `«${f.voz}»`).join(' ')}`] : []),
    '',
  ].join('\n')
})

const parte1 = cuerpo.filter((_, k) => guion.escenas[k].parte === 1)
const parte2 = cuerpo.filter((_, k) => guion.escenas[k].parte === 2)
const md = `# Guion del video explicativo

Video de unos ${total ? `${mmss(total)} minutos de narración` : '8 a 10 minutos'} (las grabaciones lo alargan unos segundos) para el instructor del SENA: cómo funciona SGIP (parte 1) y cómo está hecho
su código (parte 2), con voz (Microsoft Gonzalo, es-CO) y subtítulos en español.

Este archivo se genera con \`node herramientas/guion.mjs\` a partir de [\`herramientas/escenas.json\`](herramientas/escenas.json),
que es la fuente única: de ella salen también la voz, las láminas, los subtítulos y el armado. Para cambiar el video
se cambia \`escenas.json\` y se regenera (ver [README](README.md)).

- La **narración** es también el subtítulo.
- Cuando la voz no pronuncia bien una palabra (SGIP, siglas, nombres en inglés, cifras), lee otra versión: las de
  palabras sueltas están en \`pronunciacion\` dentro de \`escenas.json\`; las de frases enteras, en el campo \`voz\`
  de la frase.
- Las claves y el PIN no se leen ni se muestran: en pantalla las claves salen como puntos.

## Parte 1 · Cómo funciona

${parte1.join('\n')}
## Parte 2 · El código

${parte2.join('\n')}`
writeFileSync(join(AQUI, '..', 'guion.md'), md)
console.log(`guion.md: ${guion.escenas.length} escenas${total ? `, ${mmss(total)}` : ''}`)
