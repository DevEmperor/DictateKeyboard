import { defineConfig } from "@playwright/test";

export default defineConfig({
  testDir: "./tests",
  fullyParallel: true,
  reporter: "line",
  webServer: {
    command: "npm run build && npm run preview -- --host 127.0.0.1 --port 4173 --strictPort",
    url: "http://127.0.0.1:4173",
  },
  use: {
    baseURL: "http://127.0.0.1:4173",
    // Playwright's own Chromium has no H.264. CHROME=/usr/bin/chromium also runs the tests that need the clips to play.
    launchOptions: { executablePath: process.env.CHROME },
  },
});
