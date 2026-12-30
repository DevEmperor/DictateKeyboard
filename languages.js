// The languages of the site, and what turns a page into one of them.
//
// The pages are written in English with every text marked: [[Get the app]], or [[Google Play|a note for the translator]].
// languages/<code>.json holds the translations under the English text. A text that is missing there stops the build, so
// that whoever changes the English one is reminded of all the others. `npm run strings` lists what is missing or unused.
import { createHash } from "node:crypto";
import { existsSync, readFileSync } from "node:fs";
import { resolve } from "node:path";

const root = import.meta.dirname;
const site = "https://dictatekeyboard.com";

/** `tag` goes into the page and formats its numbers, `country` is the one whose Google Play price is shown.
 *  Russian shows the American one, because Google Play sells nothing in Russia.
 *  `search`: what search engines are told the page is for (hreflang), where that is not just the tag. Google knows languages
 *  and countries but no regions like 419, so Latin America is a list of its countries; `pt` alone means everyone else.
 *  `base`: the same language as spoken elsewhere. Its file holds only the texts that differ, and its clips are those of the base. */
export const languages = {
  en: { name: "English", tag: "en", country: "US" },
  de: { name: "Deutsch", tag: "de", country: "DE" },
  es: { name: "Español (España)", tag: "es", country: "ES" },
  "es-419": { name: "Español (Latinoamérica)", tag: "es-419", country: "MX", base: "es",
    search: ["MX", "US", "AR", "CO", "PE", "VE", "CL", "EC", "GT", "CU", "BO", "DO", "HN", "PY", "SV", "NI", "CR", "PA", "UY", "PR"].map((place) => `es-${place}`) },
  fr: { name: "Français (France)", tag: "fr", country: "FR", megabyte: "Mo" },
  "fr-CA": { name: "Français (Canada)", tag: "fr-CA", country: "CA", megabyte: "Mo", base: "fr" },
  it: { name: "Italiano", tag: "it", country: "IT" },
  pt: { name: "Português (Brasil)", tag: "pt-BR", country: "BR", search: ["pt-BR", "pt"] },
  "pt-PT": { name: "Português (Portugal)", tag: "pt-PT", country: "PT", base: "pt", search: ["pt-PT", "pt-AO", "pt-MZ"] },
  pl: { name: "Polski", tag: "pl", country: "PL" },
  tr: { name: "Türkçe", tag: "tr", country: "TR" },
  ru: { name: "Русский", tag: "ru", country: "US", megabyte: "МБ" },
  id: { name: "Indonesia", tag: "id", country: "ID" },
  hi: { name: "हिन्दी", tag: "hi", country: "IN" },
  ja: { name: "日本語", tag: "ja", country: "JP" },
  ko: { name: "한국어", tag: "ko", country: "KR" },
};

const json = (path) => (existsSync(resolve(root, path)) ? JSON.parse(readFileSync(resolve(root, path), "utf8")) : {});

/** The start of a file's hash. Cloudflare and browsers keep /media/ for a week, so a clip that was recorded anew under its
 *  old name needs a new address to be seen at once. */
const fingerprints = new Map();
const fingerprint = (media) => {
  if (!fingerprints.has(media)) fingerprints.set(media, createHash("sha256").update(readFileSync(resolve(root, `public${media}`))).digest("hex").slice(0, 8));
  return fingerprints.get(media);
};

/** Every marked text of a page: [the text as it is marked, the English one]. */
export const marked = (html) => [...html.matchAll(/\[\[(.+?)\]\]/gs)].map(([, key]) => [key, key.split("|")[0]]);

/** The address of a page ("/", "/privacy") in a language: "/", "/de/", "/pt-pt/privacy". */
export const address = (code, page) => `${code === "en" ? "" : `/${code.toLowerCase()}`}${page}`;

/** The language an address is in, and the address without it. */
export const read = (url) => {
  const [, folder, rest] = url.match(/^\/([a-z]{2}(?:-[a-z0-9]+)?)(\/.*)$/) ?? [];
  const code = Object.keys(languages).find((code) => code.toLowerCase() === folder);
  return code ? { code, page: rest } : { code: "en", page: url };
};

export function localize(html, code, page, { draft = false } = {}) {
  const { name, tag, country, megabyte = "MB", base = code } = languages[code];
  const facts = json("facts.json");
  const strings = { ...json(`languages/${base}.json`), ...json(`languages/${code}.json`) };
  // When the two messages of the race are sent, in seconds of its clips; without clips of its own a language shows the English ones.
  const raceStart = 0.6;
  const [typedUntil, spokenUntil] = facts.race[base] ?? facts.race.en;
  const missing = [];
  const translate = (key) => {
    if (code === "en") return key.split("|")[0];
    if (!(key in strings)) missing.push(key);
    return strings[key] ?? key.split("|")[0];
  };
  const money = ([amount, currency]) =>
    new Intl.NumberFormat(tag, { style: "currency", currency, minimumFractionDigits: amount % 1 ? 2 : 0 }).format(amount);
  const values = {
    ...facts,
    raceStart, typedUntil, spokenUntil,
    typedSeconds: Math.round(typedUntil - raceStart),
    spokenSeconds: Math.round(spokenUntil - raceStart),
    lang: tag,
    home: address(code, "/"),
    url: site + address(code, page),
    price: money(facts.prices[country]),
    priceUS: money(facts.prices.US),
    priceDE: money(facts.prices.DE),
    amount: facts.prices[country][0],
    currency: facts.prices[country][1],
    rating: new Intl.NumberFormat(tag, { minimumFractionDigits: 1 }).format(facts.rating),
    installs: `${new Intl.NumberFormat(tag).format(parseInt(facts.installs.replace(/\D/g, ""), 10))}+`,
    tryLang: code === "en" ? "es" : "en",
    languageName: name,
    languageCode: base.toUpperCase(),
    languages: Object.entries(languages).map(([other, { name: label, tag: lang }]) =>
      `<li><a href="${address(other, page)}" lang="${lang}" hreflang="${lang}"${other === code ? ' aria-current="true"' : ""}>${label}</a></li>`).join(""),
  };
  const alternates = [
    `<link rel="canonical" href="${values.url}">`,
    ...Object.entries(languages).flatMap(([other, { tag: lang, search = [lang] }]) =>
      search.map((audience) => `<link rel="alternate" hreflang="${audience}" href="${site}${address(other, page)}">`)),
    `<link rel="alternate" hreflang="x-default" href="${site}${page}">`,
  ].join("\n    ");

  const result = html
    .replace("<!-- alternates -->", alternates)
    .replace(/\{\{if translated\}\}(.*?)\{\{end\}\}/gs, code === "en" ? "" : "$1")
    .replace(/\[\[(.+?)\]\]/gs, (_, key) => translate(key))
    .replace(/\{\{seconds (\w+)\}\}/g, (_, key) => translate("{n} s").replace("{n}", values[key] ?? key))
    .replace(/\{\{megabytes (\d+)\}\}/g, (_, n) => `${n} ${megabyte}`)
    .replace(/\{\{minutes (\d+)\}\}/g, (_, n) => translate("{time} a day")
      .replace("{time}", new Intl.NumberFormat(tag, { style: "unit", unit: "minute", unitDisplay: "long" }).format(n)))
    .replace(/\{\{usd ([\d.]+)\}\}/g, (_, amount) => money([+amount, "USD"]))
    .replace(/\{\{(\w+)\}\}/g, (_, key) => {
      if (!(key in values)) throw new Error(`facts.json has no "${key}"`);
      return values[key];
    })
    // A picture or a clip that exists in the language of the page takes the place of the English one.
    .replace(/\/media\/([\w./-]+)/g, (path, file) => {
      const own = [code, base].find((folder) => existsSync(resolve(root, `public/media/${folder}/${file}`)));
      const media = own ? `/media/${own}/${file}` : path;
      return draft ? media : `${media}?v=${fingerprint(media)}`;
    });
  if (missing.length && !draft) throw new Error(`languages/${code}.json lacks ${missing.length} texts, the first one: ${missing[0]}`);
  return result;
}
