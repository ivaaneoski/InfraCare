import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: './e2e',
  timeout: 60000,
  retries: 0,
  use: {
    baseURL: process.env.INFRACARE_BASE_URL || 'http://127.0.0.1:8080',
    headless: true,
    ...(process.platform === 'win32' ? { channel: 'chrome' } : {}),
    viewport: { width: 1440, height: 900 },
  },
});
