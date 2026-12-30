// Renders the graphics of the Google Play listing from tools/store.html: eight screenshots of 1080×1920 and the feature
// graphic of 1024×500, as PNG without transparency, which is what Play asks for.
// CHROME=/usr/bin/chromium npm run store -- <folder> <folder with the phone screens> [locale of Play] [figure]
// needs H.264 and ImageMagick. The folder with the screens holds the English ones; what a language has of its own lies in
// a folder below it with the name of the language and takes the place of the English one.
import { chromium } from "@playwright/test";
import { execFileSync } from "node:child_process";
import { cpSync, existsSync, mkdirSync, mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createServer } from "vite";
import { address, languages } from "../languages.js";

const [folder, screens, locale = "en-US", only] = process.argv.slice(2);
if (!screens) throw new Error("npm run store -- <folder> <folder with the phone screens> [locale] [figure]");
const code = locale in languages ? locale : locale.split("-")[0];
if (!(code in languages)) throw new Error(`no language for ${locale}`);
mkdirSync(folder, { recursive: true });
const merged = mkdtempSync(join(tmpdir(), "screens-"));
for (const part of ["", languages[code].base ?? code, code]) {
  if (existsSync(join(screens, part))) cpSync(join(screens, part), merged, { recursive: true, filter: (path) => path === join(screens, part) || /\.png$/.test(path) });
}
// Several languages can be rendered side by side, each with a server of its own.
const server = await createServer({ server: { port: 4200 + Math.floor(process.pid % 700), fs: { strict: false } }, logLevel: "error" });
await server.listen();
const { port } = server.httpServer.address();
const browser = await chromium.launch({ executablePath: process.env.CHROME });
// Drawn at twice the size and scaled down, so that small type in the phone screens stays clean.
const page = await browser.newPage({ viewport: { width: 1300, height: 1000 }, deviceScaleFactor: 2 });
await page.goto(`http://localhost:${port}${address(code, "/tools/store.html")}?screens=${encodeURIComponent(merged)}`);
await page.waitForSelector("body[data-ready]");
await page.evaluate(() => Promise.all([document.fonts.ready, ...[...document.images].map((image) => image.decode()),
  ...[...document.querySelectorAll("video")].map(async (video) => {
    if (video.readyState < 2) await new Promise((done) => video.addEventListener("loadeddata", done, { once: true }));   // a seek before that is lost
    const moment = +document.body.dataset.moment;
    for (let shown = -1, tries = 0; Math.abs(shown - moment) > 0.1; tries++) {
      if (tries === 20) throw new Error(`${video.src} does not show second ${moment}`);
      shown = await new Promise((done) => {
        video.requestVideoFrameCallback((_, { mediaTime }) => done(mediaTime));
        setTimeout(() => done(-1), 1000);
        video.currentTime = moment + (tries % 2) * 0.034;   // the same time again would not draw anything
      });
    }
    // While the picture is taken Chrome now and then falls back to the first frame, so the clip becomes a still.
    const still = Object.assign(document.createElement("canvas"), { width: video.videoWidth, height: video.videoHeight });
    still.getContext("2d").drawImage(video, 0, 0);
    const image = new Image(); image.src = still.toDataURL(); await image.decode();
    video.poster = image.src; video.removeAttribute("src"); video.load();
  })]));
await page.waitForTimeout(400);
for (const figure of await page.locator("figure[id]").all()) {
  const name = await figure.getAttribute("id");
  if (only && name !== only) continue;
  const png = await figure.screenshot();
  execFileSync("magick", ["-", "-resize", "50%", "-alpha", "off", "-depth", "8", `PNG24:${join(folder, `${name}_${locale}.png`)}`], { input: png });
}
await browser.close();
await server.close();
rmSync(merged, { recursive: true });
