"""Runs WhisperX's wav2vec2 forced alignment (torchaudio WAV2VEC2_ASR_BASE_960H) on the cases.

Usage: python run_whisperx.py cases.json out.json [--shard i/n] [--kinds jam_words,jam_hidden,pasta]
Input is each case's LRC: every lyric line is a segment with the LRC line's start/end times.
Uses whisperx.alignment.align defaults (language en, device cpu).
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
    import whisperx
    from whisperx import alignment

    common.log("loading WhisperX align model")
    model, meta = alignment.load_align_model(language_code="en", device="cpu")
    common.log("model loaded: %s" % meta["type"])

    data = common.load_cases(args.cases)
    out = {}
    items = common.jam_items(data, kinds)
    if "pasta" in kinds:
        for c in data["pasta"]:
            items.append(("pasta|%s|%s" % (c["pattern"], c["song"]), c))
    items = common.shard(items, args.shard)

    audio_cache = {}
    for n, (key, case) in enumerate(items):
        audio = case["audio"]
        if audio not in audio_cache:
            audio_cache[audio] = whisperx.load_audio(audio)
        segs = common.lrc_segments(case["lrc"])
        words = []
        if segs:
            res = alignment.align(segs, model, meta, audio_cache[audio], "cpu")
            for seg in res["segments"]:
                for w in seg.get("words", []):
                    if w.get("start") is not None and w.get("word"):
                        words.append({"word": w["word"], "start": float(w["start"])})
        out[key] = words
        common.log("%d/%d %s: %d words" % (n + 1, len(items), key, len(words)))
    common.write_output(args.out, "WhisperX", out)


if __name__ == "__main__":
    main()
