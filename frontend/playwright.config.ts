import { defineConfig, devices } from '@playwright/test';

// Browser-Tests der Oberfläche gegen den Vorschauserver; die REST-API wird je Test simuliert.
// Ein Test gegen das vollständige System läuft zusätzlich im CI-Job „Docker Compose“ (E2E_BASE_URL).
const external = process.env.E2E_BASE_URL;

export default defineConfig({
  testDir: './e2e',
  timeout: 30_000,
  retries: process.env.CI ? 1 : 0,
  reporter: [['list']],
  use: {
    baseURL: external ?? 'http://localhost:4173',
    locale: 'de-AT',
    trace: 'retain-on-failure',
  },
  projects: [
    { name: 'mobile', use: { ...devices['Pixel 7'] } },
    { name: 'desktop', use: { ...devices['Desktop Chrome'] } },
  ],
  webServer: external ? undefined : {
    command: 'npm run build && npx vite preview --port 4173 --strictPort',
    url: 'http://localhost:4173',
    reuseExistingServer: !process.env.CI,
    timeout: 120_000,
  },
});
