import React from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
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

createRoot(document.getElementById('raiz')).render(
  <React.StrictMode>
    <BrowserRouter>
      <App />
    </BrowserRouter>
  </React.StrictMode>,
)
