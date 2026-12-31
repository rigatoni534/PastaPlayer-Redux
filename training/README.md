# Teaching Carbonara-Sync

How the net (`ear`) and the dictionary (`words`) in `app/src/main/resources/carbonara` were made. The app
doesn't need any of this; it's only for making them again or making them better.

The net listens to 32 bands of sound every 10 ms and says which of 40 sounds of English (39, and silence) is
being made. It learns from speech whose sounds are already marked, which `mix.py` turns into something like
songs: stretched, held, sung in tune, echoing, and buried under music.

## What it needs

Python 3.13 with `torch`, `numpy`, `numba`, `soundfile` and `pyarrow`, and about 20 GB of disk. No graphics
card: training took an hour and a half on 4 cores.

Everything goes in this folder (git ignores it):

| What | Where | From |
| --- | --- | --- |
| LibriSpeech with its sounds marked | `ls/*.parquet` | [gilkeyio/librispeech-alignments](https://huggingface.co/datasets/gilkeyio/librispeech-alignments) |
| MUSAN's music | `musan/` | [openslr.org/17](https://www.openslr.org/17) |
| CMU dictionary | `cmudict.dict` | [cmusphinx/cmudict](https://github.com/cmusphinx/cmudict) |
| JamendoLyrics, for scoring only | `jam/mp3`, `jam/words`, `jam/lines` | [jamendolyrics/jamendolyrics](https://huggingface.co/datasets/jamendolyrics/jamendolyrics) (the 20 English songs) |

The net in the app used `dev_clean-00000-of-00001`, `train_clean_100` parts 0, 6 and 12 (of 14) and
`train_clean_360` parts 3, 14, 25, 36 and 47 (of 49).

## Making it

Run these in this folder, in this order:

```
python prep.py                  # speech -> d/train.*, d/dev.*
python mprep.py                 # music without singing -> d/music.npy
python train.py a 3600 160      # name, steps, width -> d/a.pt
python export.py d/a.pt ../app/src/main/resources/carbonara/ear
python pack.py                  # the dictionary -> words
```

`python train.py b 1000 160 d/a.pt` goes on from a net that's already trained. The one in the app ended at a
dev loss of 1.702, with 36% of sounds and 92% of silence right. Those look low, but it doesn't have to be
right every 10 ms: `VoiceFit` lays the lyrics over the whole song at once.

## Scoring it

From the root of the repo:

```
./gradlew -I training/score.gradle.kts :desktop:score
```

It prints how far words are from where they're really sung. Carbonara-Sync 1.5 was typically 174 ms off
on JamendoLyrics; 2.0 is about 73 ms off; 3.0 is about 70 ms off at the median, with the average word 169 ms off
(222 ms in 2.0) and 64% of words within 100 ms. It also hides every other line in the one before it, to check
those are found too: 3.0 finds them 43 ms off at the median (81 ms in 2.0), 66% within 100 ms. Set `SCORE_V=1` to
print every line's word offsets, or `SCORE_ONLY` to a part of a song's name to score only that one.

To try your own songs instead, set `SCORE_KIND=lrc` and `SCORE_DIR` to a
folder of `.mp3` files with synced `.lrc` files next to them. It hides every other line and checks where they're
found, so it's only as right as the `.lrc` files are.

`SCORE_KIND=pasta` with `SCORE_DIR` set to the full path of `songs` needs no downloads: it knocks the times of the
Pasta Collection's lines off, the way bad `.lrc` files are, and prints how far its words end up from where they're
sung. 3.0 brings lines knocked off by seconds back to 41-56 ms on average (40-53 ms in 2.0, except one song
nearly 600 ms out when 3 s late, and 117 ms on average for that row), and lines each off by a second to 86 ms
(249 ms in 2.0). Those songs are easy to hear, so also run the others before trusting a change.

The same cases are compared with WhisperX, stable-ts and ctc-forced-aligner in
[score/README.md](score/README.md), with the commands and full table.

Set `THREADS=1` to go easy on the computer. Delete `keep/` after changing the net or `VoiceEar`: it
holds what was heard before.

Never train on songs that aren't free to use, and don't commit any.
