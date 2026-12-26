# Dictate Keyboard website

The site behind [dictatekeyboard.com](https://dictatekeyboard.com). The Android app lives on the
[`main`](https://github.com/DevEmperor/DictateKeyboard) branch; the two share no history and are never merged.

Plain HTML, one stylesheet, one script. Vite bundles them and fills in the few shared parts.

```bash
npm install
npm run dev       # local preview
npm run build     # → dist/
npm run qa        # browser tests; CHROME=/usr/bin/chromium also runs the ones that need the clips to play
npm run strings   # what is missing in the translations, or no longer needed
```

## What is where

| Path | What it is |
|---|---|
| `index.html`, `imprint.html`, `privacy.html`, `404.html` | the pages |
| `partials/` | head, header and footer, pulled in with `{{> name}}` |
| `languages.js`, `languages/` | the languages of the site and their texts, see below |
| `facts.json` | prices, rating, installs, stars, when the messages of the race are sent and the prices behind the cost slider. `npm run facts` refreshes what Google Play and GitHub publish. The badges in the README of the app read this file from `website-dev` |
| `icons/` | pictograms, written `{{icon name}}` and put into the page as SVG. From [Material Symbols](https://fonts.google.com/icons) (Apache 2.0) and [Simple Icons](https://simpleicons.org) (CC0); `p-*` are the provider logos the app uses |
| `src/` | stylesheet, script and the fonts ([Familjen Grotesk](https://github.com/Familjen/Familjen-Grotesk), and [Golos Text](https://github.com/googlefonts/golos-text) for Cyrillic, both OFL) |
| `public/media/` | clips, screenshots and the keys rendered in Blender (`hero-*`, `end-*`, `k-*`). `npm run og` renders the preview image, `npm run readme -- <folder>` the pictures in the README of the app (`tools/readme.html`), `npm run store -- <folder> <screens> [locale]` the graphics of the Google Play listing (`tools/store.html`) |
| `public/_headers` | security headers and caching on Cloudflare Pages |

Play links are written `{{play hero}}`. The word ends up in the Play Console as the campaign medium, so
every button can be told apart there.

The look has one rule: whatever can be pressed is a key. It has an edge below, rises under the pointer and goes
down when pressed (`.key` in the stylesheet).

The clips are real recordings of Dictate Keyboard, cut and never sped up. "Typed" is entered at 36.2 words a
minute, the mean of [Palin et al., MobileHCI 2019](https://userinterfaces.aalto.fi/typing37k/). "Spoken" is a synthetic
voice at about 150 words a minute, an ordinary speaking pace, played into the phone's microphone input.

## Languages

The pages are written in English, with every text in double brackets: `[[Get the app]]`, or `[[Text|a note]]` where the
translator needs a hint. `languages/<code>.json` holds the translations under that English text. The build makes a page
for every language, English at `/` and the others at `/de/`, `/ja/` and so on, and it stops when a text is missing, so
a change to an English text always means a change to all the files. A picture or clip in `public/media/<code>/` replaces
the one of the same name in `public/media/`.

The start page sends visitors to the first language of their browser that exists (`public/language.js`). Whoever picks
a language in the header or the footer keeps it.

Spanish, French and Portuguese exist twice, for Spain and Latin America, France and Canada, Brazil and Portugal, as in the
Google Play listing. The second one is a line with a `base` in `languages.js`; its file holds only the texts that differ,
and whatever is missing there comes from the base. A changed English text therefore needs a look at these files, too.

A new language needs a line in `languages.js`, its file (`npm run strings -- --list` prints the English texts) and the
price of its country (`npm run facts`).

## Deployment

Cloudflare Pages builds both branches (`npm run build`, output `dist`):

- `website-dev` is the private preview.
- `website` is dictatekeyboard.com. Publishing is a fast-forward: `git push origin website-dev:website`

## Credits

Dictate Keyboard is made by [Jannis Zahn](https://github.com/DevEmperor). Alexander Immler built the first
version of this site.
