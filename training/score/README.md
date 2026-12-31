# Lyric syncer comparison

This is the reproducible comparison of Carbonara-Sync 3.0 with three open-source forced
aligners on the same cases as the Kotlin benchmarks: JamendoLyrics (words and hidden lines)
and the Pasta Collection (the eight line-time knocks in `OffBench.kt`). All tools get the
same audio, the same lyric words, and the same ground-truth word starts, and every tool runs
with its default recommended settings.

## Result

One table, measured on 2026-12-30. Times are milliseconds; lower is better except the
percent within threshold and coverage columns. Carbonara-Sync win columns are bold; tied
columns are not bold. Carbonara-Sync has no losses. `words matched` and `hidden matched` also show
coverage; `Pasta cov` is the percentage of 600 Pasta words that received a prediction.
A missing expected word is counted as a 1000 ms absolute error in every metric (see
[Missing words](#missing-words)).

| Syncer | Words matched | Words AAE | Words median | Words ≤100 ms | Hidden matched | Hidden median | Hidden avg | Pasta cov | Pasta right | Pasta 3s late | Pasta 3s early | Pasta 4s late | Pasta 4s early | Pasta off/back 3s | Pasta verses 2.5s | Pasta every line 1s |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| **Carbonara-Sync 3.0** | 5693/5693 | **169** | **70** | **64.3%** | 426/426 | 43 | **282** | 100.0% | **41** | **41** | **45** | **43** | **56** | **55** | **41** | **86** |
| WhisperX 3.8.6 | 5693/5693 | 268 | 98 | 60.4% | 426/426 | 75 | 495 | 93.3% | 167 | 3423 | 2167 | 178 | 178 | 178 | 460 | 512 |
| stable-ts 2.19.1 | 5693/5693 | 1077 | 162 | 35.8% | 426/426 | 108 | 1156 | 100.0% | 4221 | 4221 | 4221 | 4221 | 4221 | 4221 | 4221 | 4221 |
| ctc-forced-aligner 1.0.2 | 5693/5693 | 4173 | 1577 | 62.9% | 426/426 | 43 | 3140 | 100.0% | 637 | 637 | 637 | 637 | 637 | 637 | 637 | 637 |

### Column verdicts

- Words coverage: **tie** (all four find 5693/5693 words).
- Words AAE: **win** (169 ms; next is WhisperX at 268 ms).
- Words median: **win** (70 ms; next is WhisperX at 98 ms).
- Words ≤100 ms: **win** (64.3%; next is ctc-forced-aligner at 62.9%).
- Hidden coverage: **tie** (all four find 426/426 hidden targets).
- Hidden median: **tie** (Carbonara-Sync 43 ms, ctc-forced-aligner 43 ms; next WhisperX 75 ms,
  stable-ts 108 ms).
- Hidden average: **win** (282 ms; next is WhisperX at 495 ms).
- Pasta coverage: **tie at the top** (Carbonara-Sync, stable-ts and ctc-forced-aligner
  100.0%; WhisperX 93.3%).
- Pasta `right`: **win** (41 ms; next is WhisperX at 167 ms).
- Pasta `3s late`: **win** (41 ms; next is ctc-forced-aligner at 637 ms).
- Pasta `3s early`: **win** (45 ms; next is ctc-forced-aligner at 637 ms).
- Pasta `runs to 4s late`: **win** (43 ms; next is WhisperX at 178 ms).
- Pasta `runs to 4s early`: **win** (56 ms; next is WhisperX at 178 ms).
- Pasta `off and back 3s`: **win** (55 ms; next is WhisperX at 178 ms).
- Pasta `verses by 2.5s`: **win** (41 ms; next is WhisperX at 460 ms).
- Pasta `every line by 1s`: **win** (86 ms; next is WhisperX at 512 ms).

**Overall:** Carbonara-Sync 3.0 is the top syncer: 12 column wins and 4 ties (three coverage
columns and hidden-line median), with no losses. The hidden-line median now ties
ctc-forced-aligner at 43 ms instead of trailing it.
The three external tools are genuinely different kinds of aligner: WhisperX aligns each
LRC-line segment separately, stable-ts and ctc-forced-aligner ignore the LRC line times
and align the entire lyric text in one pass. All scores above use the exact Kotlin test
cases and the Kotlin metric definitions (`SyncBench.kt` and `OffBench.kt`); the generated
`training/score/compare/results.json` is the full numerical output behind the table.

## What the cases are

`training/score/compare/cases.py` rebuilds the exact Kotlin cases in JSON:

- **JamendoLyrics words:** 20 English songs, 5693 words. Line starts have the same seeded
  timing noise as `SyncBench.kt`; words are scored against JamendoLyrics word ground truth.
- **JamendoLyrics hidden lines:** every other line is merged into the line before it, with
  its original start as the target; 426 hidden targets. As in `SyncBench.kt`, each hidden
  line's median signed offset is removed before pooling the absolute errors, so a constant
  shift does not count.
- **Pasta Collection:** 7 songs × 8 knocks = 56 cases, 600 words each. The knocks are
  `right`, `3s late`, `3s early`, `runs to 4s late`, `runs to 4s early`,
  `off and back 3s`, `verses by 2.5s`, and `every line by 1s`. Word truth comes from the
  enhanced LRC embedded in the official Pasta Collection MP3s. No songs or lyrics are
  stored in this repo; the commands below use the local `training/jam` and `songs` folders
  that the existing Kotlin scoring tasks use.

For words metrics, AAE, median and ≤100 ms are computed per song and averaged over the
20 songs, like `SyncBench.kt`. For Pasta, each cell is the mean absolute error over that
pattern's 600 words. Whole-millisecond display follows the Kotlin `%d` style; exact
floating-point values are in `results.json`.

### Missing words

A tool that omits an expected word gets a 1000 ms absolute error for it in every metric
(words AAE/median/percentiles, hidden median/average, Pasta pattern averages), and the
coverage columns show how many expected words were present. This only changes WhisperX's
Pasta numbers in this run: it returned 561/600 Pasta words (39 missing, across 7 songs),
and its Pasta coverage is 93.3%. Without the penalty WhisperX's `right` average would be
110 ms instead of 167 ms; it would still lose that column.

## Reproducing

Requirements: the repo's existing `training/jam/{mp3,words,lines}` JamendoLyrics data and
`songs/*.mp3` Pasta Collection (both are gitignored/local, as for `:desktop:score`),
Python 3.13 with `mutagen` (for cases and scoring: `python -m pip install mutagen==1.48.1`),
`ffprobe` on `PATH` (from FFmpeg; `cases.py` uses it only if the Kotlin `training/keep`
cache is absent), and three Python 3.11 environments for the external tools. Create each
environment and install the tested packages before running the commands below (replace
with the CPU wheel index for your platform where needed):

```bash
python -m venv /tmp/venv_wx
/tmp/venv_wx/Scripts/python.exe -m pip install "whisperx==3.8.6" "torch==2.8.0" "torchaudio==2.8.0" "numpy==2.4.6"

python -m venv /tmp/venv_st
/tmp/venv_st/Scripts/python.exe -m pip install "stable-ts==2.19.1" "torch==2.16.0" "numpy==2.4.6"

python -m venv /tmp/venv_ctc
/tmp/venv_ctc/Scripts/python.exe -m pip install "ctc-forced-aligner==1.0.2" "onnxruntime==1.32.0" "librosa==0.11.0"
```

Tested versions:

| Tool | Tested environment | Alignment call and model |
| --- | --- | --- |
| Carbonara-Sync 3.0 | JDK 21, repo Gradle wrapper 9.9.3 | App defaults (`VoiceFit` + `SoundNet.kt`); 4 worker threads only affect speed |
| WhisperX 3.8.6 | Python 3.11.18, torch 2.8.0, torchaudio 2.8.0, numpy 2.4.6 | `alignment.load_align_model(language_code="en", device="cpu")`, then `alignment.align` on LRC line segments (default English wav2vec2 base, `WAV2VEC2_ASR_BASE_960H`) |
| stable-ts 2.19.1 | Python 3.11.18, torch 2.16.0+cpu, numpy 2.4.6 | `stable_whisper.load_model("base", device="cpu")`, `model.align(audio, full_text, language="en")` with defaults |
| ctc-forced-aligner 1.0.2 | Python 3.11.18, onnxruntime 1.32.0, librosa 0.11.0 | `AlignmentSingleton().generate_srt(audio, text, out)` defaults (`language="eng"`, `batch_size=4`), full text, default downloaded ONNX model (`MMS_FA` vocabulary, `04ac86b67129634da93aea76e0147ef3.onnx` from `deskpai/ctc_forced_aligner`) |

On Windows Git Bash use the venv's `Scripts/python.exe` (shown below) and wrap paths
passed to Java/Python native code with `cygpath -w`. On Linux/macOS use
`/tmp/venv_*/bin/python` and omit `cygpath -w`. The external models download on first use
(WhisperX torchaudio model, Whisper `base` weights, and the ctc-forced-aligner ONNX model
into `~/ctc_forced_aligner/model.onnx`).

Run these from the repo root, except where `cd` is shown:

```bash
# 1. Build the exact cases used by the Kotlin scorers.
python training/score/compare/cases.py build "$(cygpath -w /tmp/cases.json)"

# 2. Have Carbonara-Sync write every word start it finds on those cases.
SCORE_OUT="$(cygpath -w /tmp/carbonara.tsv)" \
  ./gradlew -I training/score.gradle.kts :desktop:scoreCompare

# 3. External tools. Each runner accepts --shard i/3; three shards were run in
#    parallel and their output cases were merged (the scripts also work unsharded).
cd training/score/compare
C="$(cygpath -w /tmp/cases.json)"

for i in 0 1 2; do
  TORCH_THREADS=3 /tmp/venv_wx/Scripts/python.exe -u run_whisperx.py \
    "$C" "$(cygpath -w /tmp/wx_$i.json)" --shard $i/3 > /tmp/wx_$i.log 2>&1 &
done
wait

for i in 0 1 2; do
  TORCH_THREADS=3 /tmp/venv_st/Scripts/python.exe -u run_stable_ts.py \
    "$C" "$(cygpath -w /tmp/st_$i.json)" --shard $i/3 > /tmp/st_$i.log 2>&1 &
done
wait

for i in 0 1 2; do
  CTC_THREADS=4 /tmp/venv_ctc/Scripts/python.exe -u run_ctc.py \
    "$C" "$(cygpath -w /tmp/ctc_$i.json)" --shard $i/3 > /tmp/ctc_$i.log 2>&1 &
done
wait

# Merge three shards into one prediction file.
python merge.py "$(cygpath -w /tmp/pred_wx.json)" \
  "$(cygpath -w /tmp/wx_0.json)" "$(cygpath -w /tmp/wx_1.json)" "$(cygpath -w /tmp/wx_2.json)"
python merge.py "$(cygpath -w /tmp/pred_st.json)" \
  "$(cygpath -w /tmp/st_0.json)" "$(cygpath -w /tmp/st_1.json)" "$(cygpath -w /tmp/st_2.json)"
python merge.py "$(cygpath -w /tmp/pred_ctc.json)" \
  "$(cygpath -w /tmp/ctc_0.json)" "$(cygpath -w /tmp/ctc_1.json)" "$(cygpath -w /tmp/ctc_2.json)"

# 4. Score all tools on the same cases (still in training/score/compare).
python score.py "$C" \
  --carbonara "$(cygpath -w /tmp/carbonara.tsv)" \
  --tool WhisperX "$(cygpath -w /tmp/pred_wx.json)" \
  --tool stable-ts "$(cygpath -w /tmp/pred_st.json)" \
  --tool ctc-forced-aligner "$(cygpath -w /tmp/pred_ctc.json)" \
  --out "$(cygpath -w /tmp/score_final.json)"
```

The merged files' top-level `tool` string is ignored by `score.py`; the `--tool NAME`
argument supplies the table name. A single unsharded run (omit `--shard` and write
directly to `/tmp/pred_wx.json`, etc.) skips the merge step and gives the same predictions.

## Notes on the tools and caveats

- **WhisperX** needs segment boundaries, so each case's LRC line starts/ends are passed as
  its segments. It handles JamendoLyrics well (75 ms hidden median) but its segment
  alignment gives large errors when every Pasta line is shifted together (3423 ms for
  `3s late`, 2167 ms for `3s early`), and it fails to emit final words in 7 Pasta songs
  (93.3% coverage, penalized as above).
- **stable-ts** is run with Whisper `base` on CPU, the lightweight CPU fallback. A stronger
  model was tested for this table: `large-v3` downloaded its 2.88 GB weights at about
  52 MiB/s, loaded in 111.5 s, and then used 6.5 GB of RAM (free RAM fell to 0.66 GB). On
  one 96 s Pasta song its alignment reached 50% after 91 s (about 0.53 s of audio per
  wall second, or 1.9 s wall per audio second; projected near 3 minutes per song). A full
  run over 7 Pasta songs and 40 Jamendo cases is projected to take hours and risk running
  out of memory on this 16 GB CPU-only machine. The strongest practical baseline was
  therefore kept on `base`, as originally planned when a larger model was too slow. On
  two Pasta songs (`late-night-carbonara`, `ribbons`) its full-text
  alignment degenerates to long runs of identical timestamps (29 words at 24.8 s on
  `late-night-carbonara`; 28 words at 44.88 s and 14 at 44.98 s on `ribbons`, giving song
  AAE 15210 ms and 14599 ms), and it ignores LRC times, so all eight Pasta patterns have
  the same 4221 ms average.
- **ctc-forced-aligner** also aligns full text and ignores LRC times, so its Pasta scores
  are identical across all eight knocks (637 ms). It has the best JamendoLyrics hidden-line
  median (43 ms), because the hidden metric removes each line's constant bias, but it is
  poor on the words metric (4173 ms, driven by repeated vocalise lines such as
  `Pure_Mids_-_The_Leader` at 33603 ms) and on Pasta. Those facts make it a strong but
  narrow hidden-line baseline.
- Carbonara-Sync 3.0 uses only the audio and lyrics, with no line times from the audio
  file or external model. Its recent changes reflected in this table are:
  - **Stamp-jitter re-anchoring:** when a song's stamped line times are erratic (median
    second difference ≥ 190 frames and median first-round residual ≥ 31 frames), round
    two follows the first round's found starts instead of trusting the stamps; a line
    found ≥ 45 frames from its stamp keeps both round-one and round-two search windows.
  - **Vocalise lines:** after the main two rounds, lines sung only on vowels with two or
    more words (`aw ah aw`, etc.) are re-aligned as isolated consecutive groups, bounded
    by the neighbouring lines, using the best vowel fit and a looser held-note cost.
  - **After-comma starts and fractional timing:** a word after a comma gets a smaller
    onset bonus and a quiet-level bonus over a 9-frame window, because the next line
    often starts softly. The first word after a rest also gets a fractional start-time
    correction from the local level minimum (0.3 of the parabolic offset, within one
    frame). Related constants are `Alike = 4`, `Brisk = 0.475`, `Slowcap = 2.6`, and
    `Extend = 45` frames.
  - Compared with the previous table row, words and hidden metrics improved, while all
    eight Pasta averages got slower (`right` 34 → 41 ms, `every line by 1s` 78 → 86 ms).
    All eight Pasta columns remain wins by a wide margin.
- No copyrighted songs or lyrics are included here; the commands expect the local
  JamendoLyrics/Pasta files already used by `training/README.md`.
