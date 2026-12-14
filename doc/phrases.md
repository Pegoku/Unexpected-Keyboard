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
