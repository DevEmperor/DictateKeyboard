import { expect, test } from "@playwright/test";
import { createHash } from "node:crypto";
import { readFileSync } from "node:fs";
import { address, languages, localize } from "../languages.js";

const facts = JSON.parse(readFileSync(new URL("../facts.json", import.meta.url), "utf8"));
const [typedSeconds, spokenSeconds] = facts.race.en.map((until) => Math.round(until - 0.6));
const policy = readFileSync(new URL("../public/_headers", import.meta.url), "utf8").match(/Content-Security-Policy: (.*)/)[1];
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

const centre = (locator) => locator.evaluate((element) => element.scrollIntoView({ block: "center", behavior: "instant" }));

test("the first screen says what it is, what it costs, how it is rated and where to get it", async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 720 });
  await page.goto("/");
  await expect(page.locator("h1")).toHaveText(`Type it in ${typedSeconds} seconds, or say it in ${spokenSeconds}.`);
  await expect(page.locator(".hero .badge")).toBeInViewport({ ratio: 1 });
  await expect(page.locator(".hero .buy p")).toContainText(`$${facts.prices.US[0]} once, no subscription`);
  await expect(page.locator(".proof")).toBeInViewport({ ratio: 1 });
  for (const fact of [`${facts.rating} on Google Play`, facts.installs, facts.stars]) await expect(page.locator(".proof")).toContainText(fact);
});

test("every Play link is tagged with the place it sits in", async ({ page }) => {
  await page.goto("/");
  const links = await page.locator('a[href*="play.google.com"]').evaluateAll((all) => all.map((a) => a.href));
  const media = links.map((href) => new URLSearchParams(new URL(href).searchParams.get("referrer")).get("utm_medium"));
  expect(media).toEqual(["header", "hero", "proof", "reviews", "footer", "foot"]);
});

test("nothing on the page breaks the security policy it is served with", async ({ page }) => {
  await page.route("/", async (route) => {
    const response = await route.fetch();
    await route.fulfill({ response, headers: { ...response.headers(), "content-security-policy": policy } });
  });
  await page.goto("/");
  await page.getByLabel("How long do you talk to your phone?").fill("60");
  await expect(page.locator("#c-openai")).toHaveText("$5.40");
  await centre(page.locator(".board"));
  await page.locator(".board .key").first().hover();
  await expect(page.locator(".strip")).toContainText("OpenAI");
});

async function fits(page, where) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), where).toBeLessThanOrEqual(0);
  // Asked until it is so: after a change of the width the menu takes a moment to fold.
  await expect.poll(() => page.locator(".top").evaluate((top) => {
    const boxes = [...top.querySelectorAll(".brand, .menu a, .get, button.tongue, .burger")].map((element) => element.getBoundingClientRect()).filter((box) => box.width);
    return boxes.slice(1).filter((box, i) => box.left < boxes[i].right).length;
  }), where).toBe(0);
}

for (const [name, width, height] of [["small phone", 320, 640], ["phone", 390, 844], ["tablet", 820, 1180], ["small laptop", 1152, 720], ["laptop", 1280, 720], ["wide screen", 1920, 1080]]) {
  test(`nothing sticks out sideways on a ${name}, and the header fits`, async ({ page }) => {
    await page.setViewportSize({ width, height });
    for (const path of ["/", "/imprint", "/privacy"]) {
      await page.goto(path);
      await fits(page, path);
    }
  });
}

for (const code of Object.keys(languages).filter((code) => code !== "en")) {
  test(`the page in ${code} is complete, says what it is in, and fits every screen`, async ({ page }) => {
    await page.goto(address(code, "/"));
    await expect(page.locator("html")).toHaveAttribute("lang", languages[code].tag);
    await expect(page.locator("body")).not.toContainText(/\[\[|\]\]|\{\{|\}\}/);
    await expect(page.locator('link[rel="canonical"]')).toHaveAttribute("href", `https://dictatekeyboard.com${address(code, "/")}`);
    await page.evaluate(() => document.fonts.ready);
    // Around 1280 and 1376 pixels the header gains its links and their icons.
    for (const width of [320, 390, 560, 820, 1152, 1279, 1280, 1375, 1376, 1920]) {
      await page.setViewportSize({ width, height: 800 });
      await fits(page, `${code} at ${width}`);
    }
    for (const src of await page.locator("main img, main video").evaluateAll((all) => all.map((media) => media.getAttribute("src")))) {
      expect((await page.request.get(src)).headers()["content-type"], src).toMatch(/^(image|video)\//);
    }
    for (const path of ["privacy", "imprint"]) {
      await page.goto(address(code, `/${path}`));
      await expect(page.locator("html")).toHaveAttribute("lang", languages[code].tag);
      await expect(page.locator("h1")).toBeVisible();
    }
  });
}

test("search engines are told what each page is, in which language and for whom", async ({ request }) => {
  const seen = new Set();
  for (const code of Object.keys(languages)) {
    for (const path of ["/", "/privacy", "/imprint"]) {
      const html = await (await request.get(address(code, path))).text();
      const [title, description] = [/<title>(.+?)<\/title>/, /<meta name="description" content="(.+?)">/].map((pattern) => html.match(pattern)[1]);
      // Google cuts longer ones off.
      expect(title.length, title).toBeLessThanOrEqual(62);
      expect(description.length, description).toBeLessThanOrEqual(165);
      seen.add(`${code} ${title}`).add(`${code} ${description}`);
      const audiences = [...html.matchAll(/hreflang="([^"]+)" href="https:\/\/dictatekeyboard\.com([^"]*)">/g)];
      expect(new Set(audiences.map(([, audience]) => audience)).size).toBe(audiences.length);
      for (const [, audience] of audiences) expect(audience).toMatch(/^([a-z]{2}(-[A-Z]{2})?|x-default)$/);
      expect(audiences.some(([, , target]) => target === address(code, path)), `${code} names itself`).toBe(true);
      if (path !== "/") continue;
      const { "@graph": [site, app] } = JSON.parse(html.match(/<script type="application\/ld\+json">(.+?)<\/script>/s)[1]);
      expect(site.url).toBe("https://dictatekeyboard.com/");
      expect([app.offers.price, app.offers.priceCurrency]).toEqual(facts.prices[languages[code].country]);
    }
  }
  expect(seen.size).toBe(Object.keys(languages).length * 6);
});

test("visitors get the page in the first language of their browser that exists", async ({ browser }) => {
  for (const [locale, path] of [["de-AT", "/de/"], ["pt-PT", "/pt-pt/"], ["pt-BR", "/pt/"], ["pt", "/pt/"], ["es-ES", "/es/"], ["es-MX", "/es-419/"], ["fr-CA", "/fr-ca/"], ["fr-CH", "/fr/"], ["ja", "/ja/"], ["en-GB", "/"], ["nl-NL", "/"]]) {
    const page = await browser.newPage({ locale });
    await page.goto("/?utm_source=x#reviews");
    await page.waitForURL((url) => url.pathname === path);
    expect(new URL(page.url()).search + new URL(page.url()).hash, locale).toBe("?utm_source=x#reviews");
    await page.close();
  }
  // Only the start page does so: whoever follows a link to another one gets that one.
  const page = await browser.newPage({ locale: "de" });
  await page.goto("/privacy");
  await page.waitForLoadState();
  expect(new URL(page.url()).pathname).toBe("/privacy");
  await page.close();
});

test("a language that was picked is kept, English too", async ({ browser }) => {
  const page = await browser.newPage({ locale: "de", viewport: { width: 1280, height: 800 } });
  await page.goto("/");
  await page.waitForURL("**/de/");
  await page.getByRole("button", { name: "DE, Sprache: Deutsch" }).click();
  await page.locator("#picker").getByRole("link", { name: "English" }).click();
  await page.waitForURL((url) => url.pathname === "/");
  await expect(page.locator("html")).toHaveAttribute("lang", "en");
  await page.goto("about:blank");
  await page.goto("/");
  await page.waitForLoadState();
  expect(new URL(page.url()).pathname).toBe("/");
  await page.close();
});

test("a phone finds the languages through the menu", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto("/");
  await page.getByRole("button", { name: "Menu" }).click();
  await page.locator(".menu .tongue a").click();
  await expect(page.locator("#languages")).toBeInViewport();
  await expect(page.locator("#languages ul")).toHaveCSS("background-image", "none"); // once took the look of the section .languages
  await page.locator("#languages").getByRole("link", { name: "Polski" }).click();
  await expect(page.locator("html")).toHaveAttribute("lang", "pl");
});

test("the seconds in the headline agree with their number in Polish and Russian", async ({ page }) => {
  // Both inflect the word after the number, and the number changes whenever the race is recorded again.
  const words = { pl: { one: "sekundę", few: "sekundy", many: "sekund" }, ru: { one: "секунду", few: "секунды", many: "секунд" } };
  for (const [code, forms] of Object.entries(words)) {
    const seconds = Math.round((facts.race[code] ?? facts.race.en)[0] - 0.6);
    await page.goto(address(code, "/"));
    expect((await page.locator("h1").innerText()).replace(/\s+/g, " ")).toContain(`${seconds} ${forms[new Intl.PluralRules(code).select(seconds)]} `);
  }
});

test("a missing translation stops the build", () => {
  expect(() => localize("[[A text nobody has translated]]", "de", "/")).toThrow("lacks 1 texts");
  expect(localize("[[Spoken|a note]] {{seconds spokenSeconds}}", "en", "/")).toBe(`Spoken ${spokenSeconds} s`);
});

test("a card of the deck only sticks where it can be seen as a whole", async ({ page }) => {
  await page.goto("/");
  for (const [width, height] of [[1200, 752], [1280, 720], [1366, 768], [1440, 790], [1920, 1080]]) {
    await page.setViewportSize({ width, height });
    const cut = await page.locator(".card").evaluateAll((all) => all.filter((card) => {
      const { position, top } = getComputedStyle(card);
      return position === "sticky" && parseFloat(top) + card.offsetHeight > innerHeight;
    }).length);
    expect(cut, `${width}×${height}`).toBe(0);
  }
});

test("the menu opens on a phone, leads to a section and closes again", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto("/");
  const link = page.locator(".menu a", { hasText: "Speech engines" });
  await expect(link).toBeHidden();
  await page.getByRole("button", { name: "Menu" }).click();
  await expect(link).toBeInViewport({ ratio: 1 });
  await link.click();
  await expect(link).toBeHidden();
  await expect(page.locator("#h-listening")).toBeInViewport();
});

test("the header marks the section being read", async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto("/");
  await expect(page.locator(".menu [aria-current]")).toHaveCount(0);
  for (const [section, name] of [["keyboard", "Keyboard"], ["reviews", "Reviews"]]) {
    await centre(page.locator(`#${section}`));
    await expect(page.locator(".menu [aria-current]")).toHaveText(name);
  }
});

test("a prompt changes the dictated message", async ({ page }) => {
  await page.goto("/");
  await expect(page.locator(".t-said")).toBeVisible();
  await page.getByLabel("Translate to Spanish").check({ force: true });
  await expect(page.locator(".t-spanish")).toBeVisible();
  await expect(page.locator(".t-said")).toBeHidden();
});

test("every feature of the keyboard has its own picture", async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.goto("/");
  const phones = page.locator(".tour .phone");
  await expect(phones).toHaveCount(10);
  await centre(page.locator(".tour"));
  await page.locator('label[for="f-numpad"]').hover();
  await expect(page.locator('li:has(#f-numpad) .phone')).toHaveCSS("opacity", "1");
  await expect(page.locator('li:has(#f-glide) .phone')).toHaveCSS("opacity", "0");
  for (const src of await page.locator("main img").evaluateAll((all) => all.map((img) => img.getAttribute("src")))) {
    expect((await page.request.get(src)).headers()["content-type"], src).toMatch(/^image\//);
  }
});

test("the theme picker recolours the page, by keyboard too", async ({ page }) => {
  await page.goto("/");
  const look = page.locator(".look");
  await page.getByLabel("Night").check({ force: true });
  await expect(look).toHaveCSS("background-color", "rgb(33, 33, 33)");
  await page.keyboard.press("ArrowRight");
  await page.keyboard.press("ArrowRight");
  await expect(page.getByLabel("Glass")).toBeChecked();
  await expect(look).toHaveCSS("background-color", "rgb(32, 48, 58)");
});

test("swiping through the looks on a phone recolours the page as well", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto("/");
  await expect(page.getByLabel("Glass")).toBeChecked();
  await page.locator(".shelf").evaluate((shelf) => { shelf.scrollLeft = shelf.scrollWidth; });
  await expect(page.getByLabel("Green")).toBeChecked();
});

test("a clip that was recorded anew gets a new address, because the old one is cached for a week", async () => {
  for (const page of ["dist/index.html", "dist/de/index.html"]) {
    const media = [...readFileSync(page, "utf8").matchAll(/(\/media\/[\w./-]+)(\?v=(\w+))?/g)];
    expect(media.length).toBeGreaterThan(40);
    for (const [, path, , version] of media) expect(version, path).toBe(createHash("sha256").update(readFileSync(`public${path}`)).digest("hex").slice(0, 8));
  }
});

test("each way of listening explains itself and lights its key", async ({ page }) => {
  await page.goto("/");
  for (const [name, heading, key] of [["Your phone", "The voice stays in your pocket", ".k-phone"], ["Your own server", "Your machine, your rules", ".k-server"], ["Dictate Cloud", "For everyone who doesn’t want to deal with keys", ".k-cloud"]]) {
    await page.locator(".routes label", { hasText: name }).click();
    await expect(page.getByRole("heading", { name: heading })).toBeVisible();
    await expect(page.locator(`.board ${key}`)).toHaveCSS("opacity", "1");
    await expect(page.locator(".board .key").first()).toHaveCSS("opacity", "0.32");
  }
});

test("a language switches the keys", async ({ page }) => {
  await page.goto("/");
  await page.getByLabel("Ελληνικά").check({ force: true });
  await expect(page.locator(".l-el")).toHaveCSS("opacity", "1");
  await expect(page.locator(".l-hi")).toHaveCSS("opacity", "0");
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
  await expect(page.locator(".clock").first()).toHaveText(`${typedSeconds} s`);
  await page.locator('label[for="f-emoji"]').click();
  await expect(page.locator('li:has(#f-emoji) .phone')).toHaveCSS("opacity", "1");
  await page.locator(".routes label", { hasText: "Your phone" }).click();
  await expect(page.getByRole("heading", { name: "The voice stays in your pocket" })).toBeVisible();
});

plays("both recordings run in step and the clocks stop when the message is sent", async ({ page }) => {
  await page.goto("/");
  const times = () => page.locator(".race video").evaluateAll((all) => all.map((video) => video.currentTime));
  await expect.poll(async () => (await times())[0], { timeout: 10_000 }).toBeGreaterThan(1);
  await page.locator(".race video").evaluateAll((all) => all.forEach((video) => { video.currentTime = 13; }));
  await expect(page.locator(".clock").nth(1)).toHaveText(`${spokenSeconds} s`);
  await expect(page.locator(".clock").nth(0)).toHaveText("13 s");
  await expect(page.locator(".lane").nth(1)).toHaveClass(/sent/);
  await expect(page.locator(".lane").nth(0)).not.toHaveClass(/sent/);
  const [typed, spoken] = await times();
  expect(Math.abs(typed - spoken)).toBeLessThan(0.25);
  await page.locator(".race video").evaluateAll((all) => all.forEach((video) => { video.currentTime = 34; }));
  await expect(page.locator(".clock").nth(0)).toHaveText(`${typedSeconds} s`);
  await page.getByRole("button", { name: "Pause" }).click();
  await expect.poll(() => page.locator(".race video").evaluateAll((all) => all.every((video) => video.paused))).toBe(true);
});

plays("only the clips of the card on top are running", async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 800 });
  await page.goto("/");
  for (const clip of ["reword", "live", "voicenote", "floating", "offline"]) {
    // A stuck card reports where it sticks, so the page is scrolled to where the card would lie without that.
    await page.locator(".card", { has: page.locator(`video[src*="${clip}"]`) }).evaluate((card) => {
      const cards = [...card.parentElement.children];
      const top = card.parentElement.getBoundingClientRect().top + scrollY;
      scrollTo({ top: top + cards.indexOf(card) * (card.offsetHeight + 45) - 90, behavior: "instant" });
    });
    const running = () => page.locator(".deck video").evaluateAll((all) => all.filter((video) => !video.paused).map((video) => video.src.match(/(\w+)\.mp4/)[1]));
    await expect.poll(async () => (await running()).filter((name) => name !== "styles")).toEqual([clip]);
  }
});

plays("with reduced motion nothing moves by itself", async ({ browser }) => {
  const page = await browser.newPage({ reducedMotion: "reduce" });
  await page.goto("/");
  await page.waitForTimeout(1200);
  await centre(page.locator(".card").first());
  await page.waitForTimeout(400);
  expect(await page.locator("video").evaluateAll((all) => all.every((video) => video.paused))).toBe(true);
  await expect(page.locator(".clock").first()).toHaveText(`${typedSeconds} s`);
});
