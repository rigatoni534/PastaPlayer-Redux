"""Runs ctc-forced-aligner (ONNX CPU, default MMS_FA model) on the cases.

Usage: python run_ctc.py cases.json out.json [--shard i/n] [--kinds jam_words,jam_hidden,pasta]
Uses ctc_forced_aligner.AlignmentSingleton with its default generate_srt settings (language eng,
batch_size 4). Full text alignment ignores LRC line times. Its text normalizer removes punctuation,
so hidden-line cases have the same normalized words as whole-line cases and share one run; Pasta
knocks share one run per song because the words are identical too.
"""
import argparse
import hashlib
import os
import re
import tempfile

import common


def norm(word):
    return re.sub(r"[^a-z0-9]", "", word.lower())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("cases")
    ap.add_argument("out")
    ap.add_argument("--shard")
    ap.add_argument("--kinds", default="jam_words,jam_hidden,pasta")
    args = ap.parse_args()
    kinds = set(args.kinds.split(","))

    from ctc_forced_aligner import AlignmentSingleton
    common.log("loading ctc-forced-aligner ONNX model")
    svc = AlignmentSingleton()
    threads = os.environ.get("CTC_THREADS")
    if threads:
        import onnxruntime as ort
        opts = ort.SessionOptions()
        opts.intra_op_num_threads = int(threads)
        opts.inter_op_num_threads = 1
        svc.model = ort.InferenceSession(svc.model_path, sess_options=opts)
    common.log("model loaded")
    tmp = tempfile.mkdtemp(prefix="ctc_align_")

    def align(case, text):
        h = hashlib.sha1((case["audio"] + "\n" + text).encode("utf-8")).hexdigest()[:16]
        txt = os.path.join(tmp, h + ".txt")
        srt = os.path.join(tmp, h + ".srt")
        with open(txt, "w", encoding="utf-8") as f:
            f.write(text)
        ok = svc.generate_srt(case["audio"], txt, srt)
        if not ok or not svc.word_timestamps:
            return []
        return [{"word": w["text"], "start": float(w["start"])} for w in svc.word_timestamps]

    data = common.load_cases(args.cases)
    out = {}
    i, n = (map(int, args.shard.split("/")) if args.shard else (0, 1))

    # Pasta: shard by song, align once, copy to all its patterns.
    if "pasta" in kinds:
        songs = sorted(set(c["song"] for c in data["pasta"]))
        for song in songs[i::n]:
            case = next(c for c in data["pasta"] if c["song"] == song)
            words = align(case, common.plain_text(case))
            out.update(common.pasta_keys_for_song(data, song, words))
            common.log("pasta %s: %d words" % (song, len(words)))

    # Jamendo: shard by song; words and hidden have the same normalized words for CTC.
    if "jam_words" in kinds or "jam_hidden" in kinds:
        wmap = {c["song"]: c for c in data["jam_words"]} if "jam_words" in kinds else {}
        hmap = {c["song"]: c for c in data["jam_hidden"]} if "jam_hidden" in kinds else {}
        songs = sorted(set(wmap) | set(hmap))
        for song in songs[i::n]:
            wc, hc = wmap.get(song), hmap.get(song)
            case = wc or hc
            words = align(case, common.plain_text(case))
            if wc and hc and [norm(t) for t in wc["tokens"]] == [norm(t) for t in hc["tokens"]]:
                out["jam_words|" + song] = words
                out["jam_hidden|" + song] = words
                common.log("jam %s: %d words (words+hidden)" % (song, len(words)))
            else:
                if wc:
                    out["jam_words|" + song] = words if case is wc else align(wc, common.plain_text(wc))
                if hc:
                    out["jam_hidden|" + song] = words if case is hc else align(hc, common.plain_text(hc))
                common.log("jam %s: aligned separately" % song)
    common.write_output(args.out, "ctc-forced-aligner", out)


if __name__ == "__main__":
    main()
