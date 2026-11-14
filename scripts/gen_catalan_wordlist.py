#!/usr/bin/env python3
"""Generate an improved Catalan word list in the AOSP ".combined" format, to
be compiled with cdict-tool:

  CDICT_LINEAR_FREQ=1 cdict-tool build --subst-file=substitutions.json \
    -o ca.dict main:main_ca.combined

CDICT_LINEAR_FREQ requires cdict-tool to be patched with
'cdict-linear-freq.patch'. Without it, cdict-tool splits the words into 16
frequency levels of equal size, putting the ~7000 most frequent words at the
same level, which makes the frequencies computed here useless.

Sources:
- Word frequencies from the 'wordfreq' Python package ("large" Catalan list,
  built from Wikipedia, subtitles, news, web crawls and social media). Unlike
  the OpenSubtitles-only list from aosp-dictionaries, it covers written
  Catalan, handles "l·l" correctly and gives real (log-scale) frequencies.
- Softcatalà's Hunspell dictionaries (central and Valencian) to drop
  misspellings, foreign words and noise, and to recover the capitalization of
  proper nouns (Barcelona, Girona, Barça...).
- Optionally, the previous aosp-dictionaries word list, to keep valid words
  that wordfreq doesn't know about.

Usage:
  gen_catalan_wordlist.py HUNSPELL_DIR [OLD_main_ca.combined] > main_ca.combined

HUNSPELL_DIR must contain 'catalan.{dic,aff}' and 'catalan-valencia.{dic,aff}'
(from https://github.com/Softcatala/catalan-dict-tools/releases).
Requires the 'hunspell' command and the 'wordfreq' Python package.
"""

import os
import re
import subprocess
import sys
import time
import unicodedata

import wordfreq

LANG = "ca"

# Frequent words rejected by the spell checker that are still useful to type.
# Enclitic pronouns are separated by a hyphen ("fer-lo", "anar-se'n") and the
# keyboard treats the hyphen as a word separator.
WHITELIST = {
    "lo", "los", "ne", "nos", "vos",
    "ok", "okay", "youtube", "iphone", "instagram", "tiktok", "whatsapp",
    "email", "online", "pdf", "tv", "dvd", "cd", "sms", "wifi", "app",
    "http", "https", "sisplau", "xat",
}

# Words accepted by the spell checker that are unwanted.
BLACKLIST = {"college"}

# Elided articles and prepositions. Words like "l'any" are not stored, the
# keyboard completes the part after the apostrophe.
ELISION_RE = re.compile(r"^[ldsmnt]'", re.IGNORECASE)

# Letters allowed in a word: Catalan letters and the "l·l" middle dot. Words
# with an apostrophe are enclitic forms like "porta'm" or "se'n".
VALID_WORD_RE = re.compile(r"^[a-zàèéíïòóúüç]+(·[a-zàèéíïòóúüç]+)*('[a-z]+)?$")


def hunspell_rejects(words, dic_paths):
    """Return the subset of [words] rejected by every given dictionary."""
    rejected = list(words)
    for dic in dic_paths:
        if not rejected:
            break
        p = subprocess.run(["hunspell", "-d", dic, "-l"],
                           input="\n".join(rejected) + "\n",
                           capture_output=True, text=True, check=True)
        rejected = p.stdout.split()
    return set(rejected)


# cdict stores frequencies on 4 bits: it groups the input frequencies into 16
# clusters. Emitting exactly 16 distinct values makes the clusters predictable
# and gives more precision to frequent words than an even split would. Zipf
# ranges from ~1 (once per 100M words) to ~7.5 ("de", "la").
ZIPF_LEVELS = [1.5, 2.0, 2.4, 2.8, 3.1, 3.4, 3.7, 4.0, 4.3, 4.6, 4.9, 5.2,
               5.5, 5.9, 6.3]


def zipf_to_aosp_freq(zipf):
    level = sum(1 for t in ZIPF_LEVELS if zipf >= t)
    return level * 16 + 8  # AOSP frequencies range from 0 to 255


def misspelled_geminate(w, zipf, candidates):
    """Whether [w] is a misspelling of a more frequent word written with "l·l",
    like "collegi" for "col·legi". The spell checker accepts some of these."""
    i = w.find("ll")
    while i >= 0:
        alt = w[:i] + "l·l" + w[i + 2:]
        if candidates.get(alt, 0) > zipf:
            return True
        i = w.find("ll", i + 1)
    return False


def strip_diacritics(w):
    return "".join(c for c in unicodedata.normalize("NFD", w)
                   if not unicodedata.combining(c)).lower()


def drop_shadowing_misspellings(result):
    """cdict-tool adds an alias without diacritics for every word ("gracies"
    for "gràcies") so that they can be typed without accents. A real word with
    the same spelling shadows the alias. Remove such words when they are 10
    times less frequent than the accented word, as they are then mostly
    misspellings ("esta" for "està"). Very common words like "mes" (and "més")
    are kept."""
    best = {}
    for w, zipf in result.items():
        k = strip_diacritics(w)
        if zipf > best.get(k, (0, None))[0]:
            best[k] = (zipf, w)
    for w, zipf in list(result.items()):
        k = strip_diacritics(w)
        if (w.lower() == k and best[k][1] != w and zipf < 5.0
                and best[k][0] - zipf >= 1.0):
            del result[w]


def read_aosp_wordlist(path):
    words = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            m = re.match(r"^ word=([^,]+),", line)
            if m:
                words.append(m.group(1))
    return words


def main():
    hun_dir = sys.argv[1]
    old_wordlist = sys.argv[2] if len(sys.argv) > 2 else None
    dics = [os.path.join(hun_dir, "catalan"),
            os.path.join(hun_dir, "catalan-valencia")]

    freqs = wordfreq.get_frequency_dict(LANG, wordlist="large")
    candidates = {}  # lowercase word -> zipf
    for w, p in freqs.items():
        w = w.replace("’", "'")
        if len(w) < 2 or ELISION_RE.match(w) or not VALID_WORD_RE.match(w):
            continue
        candidates[w] = max(candidates.get(w, 0),
                            wordfreq.zipf_frequency(w, LANG, wordlist="large"))

    # Valid words from the old list that wordfreq doesn't know get the lowest
    # frequency.
    if old_wordlist:
        for w in read_aosp_wordlist(old_wordlist):
            if len(w) >= 2 and VALID_WORD_RE.match(w) and w not in candidates:
                candidates[w] = 1.0

    lower = list(candidates)
    rej_lower = hunspell_rejects(lower, dics)
    capitalized = [w[0].upper() + w[1:] for w in rej_lower]
    rej_cap = hunspell_rejects(capitalized, dics)
    upper = [w.upper() for w in capitalized if w in rej_cap and len(w) <= 5]
    rej_upper = hunspell_rejects(upper, dics)

    result = {}
    for w, zipf in candidates.items():
        if w in BLACKLIST or misspelled_geminate(w, zipf, candidates):
            continue
        if w not in rej_lower or w in WHITELIST:
            out = w
        elif (cap := w[0].upper() + w[1:]) not in rej_cap:
            out = cap
        elif len(w) <= 5 and w.upper() not in rej_upper:
            out = w.upper()
        else:
            continue
        result[out] = max(result.get(out, 0), zipf)

    drop_shadowing_misspellings(result)
    out = sys.stdout
    out.write("dictionary=main:ca,locale=ca,description=Catalan wordlist from"
              " wordfreq filtered with Softcatalà's spell checker,date=%d,"
              "version=1\n" % int(time.time()))
    # Least frequent words first: when several words share the same alias
    # ("gracies" for "gràcies" and "graciés"), cdict-tool keeps the alias of
    # the word that appears last in the file.
    for w, zipf in sorted(result.items(), key=lambda x: (x[1], x[0])):
        out.write(" word=%s, f=%d\n" % (w, zipf_to_aosp_freq(zipf)))
    print("%d words" % len(result), file=sys.stderr)


if __name__ == "__main__":
    main()
