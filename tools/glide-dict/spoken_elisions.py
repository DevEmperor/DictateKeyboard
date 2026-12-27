#!/usr/bin/env python3
"""
The French elisions people say and the news does not print (issue #536).

The keyboard decides from `fr_bigrams` whether `jai` may become `j'ai` (ElisionEvidence.kt). That table is
counted from news, and nobody is addressed as "tu" there: `t'as`, `t'es`, `t'inquiète` and `j'irai` are not
in it, so they were neither offered nor restored. This counts them in film subtitles and writes the ones the
news has no answer for:

    python3 spoken_elisions.py <fr.txt.gz>          # writes app/src/main/assets/ime/dict/fr_elisions.txt

    elision <tab> sightings <tab> sightings without the apostrophe <tab> sightings of the half behind it

The third number counts the news as well: `Ten` is a name there, whatever the subtitles say. All of it in
the keyboard's fold (no accents, lowercase), most frequent first.

The text is the monolingual French file of OPUS OpenSubtitles v1 (8.6 MB), the same collection the word list
is counted from: https://object.pouta.csc.fi/OPUS-OpenSubtitles/v1/mono/fr.txt.gz — cite P. Lison &
J. Tiedemann (2016), "OpenSubtitles2016", LREC 2016. Only the counts are shipped, never the text. OPUS's own
frequency lists cannot be used here, because they are split at the apostrophe.

Needs dist/fr.json and dist/fr_bigrams_150k.txt. Run it again when either changes: it leaves out what the
news table answers.
"""
import collections, gzip, json, os, re, sys

from generate import fold_accents

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../../app/src/main/assets/ime/dict/fr_elisions.txt")

# The same prefixes and initials as LatinLanguageProvider.frenchElisionSplits.
PREFIXES = ("lorsqu", "puisqu", "jusqu", "quelqu", "presqu", "qu", "j", "c", "d", "l", "m", "n", "s", "t")
INITIALS = "aeiouyh"

NEWS_ANSWERS = 16   # sightings of the two spellings from which a news table that has the elision is asked instead
MIN_SEEN = 5        # sightings that make an elision more than a slip of one subtitle
# Where the letters are a word of the list, the elision takes a place in the strip on every use of it. So it
# has to be common, and no rarer than the word: `t'es` beside `tes` and `t'as` beside `tas`, not `t'est`
# beside `test` or `l'ait` beside `lait`.
MIN_SEEN_BESIDE_WORD = 20

TOKEN = re.compile(r"[^\W\d_]+(?:'[^\W\d_]+)*")


def fold(word: str) -> str:
    return fold_accents(word).replace("’", "'")


def count(path: str):
    """How often each word was written, and each elision with a space or a hyphen in place of its apostrophe."""
    words, apart = collections.Counter(), collections.Counter()
    with gzip.open(path, "rt", encoding="utf-8", errors="replace") as lines:
        for line in lines:
            # The collection sometimes has a space behind the apostrophe.
            line = line.replace("’", "'").replace("' ", "'")
            before, end = "", 0
            for match in TOKEN.finditer(line):
                word = fold(match.group())
                words[word] += 1
                if before in PREFIXES and re.fullmatch(r"[\s-]+", line[end:match.start()]):
                    apart[before + "'" + word] += 1
                before, end = word, match.end()
    return words, apart


def news(path: str) -> collections.Counter:
    words = collections.Counter()
    with open(path, encoding="utf-8") as lines:
        for line in lines:
            ngram, _, n = line.rstrip("\n").partition("\t")
            for word in ngram.split(" "):
                words[fold(word)] += int(n)
    return words


def main() -> None:
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    with open(os.path.join(HERE, "dist/fr.json"), encoding="utf-8") as f:
        listed = {fold(word) for word in json.load(f)}
    printed = news(os.path.join(HERE, "dist/fr_bigrams_150k.txt"))
    said, apart = count(sys.argv[1])
    halves = collections.Counter()
    for word, n in said.items():
        halves[word.rsplit("'", 1)[-1]] += n

    rows = []
    for elision, n in said.items():
        prefix, _, half = elision.partition("'")
        if prefix not in PREFIXES or "'" in half or half[:1] not in INITIALS or half not in listed:
            continue
        bare = prefix + half
        if printed[elision] and printed[elision] + printed[bare] >= NEWS_ANSWERS:
            continue
        if n < MIN_SEEN or (bare in listed and (n < MIN_SEEN_BESIDE_WORD or n < said[bare])):
            continue
        # `y a-t-il` is not an elision, although a hundred subtitles write `t'il`.
        if apart[elision] > n:
            continue
        rows.append((elision, n, said[bare] + printed[bare], halves[half]))
    rows.sort(key=lambda row: (-row[1], row[0]))
    with open(OUT, "w", encoding="utf-8") as f:
        for row in rows:
            f.write("\t".join(map(str, row)) + "\n")
    print(f"{len(rows)} elisions, {os.path.getsize(OUT)} bytes")


if __name__ == "__main__":
    main()
