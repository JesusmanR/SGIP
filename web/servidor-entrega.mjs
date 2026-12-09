// Servidor del front para el paquete de entrega (INICIAR-SGIP.cmd).
//
// En el computador del instructor no se instala nada con npm ni se arranca Vite: la pantalla ya viene
// construida en web/dist. Este archivo hace solo dos cosas, con módulos que trae Node (18 o superior):
//   1. sirve los archivos de web/dist (la pantalla);
//   2. reenvía todo lo que empiece por /api al back (Spring Boot, puerto 8080), igual que el proxy de
//      Vite en desarrollo. Así el navegador ve un solo origen (http://127.0.0.1:5173).
//
// Uso:  node web/servidor-entrega.mjs --puerto 5173 --api http://127.0.0.1:8080 [--dist <carpeta>]
//
// Escucha solo en 127.0.0.1: desde otro computador de la red no se puede entrar.
import http from 'node:http'
import fs from 'node:fs'
import path from 'node:path'

// Tipo de cada archivo según su extensión; el navegador lo necesita para usar el archivo como debe.
const TIPOS = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.map': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.gif': 'image/gif',
  '.webp': 'image/webp',
  '.ico': 'image/x-icon',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
  '.ttf': 'font/ttf',
  '.txt': 'text/plain; charset=utf-8',
  '.webmanifest': 'application/manifest+json',
}

/** Responde un texto corto (errores) con su código. */
function responderTexto(respuesta, estado, texto) {
  respuesta.writeHead(estado, { 'Content-Type': 'text/plain; charset=utf-8', 'Cache-Control': 'no-store' })
  respuesta.end(texto)
}

/** Envía un archivo de dist con su tipo. index.html no se guarda en caché; los recursos con huella, sí. */
function enviarArchivo(peticion, respuesta, ruta) {
  const extension = path.extname(ruta).toLowerCase()
  const cabeceras = {
    'Content-Type': TIPOS[extension] ?? 'application/octet-stream',
    'Cache-Control': extension === '.html' ? 'no-cache' : 'public, max-age=31536000, immutable',
    'X-Content-Type-Options': 'nosniff',
  }
  respuesta.writeHead(200, cabeceras)
  if (peticion.method === 'HEAD') {
    respuesta.end()
    return
  }
  fs.createReadStream(ruta).pipe(respuesta)
}

/**
 * Traduce la ruta pedida a un archivo dentro de dist, o null si se sale de dist.
 * Se decodifica primero (%2e%2e, %2f, %5c) y luego se comprueba la ruta ya resuelta: así ningún truco
 * de «..» con barras normales o invertidas puede leer algo fuera de la carpeta de la pantalla.
 */
function archivoDentroDeDist(dist, rutaPedida) {
  let decodificada
  try {
    decodificada = decodeURIComponent(rutaPedida)
  } catch {
    return null
  }
  if (decodificada.includes('\0')) return null
  const resuelta = path.resolve(dist, '.' + path.sep + decodificada)
  if (resuelta !== dist && !resuelta.startsWith(dist + path.sep)) return null
  return resuelta
}

/** Sirve la pantalla: el archivo si existe; index.html para las rutas de la aplicación (sin extensión). */
function servirPantalla(dist, peticion, respuesta) {
  if (peticion.method !== 'GET' && peticion.method !== 'HEAD') {
    responderTexto(respuesta, 405, 'Método no permitido')
    return
  }
  const rutaPedida = (peticion.url ?? '/').split('?')[0]
  const archivo = archivoDentroDeDist(dist, rutaPedida)
  if (archivo === null) {
    responderTexto(respuesta, 403, 'Prohibido')
    return
  }
  fs.stat(archivo, (error, datos) => {
    if (!error && datos.isFile()) {
      enviarArchivo(peticion, respuesta, archivo)
      return
    }
    // Una ruta como /caja/turnos no es un archivo: la resuelve la aplicación en el navegador.
    // Un recurso con extensión que no existe (p. ej. /assets/x.js) sí es un 404 de verdad.
    if (path.extname(rutaPedida) === '') {
      enviarArchivo(peticion, respuesta, path.join(dist, 'index.html'))
      return
    }
    responderTexto(respuesta, 404, 'No encontrado')
  })
}

/**
 * Reenvía la petición al back tal cual: método, ruta con su consulta, cabeceras y cuerpo. La respuesta
 * vuelve como flujo de bytes, sin convertirla a texto, para que las descargas (Excel, PDF) y las
 * imágenes subidas lleguen intactas.
 */
function reenviarAlBack(destino, peticion, respuesta) {
  const cabeceras = { ...peticion.headers, host: destino.host }
  const haciaElBack = http.request({
    protocol: destino.protocol,
    hostname: destino.hostname,
    port: destino.port,
    method: peticion.method,
    path: peticion.url,
    headers: cabeceras,
  }, (delBack) => {
    respuesta.writeHead(delBack.statusCode ?? 502, delBack.headers)
    delBack.pipe(respuesta)
  })
  haciaElBack.on('error', () => {
    if (respuesta.headersSent) {
      respuesta.destroy()
      return
    }
    respuesta.writeHead(502, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' })
    respuesta.end(JSON.stringify({
      mensaje: 'El servidor de SGIP (el back) no responde. Espera un momento o vuelve a abrir INICIAR-SGIP.cmd.',
    }))
  })
  peticion.pipe(haciaElBack)
}

/**
 * Crea el servidor y lo pone a escuchar en 127.0.0.1:puerto (0 = un puerto libre cualquiera, para las
 * pruebas). Devuelve el servidor ya escuchando.
 */
export function iniciarServidorEntrega({ dist, api, puerto }) {
  const carpeta = path.resolve(dist)
  const destino = new URL(api)
  const servidor = http.createServer((peticion, respuesta) => {
    const ruta = peticion.url ?? '/'
    if (ruta === '/api' || ruta.startsWith('/api/') || ruta.startsWith('/api?')) {
      reenviarAlBack(destino, peticion, respuesta)
    } else {
      servirPantalla(carpeta, peticion, respuesta)
    }
  })
  return new Promise((resolver, rechazar) => {
    servidor.once('error', rechazar)
    servidor.listen(puerto, '127.0.0.1', () => {
      servidor.off('error', rechazar)
      resolver(servidor)
    })
  })
}

/** Lee «--nombre valor» de la línea de órdenes. */
function opcion(argumentos, nombre, porOmision) {
  const i = argumentos.indexOf(`--${nombre}`)
  return i >= 0 && i + 1 < argumentos.length ? argumentos[i + 1] : porOmision
}

// Solo arranca si se ejecuta este archivo con node (las pruebas lo importan sin arrancarlo).
if (process.argv[1] && path.basename(process.argv[1]) === 'servidor-entrega.mjs') {
  const argumentos = process.argv.slice(2)
  const puerto = Number(opcion(argumentos, 'puerto', '5173'))
  const api = opcion(argumentos, 'api', 'http://127.0.0.1:8080')
  const dist = opcion(argumentos, 'dist', path.join(path.dirname(path.resolve(process.argv[1])), 'dist'))
  if (!fs.existsSync(path.join(dist, 'index.html'))) {
    console.error(`No encuentro la pantalla construida (${path.join(dist, 'index.html')}).`)
    process.exit(1)
  }
  iniciarServidorEntrega({ dist, api, puerto })
    .then(() => console.log(`SGIP: pantalla en http://127.0.0.1:${puerto} (reenvía /api a ${api})`))
    .catch((error) => {
      console.error(error.code === 'EADDRINUSE'
        ? `El puerto ${puerto} ya está en uso por otro programa.`
        : `No se pudo iniciar la pantalla: ${error.message}`)
      process.exit(1)
    })
}
