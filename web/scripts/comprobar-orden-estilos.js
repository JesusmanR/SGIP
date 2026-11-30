// Corre tras `vite build` (npm run build): falla si dist/ no carga base.css y comun.css primero y en ese orden.
import { readFileSync } from 'node:fs'
import { comprobarOrdenEstilos } from './ordenEstilos.js'

const html = readFileSync('dist/index.html', 'utf8')
const errores = comprobarOrdenEstilos(html, (nombre) => readFileSync(`dist/assets/${nombre}`, 'utf8'))
if (errores.length) {
  for (const e of errores) console.error(`Orden de hojas: ${e}`)
  process.exit(1)
}
console.log('Orden de hojas: estilos-*.css (base, comun) va primero.')
