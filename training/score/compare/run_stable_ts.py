"""Runs stable-ts forced alignment on the cases.

Usage: python run_stable_ts.py cases.json out.json [--shard i/n] [--kinds jam_words,jam_hidden,pasta]
Uses stable_whisper.load_model('base', device='cpu') and model.align(audio, text, language='en')
with its default alignment settings. Full text alignment ignores LRC line times; Pasta patterns
share one alignment per song because the words are identical.
"""
import argparse
import os

import common


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("cases")
    ap.add_argument("out")
    ap.add_argument("--shard")
    ap.add_argument("--kinds", default="jam_words,jam_hidden,pasta")
    args = ap.parse_args()
    kinds = set(args.kinds.split(","))

    import torch
    torch.set_num_threads(int(os.environ.get("TORCH_THREADS", "4")))
    import stable_whisper
    model_name = os.environ.get("ST_MODEL", "base")
    common.log("loading stable-ts %s" % model_name)
    model = stable_whisper.load_model(model_name, device="cpu")
    common.log("model loaded")

    data = common.load_cases(args.cases)
    out = {}

    # Pasta: shard by song, align once, copy to all its patterns.
    if "pasta" in kinds:
        songs = sorted(set(c["song"] for c in data["pasta"]))
        i, n = (map(int, args.shard.split("/")) if args.shard else (0, 1))
        for song in songs[i::n]:
            case = next(c for c in data["pasta"] if c["song"] == song)
            text = common.plain_text(case)
            res = model.align(case["audio"], text, language="en")
            words = []
            if res is not None:
                for w in res.all_words():
                    words.append({"word": w.word.strip(), "start": float(w.start)})
            out.update(common.pasta_keys_for_song(data, song, words))
            common.log("pasta %s: %d words" % (song, len(words)))

    items = common.shard(common.jam_items(data, kinds), args.shard)
    for k, (key, case) in enumerate(items):
        text = common.plain_text(case)
        res = model.align(case["audio"], text, language="en")
        words = []
        if res is not None:
            for w in res.all_words():
                words.append({"word": w.word.strip(), "start": float(w.start)})
        out[key] = words
        common.log("%d/%d %s: %d words" % (k + 1, len(items), key, len(words)))
    common.write_output(args.out, "stable-ts", out)


if __name__ == "__main__":
    main()
