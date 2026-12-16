# News18 Bihar Jharkhand – Live TV Launcher (Android TV / Google TV)

One screen, one big red **WATCH LIVE TV** button. Press **OK** on the remote and the YouTube app opens the
**currently running live broadcast** of the official channel
<https://www.youtube.com/@news18biharjharkhand> – or, if live status cannot be *proven*, the screen says

> **NEWS18 LIVE IS CURRENTLY UNAVAILABLE**

and nothing is opened. Recorded footage is never substituted.

* Application ID: `com.example.news18tv` · Java · minSdk 21 · targetSdk 34 · only permission: `INTERNET`
* No login. No ads. No analytics. One external service: the official YouTube Data API v3.

> **Read [TESTING.md](TESTING.md) first.** It states exactly what has and has not been tested. The APK could not
> be built or run in the environment this project was written in; the GitHub Action builds it for you.

---

## How "live-only" is enforced

The app never stores a video id and never trusts a title. On **every** app start, every return from YouTube,
every 5 minutes while the screen is open, and **every press of the button**, it runs a fresh verification:

1. `channels.list?forHandle=@news18biharjharkhand` → channel id. The handle must resolve to exactly that channel
   (and to your pinned channel id, if you set one). Otherwise → unavailable.
2. `playlistItems.list` on that channel's uploads playlist (1 quota unit) → recent video ids. If none of them is
   live, fall back to `search.list?eventType=live&channelId=…` (100 units). Search results are only *candidates*.
3. `videos.list` (`snippet, liveStreamingDetails, status, contentDetails`) for every candidate. A video passes
   **only if all of these hold**:

| Rule | Rejects |
|---|---|
| `snippet.channelId` equals the verified official channel | re-streams / look-alike channels |
| has `liveStreamingDetails` | ordinary uploads, Shorts, clips |
| **no** `actualEndTime` | recordings of finished streams (even if still flagged "live") |
| `liveBroadcastContent == "live"` | recordings (`none`), scheduled (`upcoming`) |
| has `actualStartTime` | streams that never really started |
| `privacyStatus == "public"` | private / unlisted |
| duration is `P0D` (no fixed length) | pre-recorded **Premieres** (see "Premiere guard") |

4. If several streams pass, the **longest-running** one is chosen (the 24×7 feed started long before any
   special-event stream), ties broken by audience size.
5. Only then is `https://www.youtube.com/watch?v=<id>` opened, preferably in `com.google.android.youtube.tv`.

Anything else – no internet, API error, quota used up, bad key, wrong channel, garbage response, exception –
ends in the unavailable state. The result type makes it impossible to carry a video id unless the status is `LIVE`.

**Handled states:** internet disconnected · YouTube app missing · stream ended (re-verified on every check) ·
stream unavailable · API errors / quota · wrong or unconfirmable channel · missing API key.

### Honest limits
* **Race window.** Verification happens a moment *before* YouTube opens. If a stream ended in those
  ~1–2 seconds, YouTube could show its recording. This cannot be eliminated from outside the YouTube app; the
  window is kept as small as possible (verification runs when you press OK, not earlier).
* **"Live" means what YouTube's API says.** The app trusts YouTube's own live flags plus the rules above.
* **Premiere guard** relies on running streams reporting duration `P0D`. If your real stream is wrongly rejected,
  rebuild with the repository **variable** `NEWS18_STRICT_DURATION` set to `false` (Settings → Secrets and variables →
  Actions → Variables; locally: `news18.strict.duration=false` in `local.properties`). This re-allows Premieres.
* **24×7 feed choice** is a heuristic (longest-running live stream). If the channel runs several simultaneous live
  streams, the oldest wins.

---

## Do I need an API key? Yes – YouTube Data API v3 (free)

Checking "is this really live?" reliably and legitimately requires the official API; scraping pages is fragile and
against YouTube's terms, so it is not used.

1. Go to <https://console.cloud.google.com/> → create a project.
2. **APIs & Services → Library → "YouTube Data API v3" → Enable.**
3. **APIs & Services → Credentials → Create credentials → API key.**
4. **Restrict the key** (important, see below):
   * *API restrictions* → **YouTube Data API v3** only.
   * *Application restrictions* → **Android apps** → add package `com.example.news18tv` and the **SHA-1**
     of your signing certificate (the workflow prints it in the run summary; or
     `keytool -list -v -keystore release.keystore`).
5. Add the key as the GitHub secret **`NEWS18_YT_API_KEY`** (never commit it).

**Quota:** default 10,000 units/day. A normal check costs ~3 units. If the stream is *off air*, each check also does
the 100-unit search, so an idle screen costs ≤ ~103 units per 5 minutes while it is open (~5,000 units for 4 hours).

**Where the key lives:** it is read from the environment variable `NEWS18_YT_API_KEY` (CI) or from the git-ignored
`local.properties` (local builds, see `local.properties.example`) and compiled into the APK. It is not in the source.
Be aware that *any* key inside an APK can be extracted by someone who has the APK – that is why you restrict it to
the YouTube API and to your app's package + certificate, and why the GitHub repository should be **private** (CI
artifacts of public repositories can be downloaded by anyone logged in to GitHub).

Optional hardening: set the repository **variable** `NEWS18_CHANNEL_ID` (or `news18.channel.id` locally) to the channel's `UC…` id (YouTube channel →
About → Share → Copy channel ID). The app then refuses any handle that resolves to a different channel.

---

## Build the APK with GitHub Actions (no Android Studio needed)

1. Create a **private** GitHub repository and push this folder to `main`.
2. Create a release keystore once (any computer with Java):
   ```
   keytool -genkeypair -v -keystore release.keystore -alias news18 -keyalg RSA -keysize 2048 -validity 10000
   base64 -w0 release.keystore      # macOS: base64 -i release.keystore
   ```
   Keep `release.keystore` safe: losing it means you cannot update the installed app (you can still reinstall).
3. Repository → **Settings → Secrets and variables → Actions → New repository secret**:

   | Secret | Value |
   |---|---|
   | `NEWS18_YT_API_KEY` | your YouTube API key |
   | `KEYSTORE_BASE64` | the base64 text from step 2 |
   | `KEYSTORE_PASSWORD` | keystore password |
   | `KEY_ALIAS` | `news18` |
   | `KEY_PASSWORD` | key password |

4. **Actions → "Build Android TV APK" → Run workflow.** It runs the unit tests, builds the signed release APK,
   prints its certificate SHA-1 in the run summary (add it to the key restriction), and uploads
   **`News18-Bihar-Jharkhand-Live.apk`** as an artifact. Pushing a tag like `v1.0.0` also attaches it to a Release.

Without the keystore secrets the workflow still builds, signed with a temporary debug key, and prints a warning.
Without the API key the APK builds but will always show "unavailable" (by design).

## Build locally (Android Studio)
Open the folder in Android Studio (JDK 17), copy `local.properties.example` to `local.properties`, add your key,
and run. Or: `./gradlew :app:testDebugUnitTest :app:assembleRelease`.

---

## Install on a Sony Bravia (Google TV)

You are "sideloading" an app, so the TV must allow it. Menu names vary slightly by model/software version.

**Method A – USB stick (simplest, no computer tools)**
1. Download `News18-Bihar-Jharkhand-Live.apk` and copy it to a USB stick. Plug it into the TV.
2. On the TV install a file manager from the Play Store (e.g. *File Commander* or *X-plore*).
3. Settings → **Privacy** (or *Device Preferences → Security & restrictions*) → **Install unknown apps** → allow
   the file manager.
4. Open the file manager → USB stick → select the APK → **Install**.

**Method B – from an Android phone:** install *Send Files to TV* on phone and TV (same Wi-Fi), allow it under
*Install unknown apps*, send the APK, install it.

**Method C – ADB (for technical helpers):** TV Settings → System → About → tap **Build** 7 times → Developer options →
enable **USB debugging / Network debugging**. Then on a computer: `adb connect <tv-ip>:5555` and
`adb install News18-Bihar-Jharkhand-Live.apk`.

Then: open **Apps** on the Google TV home screen → **News18 Bihar Jharkhand Live**. Tip: long-press the app on the
home screen to move it to the first position, so your parents find it immediately. Make sure the **YouTube** app
is installed on the TV.

**Using it:** the red button is already selected. Press **OK**. A blinking red **LIVE** dot = verified live.
"NEWS18 LIVE IS CURRENTLY UNAVAILABLE" = nothing is opened; press OK to check again.

## Project layout
```
app/src/main/java/com/example/news18tv/
  LiveRules.java        – the strict per-video live test        (pure Java, unit-tested)
  LiveVerifier.java     – channel check + discovery + ranking     (pure Java, unit-tested)
  LiveCheckResult.java  – result type; videoId only when LIVE     (pure Java, unit-tested)
  UiModel.java          – on-screen wording per state             (pure Java, unit-tested)
  YouTubeHttpTransport  – the only network code (YouTube Data API v3 over HTTPS)
  YouTubeLauncher       – opens a verified id in the YouTube TV app
  MainActivity          – the single TV screen
app/src/test/…          – 39 JUnit tests with simulated API responses
.github/workflows/build.yml
```
Branding note: the screen uses its own "NEWS18 / BIHAR JHARKHAND" typography, not the broadcaster's logo. If you
have the right to use the official logo, add it as a drawable and reference it in `activity_main.xml`.
