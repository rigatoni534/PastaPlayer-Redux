# PastaPlayer

A Material 3 Expressive music player for Android, built with Kotlin, Jetpack Compose and Google's
`material3` library. It's the sister app of [Pastaboard](https://github.com/rigatoni534/Pastaboard)
and shares its look: the same themes, liquid glass and seasonal snow.

**Website and download:** https://rigatoni534.github.io/PastaPlayer-Redux/ · Backup: [GitHub Releases](https://github.com/rigatoni534/PastaPlayer-Redux/releases)

**Current version: 0.6.3** (early preview). This is the `main` branch, the stable version of PastaPlayer.
New features are tried out first in [PastaPlayer Experimental](https://github.com/rigatoni534/PastaPlayer-Redux/tree/experimental),
on the `experimental` branch. The website lives on the [`pages`](https://github.com/rigatoni534/PastaPlayer-Redux/tree/pages) branch.

## What's in it so far

- **Library**: every song on the phone (read from Android's media library), sorted into Songs, Albums and
  Artists, with search. Album and artist pages with Play and Shuffle. Updates by itself when music is added.
- **Home**: Expressive shapes drifting and bouncing behind the page (like Pastaboard's), Shuffle all,
  recently added albums, Quick picks (a few songs to shuffle), your artists, and a few albums to rediscover.
- **Playback** (Media3): plays in the background with notification, lock-screen and headphone controls;
  pauses when headphones are unplugged. Shuffle, repeat all / one, Play next and Add to queue. The
  notification (and Samsung's Now Bar) shows the app's icon and name and has shuffle and repeat buttons too.
- **Lyrics**: synced line by line, read from the song file (MP3, FLAC, Ogg, M4A), `.lrc` files in a lyrics
  folder you choose (Android won't let music apps read them otherwise), or LRCLIB if you allow it. The line being sung fills in as it's sung and glows; the others shrink, dim and
  blur with distance; the list glides up in a wave; instrumental breaks show music notes with a wave running
  through them. Tap a line to jump to it. Plain lyrics scroll too.
- **Mini player and full player**: a mini player over the tabs (swipe to skip) and a full player coloured from
  the album cover, with a wavy seek bar and an Up next queue.
- **Follows your song**: the whole app's background is the playing song's album cover, blurred to fill the
  screen, or a gradient made from its colors (or off). The app's colors come from the cover too and change
  smoothly with the song. Both are in Settings → Song background.
- **More**: library stats, a sleep timer (15 min, 30 min, 1 hour or the end of the song, fading out gently),
  your phone's equalizer, a button to look for new music, and About with links to the website and source.
- **Look & feel** (from Pastaboard): light, dark or system; 24 one-tap themes; Material You wallpaper colors;
  a custom color with palette styles and contrast levels; pure black for OLED screens; any Google Font.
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
- **Cool Integrations**: tells Pastaboard (the keyboard) which song is playing, so it can take on the song's
  colors and share the song from its toolbar. Turn it on or off in Settings → Cool Integrations.
- **Snow** (December 1 – February 1): flakes follow your phone's tilt, pile up along the bottom, and fly when
  you shake it. The pile can be kept between visits.
- **In-app updates**: PastaPlayer checks the website for a newer version every time it opens, and GitHub
  Releases if the website can't be reached. It downloads the APK, checks its SHA-256 and installs it.

## Branches

| Branch | What it is |
|---|---|
| `main` | PastaPlayer, the stable app (`com.rigatoni534.pastaplayer`, versions like `1.2.0`) |
| `experimental` | PastaPlayer Experimental, its own app next to the stable one (`com.rigatoni534.pastaplayer.experimental`, versions `v1`, `v2`, …) |
| `pages` | The website (`index.html`) and the website downloads (`stuff/apks/`), served by GitHub Pages |

## Releasing

Downloads come from the website first and GitHub Releases second.

1. Bump `versionCode` and `appVersion` in `app/build.gradle.kts` and add `release-notes/<tag>.md`
   (the tiny fourth number, `tinyNumber`, never resets: it's only in the version when `showTiny` is true)
   (`v1.2.0` on `main`, `experimental-v3` on `experimental`).
2. Push it. The **Release** workflow runs by itself on every push to `main` or `experimental`: it always
   tests and builds, and when that version isn't on the website yet it signs the APK, then:
   - pushes it to the `pages` branch as `stuff/apks/stable.apk` (or `experimental.apk`) with a version file
     (`stable.json` / `experimental.json`) that the website and the app's updater read;
   - drafts a GitHub release with the same APK. Press **Publish** on GitHub when you're ready.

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
  MainActivity.kt   Tabs (Home / Library / More / Settings), glass tab bar, mini player, snow, update pop-up
  home/, library/, more/   The tabs
  music/            The music library (MediaStore scan, albums, artists) and shared song/album pieces
  playback/         The playback service (Media3 ExoPlayer + MediaSession) and the app's controller for it
  player/           Mini player, full player, Up next, album-cover colours
  settings/         Settings storage (DataStore) and the Settings screen
  extras/           Snowfall
  update/           In-app updates (website first, then GitHub Releases)
  ui/               Liquid glass, glass versions of the Material components, Smart Expressive,
                    predictive back, shapes
  ui/theme/         Material 3 Expressive theme, Ultra Expressive motion
release-notes/      Notes for each release, used by the release workflow
.github/workflows/  The release workflow
```

## Credits

- Icons: [Material Symbols](https://fonts.google.com/icons) (Rounded)
- Liquid glass: [Kyant's Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) (Apache 2.0)
- Color schemes: [MaterialKolor](https://github.com/jordond/MaterialKolor)
- Website: [MDUI](https://www.mdui.org) Material 3 web components
