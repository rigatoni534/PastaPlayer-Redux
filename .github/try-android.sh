#!/usr/bin/env bash
# Opens the release apps on an emulated phone, the way people get them: shrunk and signed. The tests run on an app
# that isn't shrunk, so they can't tell when the release app doesn't even open.
#
#   bash .github/try-android.sh <the phone app or ""> <the TV app or ""> <the released phone app, to update from, or "">
#
# Takes an emulator that's already running. Fails if an app crashes, closes or doesn't come to the front.
phone=$1; tv=$2; before=$3
mkdir -p android-pictures
problems=()
problem() { echo "::error::$1"; problems+=("$1"); }
picture() { adb exec-out screencap -p > "android-pictures/$1.png"; }
# Every text on the screen, with the middle of where it is.
texts() {
  adb shell rm -f /sdcard/ui.xml
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb exec-out cat /sdcard/ui.xml 2> /dev/null | python3 -c '
import re, sys
for node in re.findall(r"<node [^>]*>", sys.stdin.read()):
    a = dict(re.findall(r"([\w-]+)=\"([^\"]*)\"", node))
    box = [int(n) for n in re.findall(r"\d+", a.get("bounds", ""))]
    for t in {a.get("text", ""), a.get("content-desc", "")} - {""}:
        if len(box) == 4: print((box[0] + box[2]) // 2, (box[1] + box[3]) // 2, t)'
}
tap() {
  local at
  at=$(texts | grep -m1 -E "^[0-9]+ [0-9]+ $1\$" | cut -d' ' -f1,2)
  if [ -n "$at" ]; then adb shell input tap $at; sleep 4; else echo "::warning::\"$1\" isn't on the screen"; return 1; fi
}
# Whether app $1 is still fine, after doing $2.
fine() {
  adb logcat -b crash -d > crash.log
  if grep -q "Process: $1," crash.log; then problem "$1 crashed: $2"; grep -m40 AndroidRuntime crash.log; adb logcat -b crash -c; return 1; fi
  adb shell pidof "$1" > /dev/null || { problem "$1 closed by itself: $2"; return 1; }
  adb shell dumpsys activity activities | grep -E "ResumedActivity" | grep -q "$1/" || { problem "$1 isn't in front: $2"; return 1; }
  echo "Fine: $1, $2"
}
# The question it asks now and then covers everything else.
close_question() {
  texts | grep -q "Enjoying PastaPlayer?" || return 0
  picture "question-$1"; tap "Close"; fine $app "closed the question"
}
start() { adb shell monkey -p "$1" -c "android.intent.category.$2" 1 > /dev/null 2>&1; sleep 15; }

adb logcat -b crash -c
app=com.rigatoni534.pastaplayer

if [ -n "$phone" ]; then
  # A few silent songs.
  python3 - <<'PY'
import wave
for i, name in enumerate(["Al Dente", "A Pinch", "Golden Crust"]):
    with wave.open(f"{name}.wav", "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(8000); w.writeframes(bytes(16000 * (60 + i)))
PY
  # Its storage is ready a little after the phone is.
  for _ in $(seq 30); do adb shell 'mkdir -p /sdcard/Music && touch /sdcard/Music/ready && rm /sdcard/Music/ready' > /dev/null 2>&1 && break; sleep 2; done
  for s in "Al Dente" "A Pinch" "Golden Crust"; do adb push "$s.wav" "/sdcard/Music/$s.wav" > /dev/null; rm -f "$s.wav"; done
  adb shell content call --method scan_volume --uri content://media --arg external_primary > /dev/null 2>&1

  # An update over the released one, with what that left behind.
  if [ -n "$before" ] && adb install -g "$before" > /dev/null; then
    start $app LAUNCHER; picture update-before
    adb logcat -b crash -c
    adb install -r -g "$phone" > /dev/null || problem "the phone app doesn't install over the released one"
    start $app LAUNCHER; picture update-after; fine $app "opened after an update"
    close_question update
    adb uninstall $app > /dev/null
  fi

  adb install -g "$phone" > /dev/null || problem "the phone app doesn't install"
  start $app LAUNCHER; picture setup
  if fine $app "opened for the first time"; then
    texts > seen; grep -q "Get started" seen || echo "::warning::The setup wasn't seen"
    tap "Skip setup"; picture home; fine $app "left the setup"
    tap "Shuffle all"; picture playing; fine $app "played a song"
    # Back closes the player, or leaves the app if that isn't open. Either way it's opened again.
    adb shell input keyevent BACK; sleep 3
    start $app LAUNCHER; picture back; fine $app "went back and opened again"
    close_question back
    for page in Library Settings More Home; do tap "$page" && { picture "tab-$page"; fine $app "opened $page"; }; done
    # And again, from nothing.
    adb shell am force-stop $app; start $app LAUNCHER; picture again; fine $app "opened again"
  fi
  adb shell am force-stop $app
fi

if [ -n "$tv" ]; then
  adb install -g "$tv" > /dev/null || problem "the TV app doesn't install"
  start $app.tv LEANBACK_LAUNCHER; picture tv
  if fine $app.tv "opened for the first time"; then
    for key in DPAD_DOWN DPAD_RIGHT DPAD_CENTER BACK; do adb shell input keyevent $key; sleep 2; done
    picture tv-keys
    ! adb logcat -b crash -d | grep -q "Process: $app.tv," || problem "the TV app crashed on the remote's buttons"
  fi
fi

if [ ${#problems[@]} -gt 0 ]; then printf 'PROBLEM: %s\n' "${problems[@]}"; exit 1; fi
echo "The apps open and work."
