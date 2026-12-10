// Configuración de Vite (el empaquetador y servidor de desarrollo del front): plugin de React,
// proxy hacia el backend, reparto de las hojas de estilo en el empaquetado y entorno de pruebas (Vitest).
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// SGIP_API_URL apunta el proxy a otro backend (la muestra local lo usa).
// El front y el backend corren en puertos distintos durante el
// desarrollo. El proxy evita tener que habilitar CORS en el backend solo
// para trabajar en local: el navegador ve un único origen.
export default defineConfig({
  plugins: [react()],
  // Servidor de desarrollo en el puerto 5173; todo lo que empiece por /api se reenvía al backend.
  server: {
    port: 5173,
    proxy: {
      '/api': { target: process.env.SGIP_API_URL || 'http://localhost:8080', changeOrigin: true },
    },
  },
  // Empaquetado de producción (`npm run build`).
  build: {
    rolldownOptions: {
      output: {
        // base.css y comun.css van juntos, en ese orden, en un trozo que el HTML enlaza antes que el
        // resto: si no, comun.css se queda en el trozo compartido de las piezas comunes y llega antes
        // que base.css. Las hojas de pantalla van después de las dos (pantallas.prueba.js).
        codeSplitting: { groups: [{ name: 'estilos', test: /[\\/]estilos[\\/](base|comun)\.css$/ }] },
      },
    },
  },
  // Vitest: solo ejecuta los archivos *.prueba.js(x), en un navegador simulado (jsdom) y con funciones globales (describe, it, expect).
  test: {
    // Las pruebas se llaman *.prueba.js, no *.test.js: el resto del
    // proyecto está en español y el nombre del archivo también.
    // servidor-entrega.prueba.js: el servidor del front del paquete de entrega (corre en Node).
    include: ['src/**/*.prueba.{js,jsx}', 'servidor-entrega.prueba.js'],
    environment: 'jsdom',
    globals: true,
    setupFiles: './src/prueba/preparar.js',
  },
})
