// Renders the README pictures of the app from tools/readme.html into the folder given.
// CHROME=/usr/bin/chromium npm run readme -- <img folder> [race]     needs H.264 and, for the race, img2webp
import { chromium } from "@playwright/test";
import { execFileSync } from "node:child_process";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createServer } from "vite";

const [folder, only] = process.argv.slice(2);
if (!folder) throw new Error("Where to? npm run readme -- <folder>");
mkdirSync(join(folder, "keyboard"), { recursive: true });
const server = await createServer({ server: { port: 4190, strictPort: true }, logLevel: "error" });
await server.listen();
const browser = await chromium.launch({ executablePath: process.env.CHROME });
const scratch = mkdtempSync(join(tmpdir(), "readme-"));

const open = async (deviceScaleFactor) => {
  const page = await browser.newPage({ viewport: { width: 1300, height: 900 }, deviceScaleFactor });
  await page.goto("http://localhost:4190/tools/readme.html");
  await page.waitForSelector("body[data-ready]");
  await page.evaluate(() => Promise.all([document.fonts.ready, ...[...document.images].map((image) => image.decode())]));
  return page;
};
const seek = (page, selector, time) => page.evaluate(([selector, time]) => Promise.all([...document.querySelectorAll(selector)].map((video) =>
  new Promise((done) => { video.onseeked = done; video.currentTime = time ?? +video.dataset.at; }))), [selector, time]);

if (only !== "race") {
  const page = await open(2);
  await seek(page, "video[data-at]");
  await page.waitForTimeout(300);
  for (const figure of await page.locator("figure[id]:not(#race)").all()) {
    const name = (await figure.getAttribute("id")).replace("keyboard-", "keyboard/");
    const png = join(scratch, "still.png");
    writeFileSync(png, await figure.screenshot({ omitBackground: true }));
    // Pictures that stand side by side bring their gap along: GitHub leaves only a space between them.
    const gap = await figure.evaluate((figure) => figure.matches(".half, .shot")) ? ["-bordercolor", "none", "-border", "14x0"] : [];
    execFileSync("magick", [png, ...gap, "-quality", "88", join(folder, `${name}.webp`)]);
  }
}

if (!only || only === "race") {
  // The race at its real speed: ten pictures a second, with the clocks set by hand.
  const frames = 360;
  const name = (frame) => join(scratch, `${String(frame).padStart(4, "0")}.png`);
  const shoot = async (from, to) => {
    const page = await open(1.5);
    for (let frame = from; frame < to; frame++) {
      const time = frame / 10;
      await seek(page, "#race video", time + 0.02);
      await page.evaluate((time) => document.querySelectorAll("#race .lane").forEach((lane) => {
        const clock = lane.querySelector(".clock");
        const { from, to } = clock.dataset;
        const seconds = Math.min(Math.max(time, from), to) - from;
        clock.textContent = `${Math.round(seconds)} s`;
        lane.querySelector(".track i").style.transform = `scaleX(${seconds / 31.7})`;
        lane.classList.toggle("sent", time >= to);
      }), time);
      await page.locator("#race").screenshot({ path: name(frame), omitBackground: true });
    }
  };
  await Promise.all([0, 1, 2, 3].map((part) => shoot(part * frames / 4, (part + 1) * frames / 4)));
  const files = Array.from({ length: frames }, (_, frame) => name(frame));
  execFileSync("img2webp", ["-loop", "0", "-kmax", "0", "-d", "100", "-lossy", "-q", "62", "-m", "4", ...files, "-o", join(folder, "race.webp")]);
}
rmSync(scratch, { recursive: true });
await browser.close();
await server.close();
