import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [vue()],
  build: {
    rollupOptions: {
      // index.html is the public page, admin.html the panel. nginx serves them on different hosts.
      input: ['index.html', 'admin.html'],
    },
  },
  server: {
    proxy: { '/api': 'http://localhost:8080' },
  },
})
