import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'

export default defineConfig(({ mode }) => {
  const tunnelHost = loadEnv(mode, process.cwd(), 'TUNNEL_HOST').TUNNEL_HOST?.trim().toLowerCase()
  const backendTarget = process.env.DEV_BACKEND_TARGET || 'http://127.0.0.1:8081'
  if (tunnelHost && !/^[a-z0-9-]+\.(?:trycloudflare\.com|ngrok-free\.dev)$/.test(tunnelHost)) {
    throw new Error('TUNNEL_HOST must be a single trycloudflare.com or ngrok-free.dev hostname (without https:// or a path)')
  }

  return {
    plugins: [react()],
    server: {
      host: 'localhost',
      port: 5173,
      strictPort: true,
      allowedHosts: tunnelHost ? [tunnelHost] : [],
      cors: {
        origin: ['http://localhost:5173', 'http://127.0.0.1:5173', ...(tunnelHost ? [`https://${tunnelHost}`] : [])],
        credentials: true,
      },
      proxy: {
        '^/api(?:/|$)': {
          target: backendTarget,
          changeOrigin: true,
        },
      },
    },
  }
})
