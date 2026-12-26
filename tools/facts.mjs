// Reads price, rating, installs and stars from Google Play and GitHub and writes them to facts.json.
// `npm run facts`, then look at the diff: the page states these numbers as facts.
// Google Play shows a different rating in every country, but one number of ratings for all of them. The page states the
// German one, which is what Jannis sees in his own store.
// groqHour and openaiHour, the list prices behind the cost slider, are kept by hand.
import { readFileSync, writeFileSync } from "node:fs";
import { languages } from "../languages.js";

const file = new URL("../facts.json", import.meta.url);
const facts = JSON.parse(readFileSync(file, "utf8"));
const listing = async (country) => {
  const url = `https://play.google.com/store/apps/details?id=net.devemperor.dictate&hl=en&gl=${country}`;
  const html = await (await fetch(url, { headers: { "User-Agent": "Mozilla/5.0" } })).text();
  const data = JSON.parse(html.match(/<script type="application\/ld\+json"[^>]*>(.*?)<\/script>/s)[1]);
  const { price, priceCurrency } = data.offers[0];
  return {
    price: [Number(price), priceCurrency],
    rating: Number(data.aggregateRating?.ratingValue),
    ratings: data.aggregateRating?.ratingCount,
    installs: html.match(/\b\d[\d,]*\+(?="|<)/g)?.find((text) => text.includes(",")),
  };
};

const countries = Object.values(languages).map(({ country }) => country);
const [listings, repo] = await Promise.all([
  Promise.all(countries.map(async (country) => [country, await listing(country)])).then(Object.fromEntries),
  fetch("https://api.github.com/repos/DevEmperor/DictateKeyboard").then((response) => response.json()),
]);
const { US: us, DE: de } = listings;
const next = {
  ...facts,
  checked: new Date().toISOString().slice(0, 10),
  rating: de.rating.toFixed(1),
  ratings: String(us.ratings),
  installs: us.installs ?? facts.installs,
  stars: String(repo.stargazers_count),
  prices: Object.fromEntries(countries.map((country) => [country, listings[country].price])),
};
const written = (value) => JSON.stringify(value, null, 2).replace(/\[\s+([\d.]+),\s+("\w+"|[\d.]+)\s+\]/g, "[$1, $2]");
writeFileSync(file, `${written(next)}\n`);
for (const key of Object.keys(next)) if (written(next[key]) !== written(facts[key])) console.log(`${key}: ${written(facts[key])} → ${written(next[key])}`);
