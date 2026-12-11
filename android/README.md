# Lyrically — Android app

A native music player for Android, built with Kotlin, Jetpack Compose and Media3
(ExoPlayer). Everything runs on-device; there are no servers, no accounts to
create and no tracking.

**Download:** grab `Lyrically-v*.apk` from
[GitHub Releases](https://github.com/keithernator/Lyrically-perfected/releases),
allow "install unknown apps" for your browser/file manager, install, and open.
The release channel builds a **debug-key signed** APK by default (fine for
sideloading), so no signing setup is needed.

## Features

**Player** — full-screen player sheet (tap the mini-player), swipeable queue,
lock-screen/notification controls, gapless-ish transitions via Media3.

**Library & offline** — any result can be saved for offline playback
(`filesDir/offline/`), demo catalog bundled as app assets. The **Library** tab
groups *On this phone* (auto-scanned from the device via MediaStore),
*Saved offline* and *Demo & streaming*, with a featured tile per source and
sort options (featured / A–Z / newest). Tapping the song art shows **lyrics**:
bundled lyrics for the demo tracks and live lyrics from the free LRCLIB API
for anything else.

**Online search** — four backends:
- **Audius**: full-length Creative-Commons-ish catalog (no key needed)
- **iTunes**: 30-second previews + Apple Music deep links (no key needed)
- **Spotify**: official Web API search with 30s previews where available and
  deep links to the Spotify app — you supply a (free) *client id/secret*
- **YouTube**: search + one-tap deep link into the YouTube app — you supply a
  (free) *YouTube Data API v3 key*

**Accounts, history, recommendations** — register/log in (stored locally with
salted hashes), a timestamped play history, a **Continue listening** row, and
**For you** recommendations computed from what you actually play. Trending
suggestions come from Audius (all-time) and YouTube charts (when keyed).

**Playlists** — create playlists, add songs from the player sheet, remove
songs, play the whole list.

**Design** — the ArchiveTune-inspired look: warm dark maroon palette (blush
light theme optional), overlapping carousel + rows, floating mini-player pill,
animated splash intro, and the `•••` dropdown menu (profile, New releases,
News from Developers, History, Settings).

**Settings** — pick any photo from your device to use as a **blurry,
transparent background** (blur is done on-device with a fast
downscale/upscale approximation, with an opacity slider); dark theme and
reduce-motion toggles; API key management; permission requests for local
scanning and notifications.

## Bug log (v0.2.0 audit)

| Bug | Root cause | Fix |
|---|---|---|
| Search results vanished after rotating the phone | Search text/filter/results were held in plain `remember`, which Compose drops on configuration changes | State moved to a process-scoped `SearchStateHolder` that survives rotation and process re-creation of the UI tree |
| Crash when a search returned the same track twice | `LazyColumn` keys trusted external API ids to be globally unique; a duplicate id breaks Compose item identity | Results are deduplicated (`distinctBy`) before rendering, and keys are namespaced per list |
| Offline songs showed a blank cover | The downloader saved only the audio file; the artwork lookup fell through to the remote URL | Downloader now also saves `<id>.art`, and the player prefers the local file |
| Installed web app kept showing an old UI after updates | `sw.js` served the cached app shell before consulting the network (stale-while-revalidate on navigations) | Navigations are now network-first, falling back to cache offline |

## YouTube API key

Create a project at <https://console.cloud.google.com/>, enable
**YouTube Data API v3**, create an API key, then paste it into
**Settings → Integrations** inside the app. The key is stored on-device only
(SharedPreferences) — never committed here. Results open in the YouTube app;
the app does not download video/audio (YouTube ToS).

## Spotify API key

Create an app at <https://developer.spotify.com/dashboard> (free), copy the
*client id* and *client secret* into **Settings → Integrations**. The app uses
the official client-credentials flow; previews play where Spotify provides
them, otherwise the app deep-links into Spotify.

## Local song scanning

Library → "Scan this device" (or the automatic scan on first open) searches
the phone's shared audio via MediaStore. On Android 13+ the app requests
`READ_MEDIA_AUDIO`; on Android 6–12 it requests `READ_EXTERNAL_STORAGE`.
Grant the permission in the dialog or in system settings to see your own
songs. Songs are never uploaded anywhere.

## Release signing

The release channel builds a **debug-key signed** APK by default (fine for
sideloading). To ship a properly signed build, push a `release.keystore`
(base64) as the repo secret `LYRICALLY_KEYSTORE_B64` plus
`LYRICALLY_KEYSTORE_PASSWORD`, `LYRICALLY_KEY_ALIAS`, `LYRICALLY_KEY_PASSWORD`.
The workflow copies the keystore into `android/release.keystore` when the
secret is present. If any of those is missing, the debug key is used instead.

## Build instructions

1. Install Android Studio (or JDK 17 + Android SDK 35 + Gradle 8.x).
2. Open the `android/` folder and let Gradle sync.
3. Run `gradle assembleDebug` for a debug APK, or `gradle assembleRelease`.
   The app's sample music/cover assets come from `../assets` (generated with
   `tools/generate_audio.py`).

## Requirements

- Android 7.0 (Nougat, API 24) or higher
- ~25 MB of storage for the APK
- Internet only for search, streaming and lyrics (playback works fully offline)
