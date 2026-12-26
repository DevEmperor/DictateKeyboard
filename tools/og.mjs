// Renders tools/og.html → public/media/og.png (1200×630), and into public/media/<language>/ for the others.
// Needs a browser that plays H.264; CHROME=/usr/bin/chromium npm run og [-- <path for GitHub's 1280×640 preview>]
import { chromium } from "@playwright/test";
import { execFileSync } from "node:child_process";
import { mkdirSync, readFileSync } from "node:fs";
import { createServer } from "vite";
import { address, languages, marked } from "../languages.js";

const server = await createServer({ server: { port: 4190, strictPort: true }, logLevel: "error" });
await server.listen();
const browser = await chromium.launch({ executablePath: process.env.CHROME });
const shoot = async (code, width, height, path) => {
  const page = await browser.newPage({ viewport: { width, height } });
  await page.goto(`http://localhost:4190${address(code, "/tools/og.html")}`);
  await page.evaluate(() => Promise.all([document.fonts.ready, ...[...document.querySelectorAll("video")].map((video) =>
    new Promise((done) => { video.onseeked = done; video.currentTime = 12.2; }))]));
  await page.waitForTimeout(300);
  // 256 colours are enough for a picture of sky, keys and two screens, and make it a third of the size.
  execFileSync("magick", ["-", "-dither", "FloydSteinberg", "-colors", "256", `PNG8:${path}`], { input: await page.screenshot() });
  await page.close();
};
const texts = marked(readFileSync("tools/og.html", "utf8")).map(([key]) => key);
for (const [code, { base }] of Object.entries(languages)) {
  // The same words as in the base language make the same picture.
  if (base && !texts.some((key) => key in JSON.parse(readFileSync(`languages/${code}.json`, "utf8")))) continue;
  const folder = `public/media/${code === "en" ? "" : code}`;
  mkdirSync(folder, { recursive: true });
  await shoot(code, 1200, 630, `${folder}/og.png`);
}
if (process.argv[2]) await shoot("en", 1280, 640, process.argv[2]);
await browser.close();
await server.close();
