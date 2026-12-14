#!/usr/bin/env python3
"""Build compact three- and four-word predictions from OPUS subtitles.

Run with the path to the built unexpected-keyboard-dictionaries repository.
The next 100,000 lines after training are reserved for a top-three benchmark.
"""
import argparse
from collections import Counter, defaultdict
import gzip
from itertools import islice
from pathlib import Path
import re

from gen_bigrams import WORD_RE, BREAK_RE, COST_UNIT, cost_of_prob, read_wordlist

# Pack word IDs into integer keys to keep training memory bounded.
BITS = 20
MASK = (1 << BITS) - 1
TRAIN = 1_250_000
TEST = 100_000
LIMIT = {2: 8000, 3: 4000}


def phrases(lines, vocab):
    for line in lines:
        line = re.sub(r"\[.*?\]|<.*?>", ".", line.replace("’", "'"))
        for part in BREAK_RE.split(line):
            ids = [vocab.get(w.lower(), 0) for w in WORD_RE.findall(part)]
            if len(ids) >= 2:
                yield ids


def windows(sequences):
    for ids in sequences:
        history = 0
        for word in ids:
            if history and word:
                yield history, word
            history = ((history << BITS | word) & ((1 << (3 * BITS)) - 1)
                       if word else 0)


def train(sequences):
    counts = [Counter() for _ in range(4)]
    for history, word in windows(sequences):
        for size in (1, 2, 3):
            if history >> (BITS * (size - 1)) == 0:
                break
            context = history & ((1 << (BITS * size)) - 1)
            counts[size][context << BITS | word] += 1
    models = [{} for _ in counts]
    for size in (1, 2, 3):
        totals = Counter()
        for key, n in counts[size].items():
            totals[key >> BITS] += n
        top = set(k for k, n in totals.most_common(LIMIT.get(size)) if n >= 20)
        followers = defaultdict(list)
        for key, n in counts[size].items():
            if key >> BITS in top and n >= (5 if size > 1 else 2):
                followers[key >> BITS].append((n, key & MASK))
        counts[size].clear()
        for ctx, entries in followers.items():
            # Discount short samples to avoid displacing strong shorter matches.
            models[size][ctx] = [(w, cost_of_prob(n / (totals[ctx] + 20)))
                                 for n, w in sorted(entries, reverse=True)[:3]]
    return models


def evaluate(models, sequences):
    hits = [0, 0, 0]
    total = 0
    for history, target in windows(sequences):
        total += 1
        scores = {}
        for size in (1, 2, 3):
            ctx = history & ((1 << (BITS * size)) - 1)
            for w, cost in models[size].get(ctx, ()):
                cost = max(0, cost - (size - 1) * COST_UNIT)
                scores[w] = min(scores.get(w, 255), cost)
            if target in sorted(scores, key=scores.get)[:3]:
                hits[size - 1] += 1
    print(total, "targets, top three accuracy (2/3/4 words):",
          *(f"{h / total:.2%}" for h in hits))


def generate(root, lang, output):
    names = ['en_US', 'en_GB'] if lang == 'en' else [lang]
    lists = [read_wordlist(root / f'wordlists/main_{name}.combined') for name in names]
    # Share the English model and keep only words available in both variants.
    vocabulary = set.intersection(*map(set, lists))
    # The Catalan word list omits single-letter function words.
    if lang == "ca":
        vocabulary.update(["a", "i", "o"])
    words = [""] + sorted(vocabulary)
    assert len(words) <= MASK
    vocab = {w.lower(): i for i, w in enumerate(words)}
    with gzip.open(root / f'work/corpus/subs-{lang}.txt.gz', 'rt') as f:
        models = train(phrases(islice(f, TRAIN), vocab))
        evaluate(models, phrases(islice(f, TEST), vocab))
    rows = []
    for size in (2, 3):
        for ctx, entries in models[size].items():
            prefix = ' '.join(words[ctx >> (i * BITS) & MASK].lower()
                              for i in reversed(range(size)))
            rows.append('\t'.join([prefix] + [f'{words[w]} {cost}' for w, cost in entries]))
    output.write_text(''.join(row + '\n' for row in sorted(rows)), encoding='utf-8')
    print(lang, len(rows), 'contexts')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path)
    parser.add_argument('language', choices=['ca', 'es', 'en'])
    args = parser.parse_args()
    generate(args.root, args.language, Path(f'assets/{args.language}.phrases'))
