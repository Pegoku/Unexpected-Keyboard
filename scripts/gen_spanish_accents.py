#!/usr/bin/env python3
"""Learn Spanish accent choices from the built dictionary repo's corpora."""
import argparse
from collections import Counter, defaultdict
from multiprocessing import Pool
from pathlib import Path
import gzip
import re
import sys

from gen_bigrams import read_chunks, read_wordlist

ACCENTS = str.maketrans("áéíóú", "aeiou")
# Keep punctuation as tokens so pairs never cross sentence boundaries.
TOKEN = re.compile(r"[^\W\d_]+|[^\s\w]|[\d_]+")


def init_worker(contexts, variants):
    global CONTEXTS, VARIANTS
    CONTEXTS, VARIANTS = contexts, variants


def count(lines):
    pairs = Counter()
    for line in lines:
        words = TOKEN.findall(line.lower())
        for prev, word in zip(words, words[1:]):
            if prev in CONTEXTS and word in VARIANTS:
                pairs[prev, word] += 1
    return pairs


def spellings(root):
    words = read_wordlist(root / 'wordlists/main_es.combined')
    groups = defaultdict(list)
    for word in words:
        if word.islower() and word.isalpha():
            groups[word.translate(ACCENTS)].append(word)
    return {k: v for k, v in groups.items() if len(v) > 1 and len(k) >= 3}


def train(root, jobs, groups):
    variants = {w for group in groups.values() for w in group}
    contexts = set("""
        el la los las un una unos unas del al mi mis tu tus su sus nuestro
        nuestra nuestros nuestras este esta estos estas ese esa esos esas
        aquel aquella cada otro otra todo toda mucho mucha ningún ninguna
        primer primera último última mismo misma yo tú él ella usted me te se
        nos les le lo ya también nunca siempre ayer hoy después luego cuando
        quien quién que qué como cómo donde dónde por para de a en con sin y o
        si sí no más muy haber he ha han hemos había es fue está estoy tengo
        tiene hay quiero puede puedo voy va ser hacer
    """.split())
    pairs = Counter()
    with Pool(jobs, initializer=init_worker, initargs=(contexts, variants)) as pool:
        for name, weight in [('wiki-es.txt', 1), ('subs-es.txt.gz', 3),
                             ('tatoeba-es.txt.gz', 3)]:
            path = root / 'work/corpus' / name
            for chunk in pool.imap_unordered(count, read_chunks(str(path), 5000)):
                for pair, n in chunk.items():
                    pairs[pair] += n * weight
            print(name, len(pairs), flush=True)
    return pairs


def generate(root, groups, pairs, output):
    # Read the same gzip file the keyboard downloads, using its companion reader.
    sys.path.insert(0, str(root / 'scripts'))
    from query_bigrams import Bigrams
    with gzip.open(root / 'v1/es.bigrams') as f:
        bg = Bigrams(f.read())
    rows = []
    for prev in sorted({p for p, w in pairs}):
        context = bg.find(prev)
        if context < 0:
            continue
        listed = dict(bg.context_entries(context))
        for key, forms in groups.items():
            total = sum(pairs[prev, w] for w in forms)
            if total < 30:
                continue
            best = max(forms, key=lambda w: pairs[prev, w])
            if pairs[prev, best] * 10 < total * 9:
                continue
            # The normal ranker charges two bits for adding an accent.
            # Only repair missing or misranked forms, with the smallest
            # advantage over the competing spelling (one quarter bit).
            scores = {}
            for word in forms:
                i = bg.find(word)
                if i < 0:
                    raise ValueError(f'Word list and bigrams disagree on {word}')
                cost = listed.get(i, bg.unigram[i] + bg.backoff)
                scores[word] = cost + (0 if word == key else 8)
            rival = min(score for w, score in scores.items() if w != best)
            if scores[best] < rival and (best == key or bg.find(best) in listed):
                continue
            rows.append(f'{prev} {key}\t{best} {min(scores[best], rival - 1)}\n')
    output.write_text(''.join(sorted(rows)), encoding='utf-8')
    print(len(rows), 'accent choices')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path)
    parser.add_argument('-j', type=int, default=6)
    parser.add_argument('--output', type=Path, default=Path('assets/es.accents'))
    args = parser.parse_args()
    groups = spellings(args.root)
    generate(args.root, groups, train(args.root, args.j, groups), args.output)
