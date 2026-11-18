import { execSync } from 'node:child_process'
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react-swc'
import { VitePWA } from 'vite-plugin-pwa'
import { pwaOptions } from './pwa.config.js'

// https://vite.dev/config/
// Backend for `npm run dev`; same paths as the nginx proxy in production
const backend = process.env.VITE_DEV_BACKEND || 'http://localhost:8080'

// Behind the proxy the app is same-origin, like behind nginx: drop the browser Origin so the
// backend CORS check does not reject the dev server port (e.g. 403 on /auth/refresh).
const sameOrigin = (target, options = {}) => ({
  target,
  ...options,
  configure: (proxy) => {
    proxy.on('proxyReq', (req) => req.removeHeader('origin'))
    proxy.on('proxyReqWs', (req) => req.removeHeader('origin'))
  },
})

// Lo que se enseña como versión en Ajustes (BUG-106): el día de la compilación
const appVersion = new Date().toISOString().slice(0, 10)

// Commit de la compilación, si hay git (en la imagen de Docker no lo hay: se omite)
let commit = ''
try {
  commit = execSync('git rev-parse --short HEAD', { stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim()
} catch { /* sin git */ }

export default defineConfig({
  define: { __APP_VERSION__: JSON.stringify(appVersion), __APP_COMMIT__: JSON.stringify(commit) },
  build: {
    // T27c: source maps only when the image build has the Sentry token (they are uploaded and never shipped)
    sourcemap: process.env.SENTRY_SOURCEMAPS === 'true' ? 'hidden' : false,
    rollupOptions: {
      output: {
        // The SDK is only imported dynamically (with a DSN): its own chunk, which pwa.config.js keeps out of the precache
        manualChunks: (id) => (id.includes('node_modules/@sentry/') || id.includes('/lib/sentry/sentryClient') ? 'sentry' : undefined),
      },
    },
  },
  plugins: [react(), VitePWA(pwaOptions(process.env))],
  server: {
    proxy: {
      '/api': sameOrigin(backend),
      '/auth': sameOrigin(backend),
      '/actuator': sameOrigin(backend),
      '/ws-asaltamontes': sameOrigin(backend, { ws: true }),
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.js',
    restoreMocks: true,
  },
})
