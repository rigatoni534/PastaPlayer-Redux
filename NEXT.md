# What's next

Where things stand, and the steps for everything still to do. Tick things off as they get done, and
delete this file when it's empty.

## Where things stand

- Version **1.0.2** is out (1.0.0 with fixes for Linux, faster glass, and your own covers on Discord): the TV app, sync, playlists, audio outputs, Carbonara-Sync 2.0, full screen lyrics,
  Google Sans Flex, frosted glass, the PC's tray mini player, and a first Linux build.
- Sync and the TV app were tried on a Galaxy S21 Ultra and a Chromecast. What's left below is mostly trying the
  rest for real.

## On `main`, for the next release

- [x] Search no longer freezes the phone, and going back keeps pages as they were.
- [x] Share a song or its lyrics as a 4:3 picture or video (`share/`).
- [x] Try sharing on a real phone: the video is made through an unseen screen (`app/.../share/ShareExport.kt`).
- [x] Frosted glass with grain and a lit edge, a close button on the PC's mini player, notifications on PC (off by
      default), and more settings for Discord, the theme and Now Playing.
- [x] A macOS build in the release workflow (Apple silicon, carries its own Java). Its release notes should say that
      macOS stops it the first time: System Settings → Privacy & Security → Open Anyway.
- [x] TV: Back or the Home button leaves Now Playing, the statistics scroll smoothly (19 ms a frame on a Chromecast,
      53 before), and the shapes are a screensaver after two minutes on Home. Tried on the Chromecast as a test copy.

## House rules

- Everything goes to `main`: there is no Experimental app or branch any more.
- Don't release or bump the version until asked. A push to `main` always builds and tests, and publishes
  only if `appVersion` in `app/build.gradle.kts` isn't on the website yet. A release also needs
  `release-notes/v<version>.md`.
- Glow belongs in the lyrics and nowhere else.
- Don't change the Better Together (Cool Integrations) protocol: its names, keys and actions stay.
- The PC version compiles the phone's own source. A new file in `app/src/main/java` that talks to Android
  itself goes in `androidOnly` in `desktop/build.gradle.kts`, with a file of the same name in
  `desktop/src/main/kotlin`.
- No copyrighted songs or lyrics in the repo, and nothing trained on them in the app.

## Equalizer

- [x] PastaPlayer's own equalizer, on phones and PCs (`playback/Equalizer.kt`, Settings → Equalizer): the same filter on both, in
      `EqProcessor` on phones and in `PcSound` on PCs. Its settings aren't synced: they're for one device's speakers.
- [ ] A page for it on the TV, if anyone wants it: the sound already goes through it there, set flat.

## Discord on the phone

- [x] What's playing on the phone, on Discord, with Discord's own SDK (`app/src/discord`). Tried on a Galaxy S21 Ultra: Discord takes
      the song, pausing takes it off, and it goes on with the app swiped away.
- [ ] GitHub's build has no copy of the SDK (`app/libs/discord_partner_sdk.aar`; its terms keep it out of the repository), so
      what it builds has no Discord page. It needs a private place to get it from before the released app can have it.

## 1. Device sync: try it for real

The code is in `sync/`, `playlists/` and `playback/Outputs.kt`. Two devices in one test: `SyncTest`
(`desktop/src/test`, because Android's unit tests have no database or JSON).

- [x] Phone and TV on the same Wi-Fi: they find each other, pair, and share statistics.
- [x] The PC with the phone and the TV: pairing from the PC, statistics, and a song moved from the phone and back.
- [ ] The phone connecting to the PC, with the installed app. The PC's firewall asks the first time.
- [x] Update a phone that already has statistics: `listening.db` goes to version 2 in `PlayStore.onUpgrade`.
      The old one is kept as `listening.db.v1`.
- [ ] Android 17 asks for the local network permission (`ACCESS_LOCAL_NETWORK`) when sync is turned on.
- [ ] Bluetooth headphones in the player's output list, on a phone, switching mid-song.
- [ ] Playlists and statistics know a song by title, artist and length (`SongMatch.kt`), so changing a file's
      tags with another app makes playlists lose it. That's fine (decided). When PastaPlayer itself can edit a
      title or artist (it can't yet), that edit has to update the playlists and statistics too.
- [ ] Later, optional: Cast.

How it works, in case something has to change: a server on port 46580 that only answers while sync is on and the
app is open or playing (and ten minutes after, and while the TV plays songs from here). Pairing is a
six-digit code (SPEKE), and everything after that is signed and encrypted with a key only those two have.

## 2. Android TV app: try it for real

It's in `tv/`: the phone app's source with another activity and one screen. It plays the sound itself,
streaming songs from the paired device, and shows (and controls) what's playing there while it isn't. Its
statistics are sent to the others. With nothing on it says "Ready when you are" over Home's shapes, with how long
you've listened on all devices together; pressing that opens the full statistics (`TvStats.kt`). Going over to the lyrics with the remote
opens the app's full screen lyrics, and back closes them.

- [x] Pairing, streaming, the remote's buttons and lyrics on a real Chromecast. It's slow, so `Device.isTv` turns on
      cheaper drawing. Measure an optimized build: a debug one is much slower.
- [ ] The banner in the TV's launcher.
- [x] The phone has to stay awake while the TV plays its songs (`Sync.lending`), locked.
- [ ] Put a TV download on the website (the `pages` branch). The workflow puts `PastaPlayer-TV.apk` and `tv.json`
      there with every release, and `PastaPlayer-TV-<version>.apk` on the GitHub release. TVs only take
      files with that name, and phones skip them.

## 3. Loose ends

- [x] Full screen lyrics on a real phone: rotation and the system bars.
- [ ] The blurrier glass popups on a real phone. They were only looked at in the PC version. The strength is
      `PopupBlur` in `ui/glass/GlassComponents.kt`.
- [ ] Carbonara-Sync now finds words whose .lrc times are up to about 4 seconds off (it looks further around
      every line the first time). That was scored on the Pasta Collection only (`SCORE_KIND=pasta`), which is
      easy to hear, so score it on JamendoLyrics too (1.0.0 went out without that). Lines that are each off by themselves are still weak.
- [ ] Linux on ARM64: the workflow's `linux-arm64` job makes an .AppImage (since 1.0.1), a .deb and a .tar.gz with every release.
      There's no updater there: Settings opens the release's page. The first person to try 1.0.1 has GTK on their desktop, and
      it closed right as it opened: Java went for GTK's look, which isn't in the native app. Fixed in 1.0.2, along with "Add a
      folder", which closed it too. `.github/try-linux.sh` now opens it the way such a desktop does and uses both. Still to
      do: hear that it opens for them.
- [x] A PC version without Java inside (GraalVM Native Image): that's what's released since 1.0.0. The app on Java is
      only for working on it. New code or a new library that looks things up by name (reflection, JNI, JNA,
      resources) works there and not in the native app until it's in `desktop/native`, so try `:desktop:nativeApp` too.
