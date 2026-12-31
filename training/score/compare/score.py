"""Scores Carbonara-Sync and other lyric syncers on the same cases.

Usage:
  python score.py <cases.json> --carbonara <carbonara.tsv> \
      --tool whisperx <pred_whisperx.json> [--tool stable-ts <pred_st.json> ...] \
      [--out results.json]

Prediction JSONs have `{"cases": {key: [{"word": str, "start": seconds}, ...]}}`.
The Carbonara TSV is what `:desktop:scoreCompare` writes.

A missing expected word counts as a 1000 ms absolute error in every metric (and is also
reported in the coverage fields), so tools that drop words cannot gain from coverage gaps.
"""
import argparse
import json
import re
from collections import defaultdict

PATTERNS = ["right", "3s late", "3s early", "runs to 4s late", "runs to 4s early",
            "off and back 3s", "verses by 2.5s", "every line by 1s"]
MISSING_MS = 1000.0


def norm(word):
    return re.sub(r"[^a-z0-9]", "", word.lower())


def align_tokens(expected, predicted):
    """Maps each expected token index to the start (in ms) of the matching predicted word.
    Uses exact normalized matching where possible; returns dict index -> start_ms.
    Missing expected tokens are absent.
    """
    E = [norm(t) for t in expected]
    # Keep predictions with letters/numbers; drop punctuation-only words.
    P, S = [], []
    for w in predicted:
        n = norm(str(w.get("word", "")))
        if not n:
            continue
        P.append(n)
        S.append(float(w.get("start", 0.0)) * 1000.0)
    if len(E) == len(P) and E == P:
        return {i: S[i] for i in range(len(E))}
    # Fast path: all predicted normalized words are a subset? use dynamic programming.
    n, m = len(E), len(P)
    INF = 10 ** 9
    # dp[i][j] = cost to match first i expected with first j predicted.
    # Backpointers in bytearray: 0=skip expected, 1=match single, 2=skip predicted,
    # 3..5 = match concat of 2..4 predicted words.
    dp = [[INF] * (m + 1) for _ in range(n + 1)]
    back = [[0] * (m + 1) for _ in range(n + 1)]
    dp[0][0] = 0
    for i in range(n + 1):
        for j in range(m + 1):
            cur = dp[i][j]
            if cur >= INF:
                continue
            if i < n and cur + 3 < dp[i + 1][j]:
                dp[i + 1][j] = cur + 3
                back[i + 1][j] = 0
            if j < m and cur + 2 < dp[i][j + 1]:
                dp[i][j + 1] = cur + 2
                back[i][j + 1] = 2
            if i < n and j < m and E[i] and E[i] == P[j]:
                if cur < dp[i + 1][j + 1]:
                    dp[i + 1][j + 1] = cur
                    back[i + 1][j + 1] = 1
            if i < n and E[i]:
                cat = ""
                for k in range(1, 5):
                    if j + k > m:
                        break
                    cat += P[j + k - 1]
                    if cat == E[i] and cur + (k - 1) < dp[i + 1][j + k]:
                        dp[i + 1][j + k] = cur + (k - 1)
                        back[i + 1][j + k] = 2 + k  # 3..6
    out = {}
    i, j = n, m
    while i > 0 or j > 0:
        b = back[i][j]
        if i > 0 and j > 0 and b == 1:
            out[i - 1] = S[j - 1]
            i -= 1
            j -= 1
        elif i > 0 and j > 0 and 3 <= b <= 6:
            k = b - 2
            out[i - 1] = S[j - k]
            i -= 1
            j -= k
        elif j > 0 and (i == 0 or b == 2):
            j -= 1
        elif i > 0:
            i -= 1
        else:
            break
    return out


def read_prediction_json(path):
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    return data.get("cases", {}), data.get("tool", path)


def read_carbonara(path):
    raw = defaultdict(dict)
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\n")
            if not line:
                continue
            key, idx, ms = line.split("\t")
            raw[key][int(idx)] = float(ms)
    return raw


def starts_for_case(case, predicted, carbonara=False, kind="jam_words"):
    """Returns (dict flat_token_index -> start_ms, matched_count, total_tokens)."""
    tokens = case["tokens"]
    if carbonara:
        if kind == "jam_hidden":
            out = {}
            for target_ord, ms in predicted.items():
                if target_ord < len(case["targets"]):
                    out[case["targets"][target_ord]["index"]] = ms
            return out, len(out), len(case["targets"])
        return {i: ms for i, ms in predicted.items() if 0 <= i < len(tokens)}, len(predicted), len(tokens)
    return align_tokens(tokens, predicted), None, len(tokens)


def q(vals, p):
    """Kotlin q(l, p): lower median for even counts, index (n-1)*p."""
    if not vals:
        return 0.0
    s = sorted(vals)
    return s[int((len(s) - 1) * p)]


def pct(vals, limit):
    """Kotlin pct(l, ms): whole percent, rounded down."""
    if not vals:
        return 0
    return int(100.0 * sum(1 for v in vals if v <= limit) / len(vals))


def evaluate(cases, pred_tool, carbonara=False, name=""):
    """Returns dict of summary metrics and per-song/per-pattern details."""
    res = {"name": name}
    # ---- JamendoLyrics words ----
    per_song = []
    cov_words = cov_hit = 0
    for case in cases["jam_words"]:
        key = "jam_words|" + case["song"]
        raw = pred_tool.get(key)
        if raw is None:
            raw = {}
        starts, matched, total = starts_for_case(case, raw, carbonara, "jam_words")
        errs = []
        matched_count = 0
        covered_truth = 0
        for i, truth in enumerate(case["truth_ms"]):
            covered_truth += 1
            if i in starts:
                errs.append(abs(starts[i] - truth))
                matched_count += 1
            else:
                errs.append(MISSING_MS)
        cov_words += covered_truth
        cov_hit += matched_count
        if errs:
            per_song.append({
                "song": case["song"], "n": matched_count, "truth": len(case["truth_ms"]),
                "aae": sum(errs) / len(errs),
                "median": q(errs, .5),
                "p100": 100.0 * sum(1 for e in errs if e <= 100) / len(errs),
                "p300": 100.0 * sum(1 for e in errs if e <= 300) / len(errs),
            })
    if per_song:
        res["words_aae"] = sum(s["aae"] for s in per_song) / len(per_song)
        res["words_median"] = sum(s["median"] for s in per_song) / len(per_song)
        res["words_p100"] = sum(s["p100"] for s in per_song) / len(per_song)
        res["words_p300"] = sum(s["p300"] for s in per_song) / len(per_song)
        res["words_songs"] = len(per_song)
        res["words_coverage"] = 100.0 * cov_hit / max(1, cov_words)
        res["words_matched"] = cov_hit
        res["words_total"] = cov_words
        res["words_per_song"] = per_song

    # ---- JamendoLyrics hidden lines ----
    hid_all = []
    mid_biases = []
    cov_h = cov_hit_h = 0
    for case in cases["jam_hidden"]:
        key = "jam_hidden|" + case["song"]
        raw = pred_tool.get(key)
        if raw is None:
            raw = {}
        starts, _, _ = starts_for_case(case, raw, carbonara, "jam_hidden")
        offs = []
        missing_h = 0
        cov_h += len(case["targets"])
        for target in case["targets"]:
            idx = target["index"]
            if idx in starts:
                offs.append(starts[idx] - target["truth_ms"])
                cov_hit_h += 1
            else:
                missing_h += 1
        if offs:
            mid = q(offs, .5)
            mid_biases.append(mid)
            hid_all.extend(abs(x - mid) for x in offs)
        hid_all.extend([MISSING_MS] * missing_h)
    if hid_all:
        res["hidden_median"] = q(hid_all, .5)
        res["hidden_avg"] = sum(hid_all) / len(hid_all)
        res["hidden_p100"] = pct(hid_all, 100)
        res["hidden_p300"] = pct(hid_all, 300)
        res["hidden_coverage"] = 100.0 * cov_hit_h / max(1, cov_h)
        res["hidden_matched"] = cov_hit_h
        res["hidden_total"] = cov_h
        res["hidden_bias"] = q(mid_biases, .5) if mid_biases else 0

    # ---- Pasta Collection ----
    pasta = {}
    cov_p = cov_hit_p = 0
    for pattern in PATTERNS:
        errs = []
        for case in cases["pasta"]:
            if case["pattern"] != pattern:
                continue
            key = "pasta|%s|%s" % (pattern, case["song"])
            raw = pred_tool.get(key)
            if raw is None:
                raw = {}
            starts, _, _ = starts_for_case(case, raw, carbonara, "pasta")
            cov_p += len(case["truth_ms"])
            for i, truth in enumerate(case["truth_ms"]):
                if i in starts:
                    errs.append(abs(starts[i] - truth))
                    cov_hit_p += 1
                else:
                    errs.append(MISSING_MS)
        if errs:
            pasta[pattern] = {
                "avg": sum(errs) / len(errs),
                "median": q(errs, .5),
                "over1s": 100.0 * sum(1 for e in errs if e > 1000) / len(errs),
                "n": len(errs),
            }
    res["pasta"] = pasta
    res["pasta_coverage"] = 100.0 * cov_hit_p / max(1, cov_p)
    return res


def fmt_row(r):
    def pv(p):
        d = r["pasta"].get(p)
        return "%d" % int(d["avg"]) if d else "-"
    return "%s | %d/%d (%.1f%%) | %.0f | %.0f | %.1f%% | %.1f%% | %.0f | %d | %.1f%% | %s" % (
        r["name"], r.get("words_matched", 0), r.get("words_total", 0), r.get("words_coverage", 0),
        r.get("words_aae", 0), r.get("words_median", 0), r.get("words_p100", 0),
        r.get("hidden_coverage", 0), r.get("hidden_median", 0), int(r.get("hidden_avg", 0)),
        r.get("pasta_coverage", 0), " / ".join(pv(p) for p in PATTERNS),
    )


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("cases")
    ap.add_argument("--carbonara")
    ap.add_argument("--tool", nargs=2, action="append", default=[], metavar=("NAME", "JSON"))
    ap.add_argument("--out")
    args = ap.parse_args()
    with open(args.cases, encoding="utf-8") as f:
        cases = json.load(f)
    results = []
    if args.carbonara:
        raw = read_carbonara(args.carbonara)
        results.append(evaluate(cases, raw, carbonara=True, name="Carbonara-Sync 3.0"))
    for name, path in args.tool:
        pred, _ = read_prediction_json(path)
        results.append(evaluate(cases, pred, carbonara=False, name=name))
    for r in results:
        print(fmt_row(r), flush=True)
    if args.out:
        with open(args.out, "w", encoding="utf-8") as f:
            json.dump(results, f, indent=2)
        print("wrote", args.out)


if __name__ == "__main__":
    main()
