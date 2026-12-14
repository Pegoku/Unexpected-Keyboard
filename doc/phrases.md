# Phrase predictions

The keyboard uses the existing downloaded word pair files together with
three small phrase tables bundled in the APK. US and UK English share a
table built from their common vocabulary. Catalan and Spanish each have
their own. The tables load when the corresponding word pair file loads.
Existing installations with these files need no new dictionary download.

Each UTF-8 line starts with two or three lowercase context words, followed
by up to three tab-separated predictions. Each prediction contains a word
and its cost in quarter bits. Rows are sorted by UTF-8 bytes for binary
search. The keyboard gives one bit of extra weight per additional context
word and keeps the best score for each candidate. Word pairs still work
when no longer phrase matches.

In multilingual mode, up to 12 completed words in the current sentence
contribute to language selection. A word can support multiple dictionaries
if its frequency in each is within a factor of eight of the highest one.
Unknown words and single letters have no effect. Every vote behind the
leader costs two bits, capped at five. Commas break phrase matches while
preserving language preference. Sentence endings clear both. The keyboard
keeps this history in memory and reconstructs it from the available text
when the cursor moves.

## Rebuilding and measuring

Use Python 3 with NumPy and a built copy of
[the dictionary repository](https://github.com/Pegoku/Unexpected-Keyboard-dictionaries)
with its word lists and OpenSubtitles v2024 corpus files. Run from the
keyboard repository root.

```sh
for lang in ca es en; do
  python3 scripts/gen_phrases.py ../unexpected-keyboard-dictionaries "$lang"
done
```

The generator trains on the first 1,250,000 subtitle lines per language and
reports the fraction of known next words appearing in the first three
suggestions on the next 100,000 lines. It compares models trained on the same
sample, without multilingual ranking. The downloadable word pairs are trained
on a larger corpus, so these numbers measure the effect of longer context
in the generator, not the accuracy of the installed keyboard.

| Language | Pairs | Up to three words | Up to four words |
| --- | ---: | ---: | ---: |
| Catalan | 26.27% | 29.68% | 30.05% |
| Spanish | 25.77% | 29.40% | 29.78% |
| English | 26.98% | 31.72% | 32.12% |

The counts come from [OpenSubtitles](https://www.opensubtitles.org/) via
[OPUS](https://opus.nlpl.eu/OpenSubtitles/corpus/version/OpenSubtitles).
See P. Lison and J. Tiedemann, “OpenSubtitles2016: Extracting Large Parallel
Corpora from Movie and TV Subtitles”, LREC 2016, and J. Tiedemann,
“Parallel Data, Tools and Interfaces in OPUS”, LREC 2012.

## Spanish accent choices

The downloadable model keeps up to 400 followers per word. This can drop
both spellings of a less common pair such as “el envío” and “el envió”.
The separate `assets/es.accents` table uses the previous word and a complete
unaccented spelling as its lookup key. Its value is a candidate and a cost
that already includes the accent penalty. These rows do not predict the
next word or change suggestions for partially typed prefixes.

Rebuild from the same word list, bigrams and corpora used by the
[Spanish dictionary](https://github.com/Pegoku/Unexpected-Keyboard-dictionaries)
with Python and NumPy installed.

```sh
python3 scripts/gen_spanish_accents.py ../unexpected-keyboard-dictionaries
```

The generator groups lowercase words of at least three letters that differ
only in acute accents. It counts them after common Spanish context words,
weighting subtitles and Tatoeba three times as heavily as Wikipedia. It
requires at least 30 weighted occurrences and a 90% majority. For a missing
or misranked winner it keeps the original score or gives it a quarter-bit
lead over the strongest competing spelling, whichever costs less.

The table is distributed under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
It uses the dictionary's vocabulary, Spanish Wikipedia (2023-11-01),
OpenSubtitles v2024 as credited above and Tatoeba contributors via OPUS
(2023-04-12, CC BY 2.0 FR). See the
[dictionary source credits](https://github.com/Pegoku/Unexpected-Keyboard-dictionaries#sources-and-licenses).
