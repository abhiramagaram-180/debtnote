import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// The page runs on port 5173 and Spring Boot runs on port 8080.
// Vite passes these two paths on to Spring Boot.
const backend = process.env.BACKEND_URL || 'http://localhost:8080'

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    strictPort: true, // the backend only accepts pages from port 5173
    proxy: {
      '/expenses': backend,
      '/balances': backend,
    },
  },
})
