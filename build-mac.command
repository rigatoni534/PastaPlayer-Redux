#!/bin/bash
# Builds PastaPlayer on this Mac, puts it in Applications and opens it. Run it again to update.
# Nothing needs installing first: without Java 21 here, it keeps a copy of its own in ~/.pastaplayer-build.
set -euo pipefail
cd "$(dirname "$0")"
[ "$(uname)" = Darwin ] || { echo "This builds the Mac app, so it has to run on a Mac."; exit 1; }

# Java 21, with jpackage, which makes the app.
good() { [ -x "$1/bin/jpackage" ] && "$1/bin/java" -version 2>&1 | grep -q 'version "21'; }
java_home=$(/usr/libexec/java_home -v 21 2>/dev/null || true)
if [ -n "${PASTAPLAYER_FETCH_JAVA:-}" ] || ! good "$java_home"; then
    kept="$HOME/.pastaplayer-build/jdk"
    java_home="$kept/Contents/Home"
    if ! good "$java_home"; then
        kind=x64
        [ "$(uname -m)" != arm64 ] || kind=aarch64
        echo "Getting Java 21 (about 200 MB, only this once)..."
        rm -rf "$kept"
        mkdir -p "$kept"
        curl -fL --progress-bar -o "$kept.tar.gz" "https://api.adoptium.net/v3/binary/latest/21/ga/mac/$kind/jdk/hotspot/normal/eclipse"
        tar -xzf "$kept.tar.gz" -C "$kept" --strip-components 1
        rm "$kept.tar.gz"
    fi
fi
export JAVA_HOME="$java_home"

echo "Building PastaPlayer. The first time takes a few minutes."
bash ./gradlew -Ppastaplayer.pc --no-daemon :desktop:createDistributable

to=/Applications
[ -w "$to" ] || { to="$HOME/Applications"; mkdir -p "$to"; }
rm -rf "$to/PastaPlayer.app"
ditto desktop/build/compose/binaries/main/app/PastaPlayer.app "$to/PastaPlayer.app"
echo "PastaPlayer is in $to. If it was already open, quit it and open it again."
open "$to/PastaPlayer.app"
