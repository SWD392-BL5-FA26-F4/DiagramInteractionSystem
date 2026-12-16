import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', '')
  const backend = env.VITE_BACKEND_URL ?? 'http://localhost:8080'
  const collab = env.VITE_COLLAB_URL ?? 'http://localhost:4600'
  const proxy = {
    '/api': { target: backend, changeOrigin: true },
    '/ws': { target: backend, changeOrigin: true, ws: true },
    // Yjs collaboration sidecar (Binary WebSocket). Same-origin path keeps
    // the browser URL simple: ws(s)://host/collab -> Node sidecar.
    '/collab': { target: collab, changeOrigin: true, ws: true },
  }
  return {
    plugins: [react()],
    server: { port: 5173, proxy },
    preview: { port: 4173, proxy },
  }
})
