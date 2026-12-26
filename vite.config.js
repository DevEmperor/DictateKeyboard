import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { defineConfig } from "vite";
import { languages, localize, variants } from "./languages.js";

const root = import.meta.dirname;
const PLAY = "https://play.google.com/store/apps/details?id=net.devemperor.dictate";
const pages = ["index", "imprint", "privacy", "404"];

/**
 * A Play link that tells the Play Console which button was used (Grow → Acquisition reports, up to "buyers").
 * The referrer has to be one URL-encoded query string: a bare `&` and Play drops everything after it.
 */
const playLink = (medium) =>
  `${PLAY}&amp;referrer=${encodeURIComponent(new URLSearchParams({
    utm_source: "dictatekeyboard.com", utm_medium: medium, utm_campaign: "site",
  }))}`;

/** An icon from icons/ as inline SVG, so that it takes the colour and the size of the text beside it. */
const icon = (name) =>
  readFileSync(resolve(root, `icons/${name}.svg`), "utf8").trim()
    .replace(/<title>.*?<\/title>/, "")
    .replace(/<svg[^>]*?viewBox="([^"]+)"[^>]*>/, '<svg class="i" viewBox="$1" fill="currentColor" aria-hidden="true">');

/** `{{> header}}` pulls in partials/header.html, `{{icon mic}}` an icon, and `{{play hero}}` is a tagged Play link. */
const parts = {
  name: "parts",
  transformIndexHtml: {
    order: "pre",
    handler: (html) => html
      .replace(/\{\{> ([\w-]+)\}\}/g, (_, name) => readFileSync(resolve(root, `partials/${name}.html`), "utf8"))
      .replace(/\{\{icon ([\w-]+)\}\}/g, (_, name) => icon(name))
      .replace(/\{\{play ([\w-]+)\}\}/g, (_, medium) => playLink(medium)),
  },
};

/** The address of a page as visitors see it: "/", "/privacy". */
const visible = (file) => `/${file.replace(/^\//, "").replace(/(index)?(\.html)?$/, "")}`;

/** Every page in every language: English at the root, the others in a folder each (/de/, /de/privacy). See languages.js. */
const translated = {
  name: "translated",
  enforce: "post",
  configureServer(server) {
    server.middlewares.use((request, _, next) => {
      const [, code, rest] = request.url.match(/^\/([a-z]{2}(?:-[A-Z]{2})?)(\/.*)$/) ?? [];
      if (code in languages || code in variants) request.url = rest;
      next();
    });
  },
  transformIndexHtml: {
    order: "post",
    handler(html, { server, path, originalUrl = "/" }) {
      if (!server) return html;
      const code = originalUrl.match(/^\/([a-z]{2}(?:-[A-Z]{2})?)\//)?.[1];
      return localize(html, code in languages || code in variants ? code : "en", visible(path), { draft: true });
    },
  },
  generateBundle: {
    order: "post",
    handler(_, bundle) {
      for (const asset of Object.values(bundle).filter(({ fileName }) => fileName.endsWith(".html"))) {
        const html = asset.source.toString();
        for (const code of Object.keys(languages)) {
          const source = localize(html, code, visible(asset.fileName));
          if (code === "en") asset.source = source;
          else this.emitFile({ type: "asset", fileName: `${code}/${asset.fileName}`, source });
        }
      }
      const changed = JSON.parse(readFileSync(resolve(root, "facts.json"), "utf8")).checked;
      const places = ["/", "/privacy", "/imprint"].flatMap((page) => Object.keys(languages).map((code) => `${code === "en" ? "" : `/${code}`}${page}`));
      this.emitFile({
        type: "asset", fileName: "sitemap.xml",
        source: `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n${
          places.map((place) => `  <url><loc>https://dictatekeyboard.com${place}</loc><lastmod>${changed}</lastmod></url>`).join("\n")}\n</urlset>\n`,
      });
    },
  },
};

export default defineConfig({
  appType: "mpa",
  plugins: [parts, translated],
  build: { rollupOptions: { input: pages.map((page) => resolve(root, `${page}.html`)) } },
});
