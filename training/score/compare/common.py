"""Shared helpers for the external lyric syncer runners."""
import json
import re
import sys
import time

STAMP = re.compile(r"^\[(\d+):(\d+)\.(\d+)\](.*)$")


def load_cases(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def shard(items, shard):
    if not shard:
        return items
    i, n = map(int, shard.split("/"))
    return items[i::n]


def write_output(path, tool, cases):
    with open(path, "w", encoding="utf-8") as f:
        json.dump({"tool": tool, "cases": cases}, f)
    print("wrote %d cases to %s" % (len(cases), path), file=sys.stderr, flush=True)


def jam_items(data, kinds):
    items = []
    if "jam_words" in kinds:
        for c in data["jam_words"]:
            items.append(("jam_words|" + c["song"], c))
    if "jam_hidden" in kinds:
        for c in data["jam_hidden"]:
            items.append(("jam_hidden|" + c["song"], c))
    return items


def lrc_segments(lrc):
    """LRC lines -> WhisperX segments {start, end, text} in seconds, using the file's line times."""
    stamped = []
    for line in lrc.splitlines():
        m = STAMP.match(line)
        if not m:
            continue
        frac = m.group(3)
        ms = (int(m.group(1)) * 60 + int(m.group(2))) * 1000
        if len(frac) == 1:
            ms += int(frac) * 100
        elif len(frac) == 2:
            ms += int(frac) * 10
        else:
            ms += int(frac[:3])
        stamped.append((ms / 1000.0, m.group(4).strip()))
    segs = []
    for i, (start, text) in enumerate(stamped):
        end = stamped[i + 1][0] if i + 1 < len(stamped) else start + 5.0
        if not text:
            continue
        segs.append({"start": start, "end": max(start + 0.01, end), "text": text})
    return segs


def plain_text(case):
    """The lyric words in order, as given to full-text forced aligners."""
    return " ".join(case["tokens"])


def pasta_keys_for_song(data, song, pred):
    """Same full-text alignment for every Pasta knock on this song (stamps do not change the words)."""
    out = {}
    for c in data["pasta"]:
        if c["song"] == song:
            out["pasta|%s|%s" % (c["pattern"], song)] = pred
    return out


def log(msg):
    print("[%s] %s" % (time.strftime("%H:%M:%S"), msg), file=sys.stderr, flush=True)
