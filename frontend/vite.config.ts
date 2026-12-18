import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // Send API calls to the Spring Boot backend so the browser sees one origin (no CORS setup needed).
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
})
