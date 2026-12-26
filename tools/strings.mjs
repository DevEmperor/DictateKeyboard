// `npm run strings` compares the marked texts of the pages and the pictures with the translations in languages/:
// what is missing, what nobody uses any more, and what would break a page (another set of links or placeholders).
// With --list it prints the English texts as JSON, which is what a new language starts from.
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { languages, marked } from "../languages.js";

const read = (path) => readFileSync(new URL(`../${path}`, import.meta.url), "utf8");
const sources = ["index.html", "404.html", "privacy.html", "imprint.html", ...readdirSync(new URL("../partials", import.meta.url)).map((file) => `partials/${file}`), "tools/store.html", "tools/og.html"];
const texts = new Map(sources.flatMap((source) => marked(read(source))));
if (process.argv.includes("--list")) {
  console.log(JSON.stringify(Object.fromEntries(texts), null, 1));
  process.exit();
}
// A price may be the local one and lines may break elsewhere, everything else has to come back exactly.
const parts = (text) => [...text.matchAll(/<(?!br>)[^>]+>|\{+\w[^}]*\}+/g)].map(([part]) => part.replace(/price(US|DE)/, "price")).sort().join(" ");
let problems = 0;
const say = (...words) => { problems += 1; console.log(...words); };
for (const [code, { base }] of Object.entries(languages).filter(([code]) => code !== "en")) {
  const path = `languages/${code}.json`;
  if (!existsSync(new URL(`../${path}`, import.meta.url))) { say(code, "has no file"); continue; }
  const strings = JSON.parse(read(path));
  for (const [key, english] of texts) {
    if (!(key in strings)) { if (!base) say(code, "lacks", key); }
    else if (parts(english) !== parts(strings[key])) say(code, "differs in links or placeholders:", strings[key]);
    else if (!english.includes("<") && strings[key].includes('"')) say(code, "has a straight quote, which ends an attribute:", strings[key]);
  }
  for (const key of Object.keys(strings)) if (!texts.has(key)) say(code, "no longer needs", key);
}
console.log(problems ? `${problems} problems` : `${texts.size} texts in ${Object.keys(languages).length} languages`);
process.exitCode = problems ? 1 : 0;
