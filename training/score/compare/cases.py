"""Makes the exact test cases the Kotlin scorer uses, for other lyric syncers to run on.

Usage: python cases.py build <out.json> [--jam training/jam] [--songs songs]

The same audio, lyric lines, noisy line times and ground-truth word times as
SyncBench.kt (JamendoLyrics words and hidden lines) and OffBench.kt (the Pasta
Collection, with its lines' times knocked off). Java's Random is reproduced so
every generated time matches the Kotlin scorer bit for bit.
"""
import json
import math
import os
import re
import subprocess
import sys

from mutagen.id3 import ID3


class JRandom:
    """java.util.Random, including nextGaussian's cached second value."""
    def __init__(self, seed):
        self.seed = (seed ^ 0x5DEECE66D) & ((1 << 48) - 1)
        self.have = False
        self.next_g = 0.0

    def next(self, bits):
        self.seed = (self.seed * 0x5DEECE66D + 0xB) & ((1 << 48) - 1)
        return self.seed >> (48 - bits)

    def next_int(self):
        return self.next(32)

    def next_double(self):
        return ((self.next(26) << 27) + self.next(27)) / float(1 << 53)

    def next_gaussian(self):
        if self.have:
            self.have = False
            return self.next_g
        while True:
            v1 = 2 * self.next_double() - 1
            v2 = 2 * self.next_double() - 1
            s = v1 * v1 + v2 * v2
            if 0 < s < 1:
                break
        m = math.sqrt(-2.0 * math.log(s) / s)
        self.next_g = v2 * m
        self.have = True
        return v1 * m


def jhash(s):
    h = 0
    for c in s:
        h = (31 * h + ord(c)) & 0xFFFFFFFF
    return h - (1 << 32) if h >= (1 << 31) else h


def stamp(ms):
    ms = max(0, int(ms))
    return "[%02d:%02d.%02d]" % (ms // 60000, (ms // 1000) % 60, (ms // 10) % 100)


def words(text):
    """CarbonaraSync.words for English text: split on whitespace."""
    return text.split()


def read_jam(dir):
    songs = []
    mp3dir = os.path.join(dir, "mp3")
    for fn in sorted(os.listdir(mp3dir)):
        if not fn.endswith(".mp3"):
            continue
        name = fn[:-4]
        lines = []
        with open(os.path.join(dir, "lines", name + ".csv"), encoding="utf-8") as f:
            next(f)
            for row in f:
                row = row.rstrip("\r\n")
                if not row:
                    continue
                a, b, text = row.split(",", 2)
                text = text.strip()
                if len(text) >= 2 and text[0] == '"' and text[-1] == '"':
                    text = text[1:-1].replace('""', '"')
                lines.append((int(float(a) * 1000), int(float(b) * 1000), text))
        truth = []
        with open(os.path.join(dir, "words", name + ".csv"), encoding="utf-8") as f:
            next(f)
            for row in f:
                row = row.strip()
                if row:
                    truth.append(int(float(row.split(",", 1)[0]) * 1000))
        songs.append((name, os.path.abspath(os.path.join(mp3dir, fn)), lines, truth))
    return songs


def lrc_of(lines, end_ms):
    return "\n".join(stamp(t) + text for t, text in lines) + "\n" + stamp(end_ms)


def jam_cases(jam_dir):
    words_cases, hidden_cases = [], []
    for name, audio, lines, truth in read_jam(jam_dir):
        # ---- whole lines, with noisy start times (SyncBench.kt) ----
        rnd = JRandom(jhash(name))
        given = []
        n = 0
        tokens = []
        truth_ms = []
        for start, end, text in lines:
            t = int(start - 50 + rnd.next_gaussian() * 100)  # Kotlin toLong()
            given.append((max(0, t), text))
            ws = words(text)
            for k in range(len(ws)):
                if n + k < len(truth):
                    truth_ms.append(truth[n + k])
                    tokens.append(ws[k])
            n += len(ws)
        words_cases.append({
            "song": name, "audio": audio, "lrc": lrc_of(given, lines[-1][1]),
            "tokens": tokens, "truth_ms": truth_ms,
        })

        # ---- every other line hidden in the one before it (SyncBench.kt) ----
        merged = []
        hidden = []
        i = 0
        while i < len(lines):
            a = lines[i]
            b = lines[i + 1] if i + 1 < len(lines) else None
            if (b is not None and 600 <= b[0] - a[0] <= 12000 and "(" not in a[2] and "(" not in b[2]
                    and words(a[2]) and words(b[2])):
                hidden.append((len(merged), len(words(a[2])), b[0]))
                text = a[2].rstrip(",.") + ", " + b[2]
                merged.append((a[0], text))
                i += 2
            else:
                merged.append((a[0], a[2]))
                i += 1
        all_tokens, targets = [], []
        flat = 0
        for start, text in merged:
            ws = words(text)
            all_tokens.extend(ws)
            flat += len(ws)
        for line_i, word_i, t in hidden:
            idx = sum(len(words(merged[j][1])) for j in range(line_i)) + word_i
            targets.append({"index": idx, "truth_ms": t})
        hidden_cases.append({
            "song": name, "audio": audio, "lrc": lrc_of(merged, lines[-1][1]),
            "tokens": all_tokens, "targets": targets,
        })
    return words_cases, hidden_cases


# ---- Pasta Collection (OffBench.kt) ----

def _verses_wrong(at, verse, r):
    q = JRandom(verse * 7919 + 13)
    q.next_int()
    return q.next_double() * 5000 - 2500 + r.next_gaussian() * 150


WRONGS = [
    ("right", lambda at, verse, r: r.next_gaussian() * 100),
    ("3s late", lambda at, verse, r: 3000 + r.next_gaussian() * 150),
    ("3s early", lambda at, verse, r: -3000 + r.next_gaussian() * 150),
    ("runs to 4s late", lambda at, verse, r: at * 4000 + r.next_gaussian() * 150),
    ("runs to 4s early", lambda at, verse, r: at * -4000 + r.next_gaussian() * 150),
    ("off and back 3s", lambda at, verse, r: math.sin(at * math.pi * 2) * 3000 + r.next_gaussian() * 150),
    ("verses by 2.5s", _verses_wrong),
    ("every line by 1s", lambda at, verse, r: r.next_gaussian() * 1000),
]

WORD_STAMP = re.compile(r"<\s*(\d{1,4}):(\d{1,2})(?:[.:,](\d{1,6}))?\s*>")
LINE_STAMP = re.compile(r"^\[\s*(\d{1,4}):(\d{1,2})(?:[.:,](\d{1,6}))?\s*]")


def to_ms(m):
    frac = m.group(3) or ""
    part = 0 if not frac else int(frac) * (100 if len(frac) == 1 else 10 if len(frac) == 2 else 1)
    if len(frac) > 3:
        part = int(frac[:3])
    return (int(m.group(1)) * 60 + int(m.group(2))) * 1000 + part


def keep_ms(audio_path):
    """Duration in ms the Kotlin scorer used, from its hearing cache if present."""
    name = os.path.splitext(os.path.basename(audio_path))[0]
    key = format(jhash(name) & 0xFFFFFFFF, "x")
    cache = os.path.join("training", "keep", key)
    if os.path.exists(cache):
        with open(cache, "rb") as f:
            return int.from_bytes(f.read(8), "big", signed=True)
    out = subprocess.check_output(
        ["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", audio_path], text=True)
    return int(float(out.strip()) * 1000)


def parse_embedded(audio_path):
    """The lyric lines as LrcParser reads the embedded enhanced LRC (text, start, word starts)."""
    tags = ID3(audio_path)
    text = None
    for k in tags.keys():
        if k.startswith("USLT") or k.startswith("SYLT"):
            text = str(tags[k])
            break
    if text is None:
        return []
    out = []
    for line in text.replace("\r\n", "\n").replace("\r", "\n").strip("\ufeff \n").split("\n"):
        line = line.strip().strip("\ufeff\u200b\u200e").strip()
        m = LINE_STAMP.match(line)
        if not m:
            continue
        line_ms = to_ms(m)
        rest = line[m.end():]
        who = re.match(r"^\s*(?:(v[12])|([MFD]))\s*:\s*", rest, re.I)
        if who and who.group(1):
            rest = rest[who.end():]
        ms = list(WORD_STAMP.finditer(rest))
        if not ms:
            continue
        ws = []
        for i, wm in enumerate(ms):
            end = ms[i + 1].start() if i + 1 < len(ms) else len(rest)
            piece = rest[wm.end():end]
            if piece:
                ws.append((to_ms(wm), piece))
        clean = "".join(w for _, w in ws).strip()
        if not clean or "(" in clean:
            continue
        out.append((line_ms, clean, [t for t, _ in ws]))
    return out


def pasta_cases(songs_dir):
    songs = []
    for fn in sorted(os.listdir(songs_dir)):
        if not fn.endswith(".mp3"):
            continue
        p = os.path.abspath(os.path.join(songs_dir, fn))
        lines = parse_embedded(p)
        if lines:
            songs.append((fn, p, lines))
    cases = []
    for pattern, wrong in WRONGS:
        for fn, audio, lines in songs:
            rnd = JRandom(jhash(fn))
            ms = keep_ms(audio)
            last = 0
            given = []
            for i, (start, clean, wstarts) in enumerate(lines):
                v = wrong(start / ms, i // 4, rnd)
                last = max(last + 200, int(start + v))  # Kotlin toLong() truncates to zero
                given.append((last, clean))
            lrc = lrc_of(given, min(ms, last + 6000))
            tokens, truth_ms = [], []
            for start, clean, wstarts in lines:
                ws = words(clean)
                if len(ws) != len(wstarts):
                    raise RuntimeError("%s: %d words but %d word stamps: %r" % (fn, len(ws), len(wstarts), clean))
                tokens.extend(ws)
                truth_ms.extend(wstarts)
            cases.append({
                "song": os.path.splitext(fn)[0], "pattern": pattern, "audio": audio,
                "lrc": lrc, "tokens": tokens, "truth_ms": truth_ms,
            })
    return cases


def main():
    if len(sys.argv) < 3 or sys.argv[1] != "build":
        print(__doc__)
        sys.exit(2)
    out = sys.argv[2]
    jam_dir = "training/jam"
    songs_dir = "songs"
    args = sys.argv[3:]
    for i in range(0, len(args), 2):
        if args[i] == "--jam":
            jam_dir = args[i + 1]
        elif args[i] == "--songs":
            songs_dir = args[i + 1]
    jam_words, jam_hidden = jam_cases(jam_dir)
    pasta = pasta_cases(songs_dir)
    data = {"jam_words": jam_words, "jam_hidden": jam_hidden, "pasta": pasta}
    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
    with open(out, "w", encoding="utf-8") as f:
        json.dump(data, f)
    print("cases: jam_words=%d (%d words), jam_hidden=%d (%d targets), pasta=%d patterns x songs, pattern=%s" % (
        len(jam_words), sum(len(c["truth_ms"]) for c in jam_words), len(jam_hidden),
        sum(len(c["targets"]) for c in jam_hidden), len(pasta),
        sorted(set(c["pattern"] for c in pasta))))


if __name__ == "__main__":
    main()
