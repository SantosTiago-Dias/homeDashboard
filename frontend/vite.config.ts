import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react()],
  // `npm run dev` uses the API of the running Docker stack.
  server: { proxy: { '/api': 'http://localhost:8080' } },
})
