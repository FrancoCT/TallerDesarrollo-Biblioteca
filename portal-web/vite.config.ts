import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Proxy de desarrollo: el portal llama a /api/... (sin CORS) y Vite lo reparte entre los microservicios.
// En Docker (Fase P3) nginx hará el mismo reparto.
const USUARIOS = 'http://localhost:8081';
const LIBROS = 'http://localhost:8082';
const PRESTAMOS = 'http://localhost:8083';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      '/api/auth': USUARIOS,
      '/api/usuarios': USUARIOS,
      '/api/libros': LIBROS,
      '/api/categorias': LIBROS,
      '/api/prestamos': PRESTAMOS,
      '/api/reservas': PRESTAMOS,
    },
  },
});
