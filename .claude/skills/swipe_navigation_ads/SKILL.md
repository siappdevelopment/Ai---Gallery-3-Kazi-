---
name: swipe_navigation_ads
description: Complete A-to-Z logic of the Right Swipe / Left Swipe navigation ads of the ThirdGallery launcher (Home -> Gallery page, Home -> Cleaning Report page, and the Back / Done return to Home), driven by the Firebase Remote Config keys Right_Swipe_* and Left_Swipe_* (Interstitial_Ad_Show, Ads_type, Interstitial, Ad_Sequence, Interstitial_Id, Native_Id, Failed_Show_Quiz). Covers LauncherHomeActivity pager, LauncherHomeFragment, GalleryPageFragment, CleaningReportFragment, SwipeAds, SequenceAds, AdCounters, Google Inter / App Open / Native, Quiz Inter / App Open / Native / Browser, preload cache, fallback and failure handling. Use this skill whenever the user mentions swipe ads, right swipe ad, left swipe ad, Right_Swipe_Ad_Sequence, Left_Swipe_Ad_Sequence, the ad on opening the gallery or the cleaning report, the ad on Back / Done from those pages, "every Nth swipe", or asks to add, change, fix or debug anything in SwipeAds, even if they do not say "swipe navigation".
---

# swipe_navigation_ads — Right / Left swipe ads of the launcher (ThirdGallery)

Everything here was read from the source in this repo (package `com.photovideo.gallerykz.memories`). Line numbers are for the
state of the code when this skill was written; re-grep the symbol if they have drifted. Nothing in this skill was run on a device.

## 1. The big picture (read this first)

The launcher is ONE activity, `LauncherHomeActivity`, with a `ViewPager2` of three pages:

| Page | const | Fragment | How you get there |
|---|---|---|---|
| 0 | `PAGE_GALLERY` | `GalleryPageFragment` | **Right swipe** on Home (finger moves right), or the gallery edge tab / "memories" card tap (`host.openGallery()`) |
| 1 | `PAGE_HOME` | `LauncherHomeFragment` | start page |
| 2 | `PAGE_REPORT` | `CleaningReportFragment` | **Left swipe** on Home |

Two moments carry a swipe ad, and both use the SAME config, SAME in-memory counter and SAME sequence cursor of their side:

1. **Going out** (Home -> page): `LauncherHomeActivity` page-change callback calls `SwipeAds.onSwipe(activity, right)` once the pager is IDLE. The ad appears on the destination page.
2. **Coming back** (page -> Home): `GalleryPageFragment` (system Back only) and `CleaningReportFragment` (Done, back arrow, system Back) call `SwipeAds.onReturn(activity, right, next)`; the navigation `next` runs after the ad.

Right side = gallery page = `Right_Swipe_*`. Left side = report page = `Left_Swipe_*`. The return trip uses the side the trip out used.

`LauncherHomeFragment` itself contains **no** swipe-ad code. It only owns the entry taps `rlQuickAction` (gallery tab on the screen edge) and `cardMemories` with no memory, both calling `host?.openGallery()` -> `setCurrentItem(PAGE_GALLERY, true)`, which the activity's page callback treats exactly like a right swipe.

## 2. Files (where to edit what)

| Concern | File : symbols |
|---|---|
| Trigger on page change, popup / permission yield | `launcher/LauncherHomeActivity.kt` ~148-171 (`pendingFromHome`, `settledPage`, `SwipeAds.onSwipe`), pager consts ~476 |
| Popups that preempt the right swipe ad | `launcher/LauncherPopups.kt` `onExplicitEntry()` ~89, `isActive` |
| Return trip, gallery | `fragment/GalleryPageFragment.kt` ~83 (`AdHooks.fragmentBack(... SwipeAds.onReturn(activity, right = true, next))`) |
| Return trip, report | `launcher/CleaningReportFragment.kt` ~68 (`fragmentBack`, left) and ~132 `leave()` with `leaving` guard |
| Back hook helper | `ads/AdHooks.kt` `fragmentBack` ~232 (`busy` flag, enabled only while the fragment is RESUMED) |
| The swipe ad engine | `ads/LauncherAds.kt` `object SwipeAds` ~61-129 (`perform`, `warm`, `preparePreload`) |
| RC model + parsing | `ads/AdModels.kt` `SwipeCfg` ~100, `MainAd` ~111, `AdConfig.parse` ~371-378, `swipe()` ~474, `parseSteps` ~508, `seqType` ~529, `JSONObject.str/bool/int/list` ~542 |
| Counters (`rightSwipe`, `leftSwipe`) and reset on new config | `ads/ScreenInterAds.kt` `object AdCounters` ~13 |
| Sequence cursor and step runner | `ads/SequenceAds.kt` `next` ~48, `run` ~69, `google` ~91 |
| Google load/show wrappers, loading dialog | `ads/GoogleAds.kt`, `AdLoadingDialog` |
| Full-screen Google native | `ads/FullNativeAd.kt` |
| Quiz ads, fallback, Quiz Browser | `ads/QuizAds.kt` (`showFallback` ~64, `showFull`), `ads/QuizBrowser.kt` |
| Fetch, profile, gates (`adsAllowed`, `hold`) | `ads/AdRemoteConfig.kt` (`AdRemoteConfig`, `AdGate`) |
| Process wiring | `GalleryApp.kt` ~31-36 |

## 3. Remote Config in one screen

Location: `Screen.MainScreen` object inside the profile (`normal_user` / `paid_user`) of ONE Remote Config parameter:
`AppVersion_1_0` (prod flavor) or `AppVersion_Q_1` (qa flavor). Full table, parsing rules and defaults: **`references/remote-config.md`**.

Per side (`Right_Swipe_` / `Left_Swipe_` prefix, 7 keys each = 14):
`_Interstitial_Ad_Show` (master switch), `_Ads_type` (`preload` = keep a Google inter ready), `_Interstitial` (every Nth swipe, 0 = every),
`_Ad_Sequence` (what to show), `_Interstitial_Id`, `_Native_Id`, `_Failed_Show_Quiz` (read from MainScreen, else profile root).
Shared inputs that also change swipe behaviour: root `App_Open_Id` (Google App Open step) and root `Google_ad_Fail_type` (`Browser` makes every Quiz fallback open the Quiz web view instead of a Quiz layout). Those 14 + 2 are the "16 fields" this skill treats as the swipe config; the code itself only names the 14.

There are no Firebase in-app defaults (`setDefaultsAsync` is not used): a missing key is a parse default (all `false` / `0` / empty), so a missing `_Interstitial_Ad_Show` means no ad.

## 4. Decision flow of one swipe ad (`SwipeAds.perform`)

```
trigger (onSwipe / onReturn)
 |- once = AtomicBoolean; done() = next() exactly once
 |- gate A: !show || steps.isEmpty || !AdGate.adsAllowed || activity finishing/destroyed  -> done()      (counter NOT touched)
 |- count = ++AdCounters.right/leftSwipe
 |- gate B: every > 0 && count % every != 0                                                -> done()
 |- type = SequenceAds.next(key "right_swipe"/"left_swipe", steps, ids)   (advances saved cursor)
 |- type == null (no usable step)                                                           -> done()
 |- type == G_INTER && preload && cached inter exists
 |       -> GoogleAds.showInterstitial(cached); then warm(); if !shown && failedQuiz -> Quiz INTER fallback; done()
 |- else SequenceAds.run(type, ids, failedQuiz) { if (G_INTER && preload) warm(); done() }
```

Step types and what each does, failure ladder, timeouts: **`references/flows-and-sequences.md`** (flowcharts + worked examples).
Edge cases, rapid swipes, duplicate prevention: **`references/edge-cases-and-troubleshooting.md`**.

## 5. Rules of thumb that explain most bugs

- The counter is **in memory** and reset to 0 on **every** applied config (`AdCounters.onConfigApplied`), and a config is fetched at process start, each splash, network return and every 12 h. Short sessions may never reach N.
- The sequence cursor is **persisted** (`ad_sequence` prefs) and advances on every attempt, shown or not.
- The counter only moves when gate A passes. A swipe that yielded to a popup / permission flow is not counted.
- `Ad_Priority = QUIZ` and `Google_Ad_Failed_Show_Quiz` do **not** apply to swipe ads; the sequence decides, and only `*_Failed_Show_Quiz` enables the fallback.
- Only the **Google Interstitial** step can be preloaded. App Open and Full Native always load on demand behind the loading dialog / shimmer.
- Every path ends in `next()` exactly once; never add a path that can skip it (the user would be stuck on the page).

## 6. Workflow for a future change

1. Identify the layer: RC parsing (`AdModels`), trigger (`LauncherHomeActivity` / fragments), engine (`SwipeAds`), step runner (`SequenceAds`), or a step implementation.
2. Read the matching reference file, then the real code around the symbol; do not trust this document over the code if they disagree, and update this skill in the same change.
3. Keep `done()` / `next()` single-shot and keep counters/cursor semantics unless the change is exactly about them.
4. Any new RC key: add it to `swipe()` (or the right parser), `references/remote-config.md`, and the examples.
5. Any new user-facing string (e.g. a loading text): add it to `res/values/strings.xml` and translate it into every supported language folder: af, de, el, en-rGB, es, fil, fr, hi, in, it, ja, ko, nl, pt-rBR, pt-rPT, ru, th, tr, zh (`values-*` under `app/src/main/res`). This feature currently adds no strings of its own.
6. Do not run the app from an assistant session when the user said they test manually; give them the log tags below instead.

Logs: `KaziAds` (loads, failures, `interstitial failed: ...`, `app open failed: ...`, `native failed: ...`) and `KaziAdFlow`. `SwipeAds` itself logs nothing; add `Log.d("KaziAdFlow", ...)` lines at each gate when debugging (see the troubleshooting reference for the exact spots).
