// Renders tools/og.html → public/media/og.png (1200×630) and, with a path argument, GitHub's 1280×640 preview.
// Needs a browser that plays H.264; CHROME=/usr/bin/chromium npm run og
import { chromium } from "@playwright/test";
import { createServer } from "vite";

const server = await createServer({ server: { port: 4190, strictPort: true }, logLevel: "error" });
await server.listen();
const browser = await chromium.launch({ executablePath: process.env.CHROME });
const shoot = async (width, height, path) => {
  const page = await browser.newPage({ viewport: { width, height } });
  await page.goto("http://localhost:4190/tools/og.html");
  await page.evaluate(() => Promise.all([document.fonts.ready, ...[...document.querySelectorAll("video")].map((video) =>
    new Promise((done) => { video.onseeked = done; video.currentTime = 12.2; }))]));
  await page.waitForTimeout(300);
  await page.screenshot({ path });
};
await shoot(1200, 630, "public/media/og.png");
if (process.argv[2]) await shoot(1280, 640, process.argv[2]);
await browser.close();
await server.close();
