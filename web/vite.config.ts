import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// In development the page calls /api/* on its own origin and Vite forwards it to Spring Boot, so
// there is no CORS to configure. In production Spring Boot serves the built page itself (web/dist).
export default defineConfig({
  plugins: [react()],
  server: {
    host: '127.0.0.1',
    port: 5174,
    strictPort: true,
    proxy: { '/api': 'http://127.0.0.1:8080' },
  },
});
