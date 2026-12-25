// Renders the graphics of the Google Play listing from tools/store.html: eight screenshots of 1080×1920 and the feature
// graphic of 1024×500, as PNG without transparency, which is what Play asks for.
// CHROME=/usr/bin/chromium npm run store -- <folder> <folder with the phone screens>     needs H.264 and ImageMagick
import { chromium } from "@playwright/test";
import { execFileSync } from "node:child_process";
import { mkdirSync, realpathSync } from "node:fs";
import { join } from "node:path";
import { createServer } from "vite";

const [folder, screens, only] = process.argv.slice(2);
if (!screens) throw new Error("npm run store -- <folder> <folder with the phone screens> [figure]");
mkdirSync(folder, { recursive: true });
const server = await createServer({ server: { port: 4190, strictPort: true, fs: { strict: false } }, logLevel: "error" });
await server.listen();
const browser = await chromium.launch({ executablePath: process.env.CHROME });
// Drawn at twice the size and scaled down, so that small type in the phone screens stays clean.
const page = await browser.newPage({ viewport: { width: 1300, height: 1000 }, deviceScaleFactor: 2 });
await page.goto(`http://localhost:4190/tools/store.html?screens=${encodeURIComponent(realpathSync(screens))}`);
await page.waitForSelector("body[data-ready]");
await page.evaluate(() => Promise.all([document.fonts.ready, ...[...document.images].map((image) => image.decode()),
  ...[...document.querySelectorAll("video")].map((video) => new Promise((done) => { video.onseeked = done; video.currentTime = 12.2; }))]));
await page.waitForTimeout(400);
for (const figure of await page.locator("figure[id]").all()) {
  const name = await figure.getAttribute("id");
  if (only && name !== only) continue;
  const png = await figure.screenshot();
  execFileSync("magick", ["-", "-resize", "50%", "-alpha", "off", "-depth", "8", `PNG24:${join(folder, `${name}_en-EN.png`)}`], { input: png });
}
await browser.close();
await server.close();
