# Lyrically — Android app

A native music player for Android, built with Kotlin, Jetpack Compose and Media3
(ExoPlayer). Everything runs on-device; there are no servers, no tracking.

**Download:** grab `Lyrically-v*.apk` from
[GitHub Releases](https://github.com/keithernator/Lyrically-perfected/releases),
allow "install unknown apps" for your browser/file manager, install, and open.
Release APKs are signed with the permanent key committed at `android/release.keystore`
(PKCS12, alias `lyrically`, password `lyrically-release` — this repository is public,
so the password is public too; it exists only so every CI build carries the **same
signature**, which is what lets the in-app updater install updates over the installed
app). v0.19.0 switched to this key — installs older than v0.19.0 must be uninstalled
once by hand because Android refuses to replace a differently-signed app.

## In-app updates

From v0.19.0 the app updates itself: it checks this repository's latest GitHub release
on launch and roughly every 6 hours (WorkManager), and when a newer version exists it
posts an **"update now or later"** notification. *Update now* downloads the APK with
the system DownloadManager and launches the package installer automatically (Android
always shows its own single install confirmation, and asks once to allow installs from
Lyrically); *Later* snoozes it for a day. Settings → App updates has the on/off switch,
the installed version and a *Check now* button.

## Features

**Player** — full-screen player sheet (tap the mini-player), swipeable queue,
lock-screen/notification controls, **synced lyrics on every song** (tap the
song art): the current line glows, scales up and scrolls automatically — and
the glow **lights each letter smoothly, karaoke-style, as the singer sings
it** (word-accurate where word timings exist), with a little star that flies
across the line leaving a broken glowing trail that forms behind it and
slowly fades away like stardust — its halo, ring and sparks
**pulse on the beat** with the timed lyrics' word onsets. The **Source ▾
picker** opens a side-by-side comparison of every provider's lyrics for the
current song: timed sources follow the singer line by line, plain-text ones
don't — tap *Use these lyrics* and the pick is remembered for that song.
Tapping a song **plays it immediately**, and songs that won't play are
automatically removed from the queue.

**Library & offline** — any result can be saved for offline playback
(`filesDir/offline/`), demo catalog bundled as app assets. The **Library** tab
groups *On this phone* (auto-scanned via MediaStore), *Saved offline* and
*Demo & streaming*, with sort options. Tap the art in the player for lyrics.

**Track actions** — long-press any track (or *More* in the player) for the
action sheet: start radio, add to playlist, download, copy link, and **Go to**
— **View artist** (songs + albums), **View album**, and **Details** (full
metadata).

**Online search** — four backends, with **recent searches** (tap to re-run,
✕ to remove) and a **Play all** button:
- **Audius**: full-length independent catalog (no key needed)
- **iTunes**: 30-second previews + Apple Music deep links (no key needed)
- **Spotify**: official Web API search with 30s previews where available and
  deep links to the Spotify app — you supply a (free) *client id/secret*
- **YouTube**: plays **inside the app** — search, stream the audio, save it
  offline — via the open-source [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor).
  No API key needed. **Search queries YouTube Music first**, so results are
  actual songs (Songs shelf, top result, music videos) — not random videos;
  the plain-YouTube fallback keeps only results that look like real music.
  (An optional YouTube Data API key in Settings additionally
  enables the YouTube charts row under Trending.)

**Accounts, history, recommendations** — register/log in (stored locally with
salted hashes, or via Firebase — see below), timestamped play history,
**Continue listening**, **For you** recommendations, **Playlists**.

**Lyrics providers** — Settings → Lyrics → "Enabled providers" (like the
reference design): BetterLyrics, BetterLyrics Portato, YouLyPlus, Binimum,
lrc.red, LrcLib, KuGou, Megalobiz, **AZLyrics**, SimpMusic, YouTube captions
and **YouTube Music** (official-audio match + captions — works for any track
source). All enabled providers are queried in parallel; the first good
result wins. LRC and TTML timings are kept so lyrics highlight line by line.

**Forced alignment & transcription (bring your own key)** — paste your own
ElevenLabs or OpenAI-compatible Whisper API key in Settings → Integrations.
When lyrics have no timestamps, Lyrically **force-aligns** the source's text
to the audio's word timings (engine picked in Settings → Lyrics: ElevenLabs
Scribe, Whisper, or off) so the highlight follows the words instead of an
estimate; when no provider has lyrics at all, the engine transcribes
**word-timed lyrics** outright. Aligned timings are saved per song, so your
credits are spent once. A per-song **timing offset** (−300…+300 ms, in the
lyrics panel) nudges sources whose timestamps run early or late. ⚠️ Alignment
uses **your** engine credits (per audio minute); the audio is sent only to the
engine's API with your key. The implementations are clean-room clients for
each service's public API. Settings → Lyrics also offers a **default
language** with the translation shown underneath each original line (MyMemory
machine translation, cached on-device).

**Design** — deep ocean-blue theme (dark navy, cyan, blue, white — light theme
on white optional), **wave logo** and a splash intro where a cyan wave rushes
in, **gradient background derived from the current song's cover art**
(vibrant + dark-muted colors via Palette, soft top glow — kept from v0.4),
overlapping carousel + rows, floating mini-player pill, `•••` dropdown menu
(profile, New releases, News from Developers, History, Settings). The UI
auto-scales to the phone's width so nothing looks oversized or oddly small.

**Settings** — blurry transparent photo background (on-device blur
approximation + opacity slider), dark theme, reduce-motion, API keys,
lyrics providers, cloud sync.

## ⚠️ YouTube: terms of service & copyright

The YouTube integration streams (and can save) audio from YouTube outside the
official apps. **This violates YouTube's Terms of Service**, and depending on
your country and what you play, it may also implicate copyright law. The
feature is provided for the app owner's **personal use** (like NewPipe itself);
you are responsible for how you use it. If you prefer the compliant path,
YouTube results can still be opened in the YouTube app from the player sheet.

The lyrics providers that read public pages (AZLyrics, Genius) likewise
prohibit third-party use in their terms; those providers are for the app
owner's personal reference only.

## Firebase (optional)

The app is fully local out of the box. To add **cloud accounts + sync**:

1. Create a project at <https://console.firebase.google.com/> and add an
   Android app with package name `com.lyrically.player`.
2. Download the generated **`google-services.json`** into `android/app/`.
3. Enable **Authentication → Email/Password** and **Cloud Firestore**.

The build applies the google-services plugin only when that file exists, and
the app switches automatically: sign in on the Account tab with an email to use
Firebase Auth; playlists and history then sync to Firestore
(`users/{uid}/state/library`) and follow you across devices. Without the file,
everything stays on-device exactly as before. No keys are ever committed here.

## Lyrics provider notes

| Provider | Source | Notes |
|---|---|---|
| BetterLyrics | `lyrics-api.boidu.dev/getLyrics` | TTML/JSON |
| BetterLyrics Portato | `lyrics-api.boidu.dev/qq/getLyrics` | QQ Music timings |
| YouLyPlus | `lyricsplus.binimum.org` (+4 mirrors) | LRC/TTML |
| Binimum | `lyrics-api.binimum.org` | syllable/line TTML |
| lrc.red | `lrc.red/search.json`, `/s/{isrc}.lrc` | ISRC-precise |
| LrcLib | `lrclib.net/api` | synced + plain |
| KuGou | `lyrics.kugou.com` search/download | base64 LRC |
| Megalobiz | `megalobiz.com` search + page scrape | LRC |
| AZLyrics | `azlyrics.com/lyrics/{artist}/{song}.html` | untimed fallback |
| Genius | `genius.com` search + lyric containers | untimed fallback |
| SimpMusic | `api-lyrics.simpmusic.org/v1/{videoId}` | word timings |
| YouTube Music | music.youtube.com match + captions | any track source |
| YouTube captions | NewPipe Extractor subtitles | manual > auto |

These are community services; they can change or disappear. The engine treats
every provider as best-effort and falls through to the next one.

## Bug log

| Bug | Root cause | Fix |
|---|---|---|
| Search results vanished after rotating the phone | Search state held in plain `remember`, dropped on configuration changes | Process-scoped `SearchStateHolder` |
| "Lyrics not found" showed up intermittently for songs that do have lyrics | A single provider race with no retry — one flaky network wave surfaced as a permanent failure | The race now retries once before giving up, results are cached for the session ("not found" self-heals after 2 minutes), and concurrent requests share one fetch |
| Songs stopped playing (v0.11.0) even with lyrics loaded | The queue filter dropped every track whose stream wasn't resolved yet, and the lyrics gate could strand playback paused | The filter is gone (broken songs are dropped at play time instead); the gate plays instantly when lyrics are already in memory and always resumes after loading |
| Tapping a song did nothing at all (still in v0.12.0) | Playback waited for **every** song's stream to resolve before starting (one slow lookup blocked everything), and a not-yet-bound media controller silently dropped the play request | The tapped song resolves alone (12 s bound) and starts immediately; the rest of the queue resolves in the background; the controller gets up to 8 s to bind first |
| Song stuck paused at 0:00 with garbage time "2296:21" (v0.11–v0.12) | The "wait for lyrics before playing" gate could leave a ready song paused forever, and player times in milliseconds were printed by a seconds formatter (137,781 ms → "2296:21") | The gate is **removed entirely** — tap = play, always; the timer now formats milliseconds correctly |
| Song still wouldn't play (v0.11–v0.13) | Full play-chain inspection found four silent failure points: audio-focus arbitration could leave the player "ready but suppressed" (loaded song, frozen 0:00, no audio, no error), a tap during session binding captured a stale null controller and waited 8 s then dropped silently, a track whose stream lookup failed was queued with an empty URI and stalled at 0:00, and all of these failed with no user feedback | Focus handling is off (this app decides when its music plays); the bind-wait reads the live controller; a track with no resolved audio is never queued and tapping it says why; YouTube streams have two independent resolvers (NewPipe extractor + youtubei player endpoint fallback) |
| Song still wouldn't play, and nothing said why (v0.14.0) | The tap reached `prepare()`+`play()` with a real stream URL, so the failure was downstream: (a) the audio path was wrapped by the custom beat-tap audio sink, and (b) the YouTube stream URLs (ANDROID-client) were fetched with a default player user agent that can draw 403s — and `onPlayerError` dropped failed songs **silently** | The audio path is stock media3 (the beat tap is gone; the star pulses with the lyric word onsets instead); every request sends a YouTube-compatible identity; every `onPlayerError` shows its exact error code, and a watchdog reports the player state if starting fails |
| Lyrics showed but never followed the song (v0.14.x) | When every timed provider missed for a song, the fallback text was plain/untimed — there was no line timing to follow, and the UI didn't say so or offer a way to switch sources | The Source ▾ picker compares every provider's lyrics side by side with "⏱ follows / plain text" badges, the chosen source is remembered per song, absurd timestamps are demoted to untimed, and untimed results are labeled "plain text" in the panel |
| Crash when a search returned the same track twice | `LazyColumn` keys trusted external API ids to be unique | Deduplicate results before rendering |
| Offline songs showed a blank cover | Downloader saved only audio | Artwork saved too and preferred locally |
| Web app kept showing an old UI after updates | Service worker served the cached shell first | Network-first navigations |
| v0.3.0: build failed at `checkDebugDuplicateClasses` | `protobuf-javalite` 4.x (NewPipe) now bundles the well-known types that Firestore's `protolite-well-known-types` also ships | Exclude `protolite-well-known-types` — the javalite 4.x classes are drop-in replacements |
| v0.4.0: lyrics showed but never highlighted in time | v0.3.0 stripped `[mm:ss]` timestamps when fetching, so there was nothing to sync against | Keep raw LRC/TTML and parse to `LyricLine(timeMs, text, sub)`; timed lines win over plain ones |
| v0.4.0: lag / stutter when playing | JSON stores were read synchronously during composition on every play, and cover art was decoded at full resolution | Load stores on `Dispatchers.IO` into state; decode Coil/asset images at display size (384 px) with `inSampleSize` |
| v0.4.1: translation sub-line showed "INVALID LANGUAGE PAIR SPECIFIED…" | MyMemory needs **both** languages in `langpair` (no auto-detect) and returns errors as HTTP 200 with the message inside `responseData.translatedText`; the code sent an empty source and trusted any body | Detect source from the writing system (Hangul→ko, kana→ja, Han→zh, Cyrillic→ru, …), map `fil`→`tl`, skip same-language lines, require body `responseStatus == 200`, reject error/quota strings, and validate cached values |
| v0.4.1: lyrics panel showed raw JSON (`[{"time":7506,…}]`) | YouLyPlus answers with line-JSON (`time`/`duration`/`text`) which the parser treated as plain text, and `unwrapJsonText` could collapse an array to its first line | Parse line-JSON payloads (top-level arrays and `data`/`lines`/`lyrics` wrappers, SimpMusic `words` arrays, sub/romanization fields) into timed `LyricLine`s; keep line entries intact for the parser |
| v0.5.0: stutter with lyrics open / idle battery drain | the 250 ms position tick recomposed the whole lyrics list, equalizer bars and the vinyl rotation ran animation clocks even while paused, and the photo background decoded at full resolution | scope the tick to the active-line index only (the list recomposes at line changes), run animation clocks only while playing, decode the photo at display size |
| v0.6.0: scrolling lists felt laggy | every row animated with two state animations, kept a hover-state subscription alive, cast a card shadow (overdraw), crossfaded its artwork and re-decoded bundled covers on every scroll-in | one tween per row reveal, drop hover/shadow/crossfade, cache decoded art in an LRU, wire the press-scale interaction properly (it never fired before) |

## Release signing

The release channel builds a **debug-key signed** APK by default (fine for
sideloading). To ship a properly signed build, push a `release.keystore`
(base64) as the repo secret `LYRICALLY_KEYSTORE_B64` plus
`LYRICALLY_KEYSTORE_PASSWORD`, `LYRICALLY_KEY_ALIAS`, `LYRICALLY_KEY_PASSWORD`.

## Build instructions

1. Install Android Studio (or JDK 17 + Android SDK 35 + Gradle 8.x).
2. Open the `android/` folder and let Gradle sync.
3. Run `gradle assembleDebug` for a debug APK, or `gradle assembleRelease`.
   Sample music/cover assets come from `../assets`. The YouTube stack resolves
   through JitPack (NewPipe Extractor); Firebase resolves through Google Maven.

## Requirements

- Android 7.0 (Nougat, API 24) or higher
- ~25 MB of storage for the APK
- Internet for search, streaming, lyrics and cloud sync (playback and saved
  songs work fully offline)
