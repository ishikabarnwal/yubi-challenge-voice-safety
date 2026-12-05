import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// In development the UI runs on Vite (port 5173) and sends /api calls to Spring Boot on 8080.
// In production Spring Boot serves the built files itself, so no proxy is needed.
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
})
