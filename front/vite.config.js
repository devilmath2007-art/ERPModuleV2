import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';
export default defineConfig({
  plugins: [react()],
  base: '/react/',
  server: { port: 5173, strictPort: true, proxy: { '/api': { target: 'http://localhost:8088', changeOrigin: true } } },
  build: { outDir: 'dist', manifest: true }
});
