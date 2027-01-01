#!/usr/bin/env bash
# Opens the Linux app on a screen that isn't there and uses it like a person on a desktop with GTK would: goes through the
# setup, picking a folder in it, opens a link and closes the window.
#
#   xvfb-run -a -s "-screen 0 1600x900x24" bash .github/try-linux.sh <name for its pictures and log> <the app, and what to start it with>
#
# Takes xdotool, openbox, imagemagick and libgtk-3-0t64.
name=$1; shift
problems=()
problem() { echo "PROBLEM $name: $1"; problems+=("$1"); }
# How Java knows a desktop with GTK.
export LIBGL_ALWAYS_SOFTWARE=1 XDG_CURRENT_DESKTOP=GNOME GNOME_DESKTOP_SESSION_ID=this-is-deprecated
# A browser that only writes down what it's asked for.
bin=$(mktemp -d)
printf '#!/bin/sh\necho "$1" >> "%s/asked"\n' "$bin" > "$bin/xdg-open"
chmod 755 "$bin/xdg-open"
export PATH="$bin:$PATH"

picture() { import -window root "linux-$name$1.png"; }
click() { xdotool mousemove "$1" "$2" click 1; sleep 2; }
open() { kill -0 "$pid" 2> /dev/null; }

openbox > /dev/null 2>&1 &
"$@" > "linux-$name.log" 2>&1 &
pid=$!
for _ in $(seq 40); do open && ! xdotool search --onlyvisible --name '^PastaPlayer$' > /dev/null && sleep 1; done
sleep 12
picture ""
if open; then
  # A window with nothing in it has hardly any colours.
  colors=$(identify -format '%k' "linux-$name.png")
  echo "$name: $colors colours"
  [ "$colors" -gt 200 ] || problem "the window is empty"
  # Where things are in a window of the size it opens with: the setup's button, and Add a folder on its first page.
  next() { click 1309 766; sleep 2; }
  next
  picture -music
  click 372 605; sleep 3
  picture -folder
  if xdotool search --onlyvisible --name '^Choose a folder$' > /dev/null; then
    xdotool key Return; sleep 2
    ! xdotool search --onlyvisible --name '^Choose a folder$' > /dev/null || problem "the folder picker didn't take the folder"
  else problem "the folder picker didn't open"; fi
  open || problem "it closed by itself"
  # The rest of the setup. Its last page leaves by itself.
  for page in look layout lyrics devices done; do next; picture "-$page"; done
  sleep 9
  picture -home
  # More, Website. How far down that is depends on how the lines above it wrap.
  click 208 547
  for y in 414 438 390 462 366 486; do
    click 561 "$y"
    grep -q '^https://' "$bin/asked" 2> /dev/null && break
  done
  picture -more
  grep -q '^https://' "$bin/asked" 2> /dev/null || problem "the website didn't open"
  open || problem "it closed by itself"
  # Alt+F4 asks the same of it as the window's close button, wherever that is.
  xdotool key alt+F4
  for _ in $(seq 15); do open && sleep 1; done
  if open; then problem "closing the window didn't close it"; kill "$pid"; fi
  sleep 1
else problem "it didn't stay open"; fi
! grep -q "Exception in thread\|SegfaultHandler" "linux-$name.log" || problem "something went wrong in the app"
cat "linux-$name.log"
[ ${#problems[@]} = 0 ] || { printf '::error::%s\n' "${problems[@]/#/$name: }"; exit 1; }
echo "$name: all fine"
