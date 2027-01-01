# PastaPlayer

A Material 3 Expressive music player for Android, PC and TV, built with Kotlin, Jetpack Compose and Google's
`material3` library. It's the sister app of [Pastaboard](https://github.com/rigatoni534/Pastaboard)
and shares its look: the same themes, liquid glass and seasonal snow.

**Website and download:** https://rigatoni534.github.io/PastaPlayer-Redux/ · Backup: [GitHub Releases](https://github.com/rigatoni534/PastaPlayer-Redux/releases)

**Current version: 2.0.4**. This is the `main` branch. The website lives on the [`pages`](https://github.com/rigatoni534/PastaPlayer-Redux/tree/pages) branch.

## PastaPlayer for PC

The same app for Windows (and Linux and macOS), laid out for a wide 16:9 window: tabs down the side, what's up next beside
the pages, Settings in two panes, and the full player with the cover, controls, queue and lyrics side by side. Make the window
narrow and it's the phone's layout. The installer (`PastaPlayer-<version>.msi`) is with each
[GitHub release](https://github.com/rigatoni534/PastaPlayer-Redux/releases). There's one for Linux on ARM64 too
(`PastaPlayer-<version>-linux-arm64`): the `.AppImage` runs on any distribution (make it executable and open it), the `.deb` is for
Debian and Ubuntu, and the `.tar.gz` is the plain folder, which needs `libva` installed. For a Mac there's no download:
[build it on the Mac](#pastaplayer-for-mac), which is one line.

It plays your Music folder (add others in Settings → Player): MP3, FLAC, M4A, Ogg, Opus, WAV and more. Space plays and
pauses, Ctrl+←/→ skip, Ctrl+↑/↓ change the volume, F11 fills the screen, Esc goes back, and media keys work while it's
the window in front. Its title bar is its own, with the player's buttons in it; Shift and the close button put it in the
tray with the music still playing. The tray icon is there for as long as the app is open, and clicking it pops up a mini
player, with an arrow that opens the whole app.

Settings → Discord shows friends what you're listening to. Discord can't show the covers in your files, so they're
uploaded to [catbox.moe](https://catbox.moe), a public site; a song without one gets its cover from Apple's music search. Both
can be turned off, and so can PastaPlayer's icon in the corner.

## PastaPlayer for Mac

Paste this into Terminal. It gets the source, builds PastaPlayer, puts it in Applications and opens it. Nothing has to be
installed first (without Java 21 it keeps a copy of its own in `~/.pastaplayer-build`), and running it again updates the app.

```sh
d=$(mktemp -d) && curl -L https://github.com/rigatoni534/PastaPlayer-Redux/archive/refs/heads/main.tar.gz | tar xz -C "$d" && bash "$d"/PastaPlayer-Redux-main/build-mac.command
```

With the repository already cloned, run `./build-mac.command` in it.

## PastaPlayer for Android TV

A now playing screen for a TV or a Chromecast with Google TV: cover, progress and lyrics, worked with the remote. The first
time it shows a code to type into the phone or the PC. After that it shows what's playing there, and "Play here" moves the
music to the TV, which streams the songs from that device. Going over to the lyrics gives them the whole screen, and back
brings the player back. Back or Home leaves the player, with the music left as it is. Home left alone for two minutes
turns into a screensaver of just the shapes. With nothing playing, Home's shapes drift about behind how long you've listened, and pressing that
opens the full statistics. It has settings of its own, and a library of the music on your other devices, which it can play or save.

It's in [`tv`](tv) and is also made from the phone app's own source.

## How the PC version is made

It's in [`desktop`](desktop) and compiles the phone app's own source, so both always look and work the same; the few files
that talk to Android have counterparts there. Sound and tags are read with FFmpeg (LGPL). To run it from the source:
`./gradlew :desktop:run`.

What's released is a native app: [GraalVM](https://www.graalvm.org/) compiles all of it to machine code, so there's no Java
in it. The Mac's is the exception: GraalVM can't compile its windows, so it carries its own Java. `./gradlew :desktop:packageNative` makes that and its installer, in `desktop/build/native`. It takes GraalVM 25 (say
where with `GRAALVM_HOME`), Microsoft's C++ Build Tools on Windows, about 8 GB of free memory, and some minutes.
GraalVM only keeps what it sees being used, so what's looked up by name is listed for it:
[`Reachable.java`](desktop/native/Reachable.java) lists the libraries' native halves, and
`desktop/native/windows` is what its tracing agent wrote down while the app and its tests ran.

## Discord on the phone

Settings → Discord works on the phone too. It uses
[Discord's Social SDK](https://discord.com/developers/social-sdk), which hands the song to the Discord app on the same phone:
no signing in, and PastaPlayer never sees the account. It takes a 64-bit phone with Discord on it.

The SDK's terms don't let it be in this repository. To build with it, download the SDK for C++ from Discord's developer site and
put its `lib/release/discord_partner_sdk.aar` in `app/libs`. Without that file the app builds all the same, just without the
Discord page. The released app has it: the workflow gets the SDK from a draft release that's never published.

## What's in it so far

- **Library**: every song on the phone (read from Android's media library), sorted into Songs, Albums and
  Artists, with search. Album and artist pages with Play and Shuffle. Updates by itself when music is added.
  Several artists in one tag (`One; Two; Three`) are shown as "One, Two, and Three" and each get the song; the
  separators can be picked.
- **Playlists**: made in Library or from any song's menu, renamed, and put in order by dragging.
- **Your own layout**: Home, Now Playing, Lyrics, Library, Statistics and the TV's screens are made of blocks. The pencil moves,
  resizes and hides them. Presets save the whole setup, and share it as a file or a code.
- **Home**: Expressive shapes drifting and bouncing behind the page (like Pastaboard's), Shuffle all, your favorites, how long
  you've listened, recently added albums, your artists, and more blocks to add.
- **Favorites**: a heart on every device, a list of their own, and a shuffle that plays them more often, well spread out.
  Songs you keep skipping or keep picking get a suggestion.
- **Widgets** for the home screen: now playing, quick play, up next, statistics and a shape.
- **Playback** (Media3): plays in the background with notification, lock-screen and headphone controls;
  pauses when headphones are unplugged. Shuffle, repeat all / one, Play next and Add to queue. The
  notification (and Samsung's Now Bar) shows the app's icon and name and has shuffle and repeat buttons too.
- **Carbonara-Sync 3.0** (synced lyrics): read from the song file (MP3, FLAC, Ogg, M4A), `.lrc` files in a lyrics folder
  you choose (Android won't let music apps read them otherwise), or LRCLIB if you allow it. If a song's own lyrics aren't
  synced, it offers to find ones that are. PastaPlayer then listens to the song, on the phone, and finds where each word is
  really sung, fixing lyrics that run early or late, even by seconds, and putting lines that are each off by
  themselves closer to where they're sung. A small neural net knows what every sound of English sounds like, over
  music too, a dictionary knows how 122,000 words are said, and all the lyrics are laid over the whole song at once,
  so a badly timed line is kept in place by its neighbours and the sound. It goes on learning from the songs you
  play, and that never leaves the phone. Words fill syllable by syllable, held notes swell letter by letter, and the
  glow is as strong as the singer. Backing vocals (in brackets) are tracked and shown on their own, and it knows the chorus
  and duets (`v1:` / `v2:`). The other lines shrink, dim and blur with distance and scroll on behind the player's controls;
  breaks and the end of the song show slow music notes (so do ♪ signs in the lyrics). Tap a line to jump to it. With the lyrics closed, the line
  being sung shows over the album cover. Plain lyrics scroll too.
- **Full screen lyrics**: one line at a time, as big as it goes, with the phone on its side (or a PC's whole screen). They
  follow the song: PastaPlayer feels out its beat and how loud each part is, so quiet lines drift into focus, loud and fast
  ones slam down word by word, held notes wave letter by letter, choruses run past in outline behind the words, and light and
  sparks move with the kick drum. Words get what they mean: rain falls, hearts beat, things break, and the song's name is
  filled with its album cover.
- **Sync** (off until you turn it on, in Settings → Sync): pair your phone, PC and TV with a six-digit code and they share
  playlists, statistics, settings and what's playing, so you can carry on with a song on another one. It goes straight from
  one to the other over your own Wi-Fi, encrypted, with no account and no server in between. You pick what's shared.
- **Where it plays**: a button in the player moves the sound to another speaker, Bluetooth headphones, or a paired device, mid-song.
- **Mini player and full player**: a mini player over the tabs (swipe to skip) that grows into the full player, by tap or
  drag. The background swirls from album to album in the covers' colors, songs slide and spring in, buttons stretch and
  push each other aside when held (or under the mouse), and there's a squiggly seek bar (which can follow the song's tempo), a sleep timer
  and an Up next queue.
- **Follows your song**: the whole app's background is the playing song's album cover, blurred to fill the
  screen, or a gradient made from its colors (or off). The app's colors come from the cover too and change
  smoothly with the song. Both are in Settings → Song background.
- **Equalizer** (Settings → Equalizer): ten bands to drag, eleven presets, and your own to come back to.
  Each device keeps its own. Your phone's equalizer is there too.
- **More**: the app's info and updates, snow, synced lyrics for your whole library, a button to
  look for new music, and your statistics.
- **Statistics**: listening time by day, week, month and year, and your most played, most listened to and most skipped
  songs. Kept only on your phone, and on the devices you sync it with.
- **Look & feel** (from Pastaboard): light, dark or system; 24 one-tap themes; Material You wallpaper colors;
  a custom color with palette styles and contrast levels; pure black for OLED screens. The app comes in Google Sans
  Flex, with its own weight, width and roundness for every kind of text; any Google Font or the device's own can replace it.
  The mini player, the bars and other things that float over the page are frosted glass.
- **Liquid glass** (from Pastaboard): cards, bars, buttons and popups turn to glass that blurs and bends what's
  behind it, with a floating glass tab bar. Song lists, album tiles and the player's controls are glass too.
  Clarity, blur, refraction, rainbow edges and edge highlights can be tuned. **Faithful Liquid Glass** does it Apple's way:
  glass only for navigation and controls, songs and cards stay solid. **Where** picks the parts that turn to
  glass: Home, the other pages (and the shapes behind them), the tab bar and popups.
  Bending needs Android 13; blur needs Android 12.
- **Expressive**: every animation runs on Material 3 Expressive springs; pages spring in row by row; rows, tiles and buttons squish and
  change shape when pressed. Ultra Expressive (bouncier motion, bolder type), the secret ULTRAEXPRESSIVE
  (toggle it five times quickly), Smart Expressive (animations grow out of what you tapped), and Faithful
  Expressive (Material 3 Expressive by the book, none of the extras).
- **Better Together**: tells Pastaboard (the keyboard) which song is playing, so it can take on the song's colors and
  share the song from its toolbar (through Pastaboard's Cool Integrations). In Settings → Better Together.
- **The Pasta Collection**: the songs from the app's screenshots, for real: 13 originals with covers, seven of them with lyrics
  timed to the word. Settings → Player adds them to your Music folder (from [`songs`](songs)) and takes them out again.
- **Snow** (December 1 – February 1, in More): it falls in the player too and piles up on the album cover. Flakes follow your phone's tilt, pile up along the bottom, and fly when
  you shake it. The pile can be kept between visits.
- **In-app updates**: PastaPlayer checks the website for a newer version every time it opens, and GitHub
  Releases if the website can't be reached. It downloads the APK, checks its SHA-256 and installs it.

## Branches

| Branch | What it is |
|---|---|
| `main` | PastaPlayer, the stable app (`com.rigatoni534.pastaplayer`, versions like `1.2.0`) |
| `pages` | The website (`index.html`) and the website downloads (`stuff/apks/`), served by GitHub Pages |

## Releasing

Downloads come from the website first and GitHub Releases second.

1. Bump `versionCode` and `appVersion` in `app/build.gradle.kts` and add `release-notes/<tag>.md`
   (the tiny fourth number, `tinyNumber`, never resets: it's only in the version when `showTiny` is true)
   (`v1.2.0`, say).
2. Push it. The **Release** workflow runs by itself on every push to `main`: it always
   tests and builds, and when that version isn't on the website yet it signs the APK, then:
   - pushes it to the `pages` branch as `stuff/apks/stable.apk` with a version file
     (`stable.json`) that the website and the app's updater read, along with the TV app
     (`PastaPlayer-TV.apk` and `tv.json`);
   - drafts a GitHub release with the same APK, and the TV's next to it (`PastaPlayer-TV-<version>.apk`). Press **Publish** on GitHub when you're ready.

   It can still be run by hand from **Actions → Release → Run workflow**.

The workflow signs with the repository secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD` and `KEY_ALIAS`.
Updates only install over a build signed with the same key.

## Building from source

**Requirements**

- JDK 17 or newer (developed with JDK 21)
- Android SDK with the **Android 37.2** platform (`platforms;android-37.2`) and build-tools 37
- No separate Gradle install needed. The project includes the Gradle wrapper (Gradle 9.9.3)

Point the build at your SDK with `ANDROID_HOME` or a `local.properties` file (`sdk.dir=...`), then:

```sh
./gradlew assembleDebug      # debug build
./gradlew assembleRelease    # optimized build, unsigned
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

**Tech stack:** Kotlin 2.4, Jetpack Compose (BOM 2026.11.01), Material 3 Expressive, AGP 9.5, DataStore,
[MaterialKolor](https://github.com/jordond/MaterialKolor) for seed-color schemes,
[Kyant's Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) for liquid glass,
[Media3](https://developer.android.com/media/media3) (ExoPlayer and MediaSession) for playback, and
[Coil](https://coil-kt.github.io/coil/) for album art.

## Project layout

```
app/src/main/java/com/rigatoni534/pastaplayer/
  MainActivity.kt   Tabs (Home / Library / Settings / More), glass tab bar, mini player, snow, update pop-up
  home/, library/, more/   The tabs
  music/            The music library (MediaStore scan, albums, artists) and shared song/album pieces
  playlists/        Playlists: keeping, merging and showing them
  sync/             Pairing devices, the small server they talk over, and the Sync page
  playback/         The playback service (Media3 ExoPlayer + MediaSession) and the app's controller for it
  player/           Mini player, full player, Up next, sleep timer, album-cover colours
  settings/         Settings storage (DataStore) and the Settings screen
  lyrics/           Carbonara-Sync: finding and parsing lyrics, hearing the words in the song, and showing them
  stats/            Listening statistics (recorded on the phone) and their page
  integrations/     Better Together with Pastaboard
  extras/           Snowfall
  update/           In-app updates (website first, then GitHub Releases)
  ui/               Liquid glass, glass versions of the Material components, Smart Expressive,
                    predictive back, shapes
  ui/theme/         Material 3 Expressive theme, Ultra Expressive motion
desktop/            The PC version: counterparts for the files that talk to Android
tv/                 The Android TV app's one screen
training/           How Carbonara-Sync's net and dictionary were made (not part of the app)
release-notes/      Notes for each release, used by the release workflow
.github/workflows/  The release workflow
```

## Credits

- Icons: [Material Symbols](https://fonts.google.com/icons) (Rounded)
- Font: [Google Sans Flex](https://fonts.google.com/specimen/Google+Sans+Flex) (SIL Open Font License,
  [licence](app/src/main/resources/fonts/GoogleSansFlex-OFL.txt))
- Liquid glass: [Kyant's Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) (Apache 2.0)
- Color schemes: [MaterialKolor](https://github.com/jordond/MaterialKolor)
- Carbonara-Sync's dictionary: the [CMU Pronouncing Dictionary](https://github.com/cmusphinx/cmudict)
  ([licence](app/src/main/resources/carbonara/words-LICENSE.txt))
- Carbonara-Sync's net was taught with [LibriSpeech](https://www.openslr.org/12) (CC BY 4.0) read aloud over music from
  [MUSAN](https://www.openslr.org/17) (CC BY 4.0), and none of anyone's own songs
- Website: [MDUI](https://www.mdui.org) Material 3 web components
- macOS port & performance optimizations: [WeWaffles](https://github.com/WeWaffles)
- Material 3 Expressive frosted glass, live background & UI polish: eggdog
