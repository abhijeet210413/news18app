# Testing status – what was and was NOT actually done

Environment used to write this project: a Linux sandbox with JDK 21 and JUnit, **no Android SDK, no device or
emulator, and no access to YouTube / googleapis.com / Google Maven** (blocked by the sandbox network policy).
Therefore nothing below that needs a real YouTube response, a TV, or an Android build has been performed.

## The six required checks

| # | Check | Result | What exactly was done |
|---|---|---|---|
| 1 | Active official livestream is detected | **Simulated only – passed.** Real YouTube: **NOT PERFORMED** | Unit tests feed API-shaped JSON for a genuine live stream (via uploads path and via search fallback) and assert `LIVE` + the right id. No real YouTube call was possible. |
| 2 | Old recorded video is rejected | **Simulated only – passed.** Real YouTube: **NOT PERFORMED** | Past broadcast (`liveBroadcastContent=none`, has `actualEndTime`, title says "LIVE") and a broadcast wrongly flagged `live` but with an end time are both rejected. |
| 3 | Ordinary uploaded video is rejected | **Simulated only – passed.** Real YouTube: **NOT PERFORMED** | Normal upload (no `liveStreamingDetails`), including one titled "LIVE LIVE LIVE" and one mislabelled `live`, is rejected. |
| 4 | Unavailable livestream shows the unavailable message | **Logic passed (simulated). On-screen rendering: NOT PERFORMED** | Test asserts every non-LIVE state yields exactly `NEWS18 LIVE IS CURRENTLY UNAVAILABLE` in `UiModel` and that no video id is ever returned. Nobody has looked at the real screen. |
| 5 | Remote control operates the interface | **NOT PERFORMED** | No TV/emulator. By design: one focusable `Button` with initial focus; OK/D-pad-centre triggers `onClick`. Needs a real check. |
| 6 | YouTube opens the correct live broadcast | **NOT PERFORMED** | Needs a TV with the YouTube app and a real key. |

## What was actually run
* `LiveVerifierTest` + `LiveRulesTest`: **39 JUnit tests, all passing** (JDK 21, Gson 2.10, JUnit 4.13.2) on the
  pure-Java core (`LiveRules`, `LiveVerifier`, `LiveCheckResult`, `UiModel`, `VideoIds`).
  They also cover: upcoming, other-channel, private/unlisted, Premiere (fixed duration), malformed items,
  preferring the 24×7 feed over a later event, a stream that ends between checks (nothing remembered),
  no internet, dropped connection, HTTP 500, invalid key, quota exceeded, garbage/captive-portal responses,
  uploads-path failure with search fallback, both paths failing, unknown handle, pinned-channel mismatch.
* **Mutation check:** each safety rule (end-time, channel, live-details, upcoming, privacy, duration,
  broadcast flag, 24×7 choice) was deliberately broken on a scratch copy; the tests failed every time.
* The Android-facing Java (`MainActivity`, `YouTubeHttpTransport`, `YouTubeLauncher`, `AppSigning`) was compiled
  only against **hand-written stand-ins** for the Android classes. That catches typos in this code, **not**
  mistakes in how the real Android SDK is used.
* All XML files parse; all `@drawable/@color/@string/@style/@id` and `R.*` references resolve; the workflow
  YAML parses.

## What is NOT verified
* That the Gradle/Android project builds (the first GitHub Actions run is the first real build; if it fails,
  send me the log and I will fix it).
* That YouTube's real API responses match the shapes assumed by the tests, in particular that a running stream
  reports duration `P0D` (the Premiere guard; switch it off with the `NEWS18_STRICT_DURATION=false` variable if needed) and
  that the handle lookup returns `customUrl` as `@news18biharjharkhand`.
* Layout/visuals on a real Bravia, D-pad behaviour, YouTube TV deep-link behaviour, quota consumption in practice.

## 15-minute acceptance test to run on the real TV (do this before handing it to your parents)
1. Install the APK; open it with the remote. **Expect:** amber "CHECKING", then red **LIVE** and the red
   button highlighted with a white ring.
2. Press **OK**. **Expect:** YouTube opens the live channel feed; the player shows **LIVE** and the progress bar is
   at the live edge, not a rewindable recording with a fixed length.
3. Press **Back** twice to return. **Expect:** the app re-checks automatically.
4. Unplug the router / turn off Wi-Fi and open the app. **Expect:** "NEWS18 LIVE IS CURRENTLY UNAVAILABLE" +
   "Cannot reach YouTube…". Press OK: nothing opens.
5. Uninstall YouTube (or disable it) and press OK while live. **Expect:** "YOUTUBE APP NOT FOUND".
6. Build once without an API key (or with a wrong one). **Expect:** unavailable message, nothing opens.
7. Optional: at a time the channel is off air, **expect** the unavailable message.
