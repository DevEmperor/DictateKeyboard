import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { defineConfig } from "vite";

const root = import.meta.dirname;
const PLAY = "https://play.google.com/store/apps/details?id=net.devemperor.dictate";

/**
 * A Play link that tells the Play Console which button was used (Grow → Acquisition reports, up to "buyers").
 * The referrer has to be one URL-encoded query string: a bare `&` and Play drops everything after it.
 */
const playLink = (medium) =>
  `${PLAY}&amp;referrer=${encodeURIComponent(new URLSearchParams({
    utm_source: "dictatekeyboard.com", utm_medium: medium, utm_campaign: "site",
  }))}`;

/** `{{> header}}` pulls in partials/header.html, `{{play hero}}` is a tagged Play link, `{{price}}` a value from facts.json. */
const template = {
  name: "template",
  transformIndexHtml: {
    order: "pre",
    handler(html) {
      const facts = JSON.parse(readFileSync(resolve(root, "facts.json"), "utf8"));
      return html
        .replace(/\{\{> ([\w-]+)\}\}/g, (_, name) => readFileSync(resolve(root, `partials/${name}.html`), "utf8"))
        .replace(/\{\{play ([\w-]+)\}\}/g, (_, medium) => playLink(medium))
        .replace(/\{\{(\w+)\}\}/g, (_, key) => {
          if (!(key in facts)) throw new Error(`facts.json has no "${key}"`);
          return facts[key];
        });
    },
  },
};

export default defineConfig({
  appType: "mpa",
  plugins: [template],
  build: {
    rollupOptions: {
      input: ["index", "imprint", "privacy", "404"].map((page) => resolve(root, `${page}.html`)),
    },
  },
});
