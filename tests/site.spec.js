import { expect, test } from "@playwright/test";
import { readFileSync } from "node:fs";

const facts = JSON.parse(readFileSync(new URL("../facts.json", import.meta.url), "utf8"));
const plays = test.extend({});
plays.skip(!process.env.CHROME, "needs a browser with H.264, see playwright.config.js");

let problems;
test.beforeEach(({ page }) => {
  problems = [];
  page.on("pageerror", (error) => problems.push(error.message));
  page.on("console", (message) => message.type() === "error" && problems.push(message.text()));
  page.on("response", (response) => response.status() >= 400 && problems.push(`${response.status()} ${response.url()}`));
});
test.afterEach(() => expect(problems).toEqual([]));

test("the first screen says what it is, what it costs and where to get it", async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 720 });
  await page.goto("/");
  await expect(page.locator("h1")).toHaveText(`Type it in ${facts.typedSeconds} seconds, or say it in ${facts.spokenSeconds}.`);
  const badge = page.locator(".hero .badge");
  await expect(badge).toBeInViewport({ ratio: 1 });
  await expect(page.locator(".hero .buy p")).toContainText(`${facts.priceUS} once, no subscription`);
});

test("every Play link is tagged with the place it sits in", async ({ page }) => {
  await page.goto("/");
  const links = await page.locator('a[href*="play.google.com"]').evaluateAll((all) => all.map((a) => a.href));
  const media = links.map((href) => new URLSearchParams(new URL(href).searchParams.get("referrer")).get("utm_medium"));
  expect(media).toEqual(["header", "hero", "footer"]);
});

for (const [name, width, height] of [["phone", 360, 740], ["tablet", 820, 1180], ["laptop", 1280, 720], ["wide", 1920, 1080]]) {
  test(`nothing sticks out sideways on a ${name}`, async ({ page }) => {
    await page.setViewportSize({ width, height });
    for (const path of ["/", "/imprint", "/privacy"]) {
      await page.goto(path);
      expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0);
    }
  });
}

test("the theme picker recolours the page and swaps the keyboard, by keyboard too", async ({ page }) => {
  await page.goto("/");
  const look = page.locator(".look");
  await page.getByLabel("Night").check({ force: true });
  await expect(look).toHaveAttribute("data-theme", "night");
  await expect(look.locator(".keys img")).toHaveAttribute("src", /theme-night\.webp$/);
  await expect(look).toHaveCSS("background-color", "rgb(33, 33, 33)");
  await page.keyboard.press("ArrowRight");
  await expect(look).toHaveAttribute("data-theme", "sand");
  for (const value of await page.locator(".themes input").evaluateAll((all) => all.map((input) => input.value))) {
    expect((await page.request.get(`/media/theme-${value}.webp`)).headers()["content-type"]).toBe("image/webp");
  }
});

test("questions open and close", async ({ page }) => {
  await page.goto("/");
  const question = page.locator("details", { hasText: "Do I need an API key?" });
  await question.locator("summary").click();
  await expect(question.locator("p")).toBeVisible();
});

test("imprint and privacy are pages of their own", async ({ page }) => {
  await page.goto("/imprint");
  await expect(page.locator("main")).toContainText("§ 5 DDG");
  await page.goto("/privacy");
  await expect(page.locator("main")).toContainText("Cloudflare Web Analytics");
});

test("the page works without JavaScript", async ({ browser }) => {
  const page = await browser.newPage({ javaScriptEnabled: false });
  await page.goto("/");
  await expect(page.locator(".tour .phone")).toHaveCount(4);
  for (const phone of await page.locator(".tour .phone").all()) await expect(phone).toHaveCSS("opacity", "1");
  await expect(page.locator(".clock").first()).toHaveText(`${facts.typedSeconds} s`);
});

plays("both recordings run in step and the clocks stop when the message is sent", async ({ page }) => {
  await page.goto("/");
  const times = () => page.locator(".race video").evaluateAll((all) => all.map((video) => video.currentTime));
  await expect.poll(async () => (await times())[0], { timeout: 10_000 }).toBeGreaterThan(1);
  await page.locator(".race video").evaluateAll((all) => all.forEach((video) => { video.currentTime = 13; }));
  await expect(page.locator(".clock").nth(1)).toHaveText(`${facts.spokenSeconds} s`);
  await expect(page.locator(".clock").nth(0)).toHaveText("13 s");
  const [typed, spoken] = await times();
  expect(Math.abs(typed - spoken)).toBeLessThan(0.25);
  await page.locator(".race video").evaluateAll((all) => all.forEach((video) => { video.currentTime = 34; }));
  await expect(page.locator(".clock").nth(0)).toHaveText(`${facts.typedSeconds} s`);
  await page.getByRole("button", { name: "Pause" }).click();
  await expect.poll(() => page.locator(".race video").evaluateAll((all) => all.every((video) => video.paused))).toBe(true);
});

plays("the phone shows the clip of the paragraph in the middle, and only that one runs", async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto("/");
  for (const [index, clip] of ["reword", "voicenote", "floating", "offline"].entries()) {
    await page.locator(".tour .copy").nth(index).evaluate((copy) => copy.scrollIntoView({ block: "center" }));
    await expect(page.locator("article.on video")).toHaveAttribute("src", new RegExp(clip));
    await expect.poll(() => page.locator(".tour video").evaluateAll((all) => all.map((video) => !video.paused))).toEqual([0, 1, 2, 3].map((i) => i === index));
  }
});

plays("with reduced motion nothing moves by itself", async ({ browser }) => {
  const page = await browser.newPage({ reducedMotion: "reduce" });
  await page.goto("/");
  await page.waitForTimeout(1200);
  expect(await page.locator("video").evaluateAll((all) => all.every((video) => video.paused))).toBe(true);
  await expect(page.locator(".clock").first()).toHaveText(`${facts.typedSeconds} s`);
});
