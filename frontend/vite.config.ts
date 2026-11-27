import { fileURLToPath } from 'node:url';
import react from '@vitejs/plugin-react';
import type { Connect, Plugin } from 'vite';
import { defineConfig } from 'vitest/config';

/** Leitet /admin/* im Entwicklungs- und Vorschauserver auf admin.html um (wie Nginx in Produktion). */
function adminFallback(): Plugin {
  const rewrite: Connect.NextHandleFunction = (req, _res, next) => {
    const path = (req.url ?? '').split('?')[0];
    if ((path === '/admin' || path.startsWith('/admin/')) && !path.includes('.')) {
      req.url = '/admin.html';
    }
    next();
  };
  return {
    name: 'findme-admin-fallback',
    configureServer(server) {
      server.middlewares.use(rewrite);
    },
    configurePreviewServer(server) {
      server.middlewares.use(rewrite);
    },
  };
}

// Zwei Einstiegspunkte: öffentliches Frontend + Benutzerportal (index.html) und das
// eigenständige Administrationsportal (admin.html), das separat abgesichert ausgeliefert wird.
export default defineConfig({
  plugins: [react(), adminFallback()],
  build: {
    sourcemap: false,
    rollupOptions: {
      input: {
        main: fileURLToPath(new URL('./index.html', import.meta.url)),
        admin: fileURLToPath(new URL('./admin.html', import.meta.url)),
      },
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  test: {
    environment: 'jsdom',
    include: ['src/**/*.test.{ts,tsx}'],
    exclude: ['e2e/**', 'node_modules/**'],
  },
});
