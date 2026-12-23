import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

// In development the frontend calls relative /api URLs; Vite proxies them to Spring Boot,
// so no CORS round-trips are needed locally. In production set VITE_API_BASE_URL instead.
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  return {
    plugins: [react(), tailwindcss()],
    server: {
      port: 5173,
      proxy: {
        '/api': {
          target: env.VITE_DEV_PROXY_TARGET || 'http://localhost:8080',
          changeOrigin: true,
          // Through the proxy the browser sees a same-origin request, so drop Origin: otherwise Spring's CORS check
          // returns 403 whenever Vite falls back to another port (5174, ...) because 5173 is busy.
          configure: (proxy) => proxy.on('proxyReq', (proxyReq) => proxyReq.removeHeader('origin')),
        },
      },
    },
  }
})
