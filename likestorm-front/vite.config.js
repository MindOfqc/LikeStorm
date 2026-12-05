import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue()],
  server: {
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:9199',
        // Keep the browser host so Spring's same-origin WebSocket check matches Origin.
        changeOrigin: false,
        ws: true,
      },
    },
  },
})
