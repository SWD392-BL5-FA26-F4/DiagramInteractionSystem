import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', '')
  const backend = env.VITE_BACKEND_URL ?? 'http://localhost:8080'
  const proxy = {
    '/api': { target: backend, changeOrigin: true },
    '/ws': { target: backend, changeOrigin: true, ws: true },
  }
  return {
    plugins: [react()],
    server: { port: 5173, proxy },
    preview: { port: 4173, proxy },
  }
})
