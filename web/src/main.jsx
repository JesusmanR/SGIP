// Punto de entrada del front: monta React en `#raiz` (ver index.html), activa el enrutador
// del navegador y carga las fuentes y hojas globales. Toda la navegación vive en App.jsx.
import React from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router'
// Fuentes propias (ADR-0034): solo el subconjunto latino y los pesos que se usan.
import '@fontsource/dm-sans/latin-400.css'
import '@fontsource/dm-sans/latin-500.css'
import '@fontsource/dm-sans/latin-600.css'
import '@fontsource/dm-sans/latin-700.css'
import '@fontsource/manrope/latin-700.css'
import '@fontsource/manrope/latin-800.css'
// La base va primero: la hoja de cada pantalla llega con su página y tiene
// que quedar después, para ganar en igualdad de especificidad. Las piezas
// comunes van justo detrás, por la misma razón: si comun.css llegara con la
// primera pieza que cargue una página, podría quedar detrás de una hoja de pantalla.
import './estilos/base.css'
import './estilos/comun.css'
import App from './App.jsx'
import { iniciarTema } from './servicios/tema.js'
import { registrarServiceWorker } from './servicios/registroSw.js'
import { capturarInstalacion } from './servicios/instalacion.js'

// Tema claro u oscuro antes de pintar nada (index.html ya lo hizo con un script mínimo; esto cubre el modo de desarrollo).
iniciarTema()

// El aviso de «se puede instalar» llega una sola vez y puede llegar antes de que exista el menú: se guarda ya.
capturarInstalacion()

// StrictMode ayuda a detectar efectos mal limpiados en desarrollo; BrowserRouter da las rutas a toda la app.
createRoot(document.getElementById('raiz')).render(
  <React.StrictMode>
    <BrowserRouter>
      <App />
    </BrowserRouter>
  </React.StrictMode>,
)

// El service worker (aviso sin conexión) se registra cuando la página ya cargó, para no competir con ella.
if (document.readyState === 'complete') registrarServiceWorker()
else window.addEventListener('load', () => registrarServiceWorker(), { once: true })
