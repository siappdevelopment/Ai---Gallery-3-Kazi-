# Edge cases and troubleshooting

Contents: 1 duplicate / rapid-action protection · 2 lifecycle · 3 edge cases found in the code · 4 "ad does not show" checklist · 5 "ad shows too often / too rarely" · 6 debug logging spots · 7 manual test matrix

Statements below come from reading the code; anything marked (risk) is a reading of the code, not something observed on a device.

## 1. Duplicate and rapid-action protection

| Mechanism | Where | What it protects |
|---|---|---|
| `once` AtomicBoolean per `perform` call | `SwipeAds.perform` | `next()` runs once however many callbacks fire |
| `once` in `SequenceAds.run`, `GoogleAds.*` callbacks, `QuizAds.showFull`, `FullNativeAd.run` | each | a show/dismiss/failure callback counts once |
| `settled` flag + 10 s `Runnable` | `SequenceAds.google`, `FullNativeAd` | load result vs timeout: only one wins |
| `inters` + `loading` sets | `SwipeAds.warm` | one cached / in-flight preload per side |
| `QuizBrowser.active` | `QuizBrowser` | only one Quiz web view at a time |
| `AdLoadingDialog.current` | `AdLoadingDialog` | only one loading dialog at a time |
| `pendingFromHome` reset at IDLE | `LauncherHomeActivity` | one swipe-out ad per completed move |
| `isUserInputEnabled` only on settled Home | `onPagerChanged` | no second swipe while on gallery/report |
| `busy` in `AdHooks.fragmentBack` | each fragment's Back | repeated Back presses while the ad runs are ignored |
| `leaving` in `CleaningReportFragment.leave()` | Done / back arrow | repeated taps while the ad runs are ignored |

What does NOT exist: `SwipeAds` has no global "an ad is running" lock (unlike `ScreenInterAds.busyAt` for click/back). (risk) On the report page `leaving` (Done / arrow) and the fragment-Back `busy` are separate flags, so a Done tap followed quickly by a system Back could start two `perform` runs: two counter increments and two cursor steps, possibly two dialogs. If this is reported, add one shared guard around `perform` (a `@Volatile var running` set at entry and cleared in `done`).

## 2. Lifecycle handling

- Every continuation re-checks the activity: `perform` start, `run` start, after load, after show; `pass()` in `fragmentBack` checks `isFinishing/isDestroyed` before navigating.
- Fragment Back callback is enabled in `onResume` and disabled in `onPause` of the fragment's view lifecycle; a pager neighbour page that is created but not resumed cannot steal Back.
- `CleaningReportFragment.leave()` completion checks `isAdded && _binding != null` before `showHome()`; the fragment-Back path uses `host?.showHome()` through `proceed`.
- Rotation / activity recreation mid-ad: the dialogs belong to the old activity; `isFinishing/isDestroyed` checks drop the continuation (`done(false)`), so the navigation `next` may be skipped when the activity is destroyed (the new activity starts on its saved page). Not verified on device.
- `AdGate.hold` (gallery permission questions, popup flows) makes `adsAllowed` and `canRequest` false: the swipe/return ad is silently skipped and `next()` runs.
- App Open (resume) ad is separate: `LauncherHomeActivity` is in its skip list, so it does not stack on swipe ads.

## 3. Edge cases found in the code

1. **Counter resets with every config apply** (process start, each splash, network back, 12 h refresh). `every = 5` can be unreachable in short sessions. Reported as "ad never shows" -> check how often the config is re-applied.
2. **Counter is shared by swipe-out and return** of the same side. `every = 2` means roughly "every round trip" lands on the return; `every = 1/0` means both ways show.
3. **Skipped swipes do not count** when a popup/permission flow preempts (right side) or gate A fails.
4. **Sequence cursor is persisted, counter is not**: after a restart the next shown ad continues the old position.
5. **Failed step still advances** the cursor; a broken first step (`Google_Inter` with bad id but still non-empty) does not block later steps, but also is not retried.
6. **Empty `P_Interstitial_Id`/`P_Native_Id`/`App_Open_Id`** -> those steps are skipped without any log. `Left_Swipe_Native_Id` empty with a `Google_Native` step is the usual cause of "that step never appears".
7. **Typos in step names** are dropped silently by `seqType`. A sequence given as a JSON *string* of an array is dropped entirely.
8. **Timeout (10 s) never falls back to Quiz** even with `Failed_Show_Quiz`; only load/show errors and "cannot request" do.
9. **`Google_ad_Fail_type = Browser`** changes every fallback to the web view, including Quiz INTER/APP_OPEN/NATIVE kinds; with an empty/excluded link list the fallback shows nothing.
10. **Preload applies only to `Google_Inter`**. `Ads_type: preload` with a sequence of App Open / Native only does nothing (and `warm` returns because there is no `G_INTER` step).
11. **Swipe preload cache is never expired or cleared** on a new config (risk: old unit id used once, or a stale ad failing to show and triggering the fallback).
12. **`Ad_Priority = QUIZ` is ignored** by swipe ads (sequences ignore priority). To show Quiz on swipe, put `Quiz_*` steps in the sequence.
13. **Gallery has no on-screen back control**: the return ad only runs on system Back/gesture. The widget/intent path `EXTRA_OPEN_GALLERY` (`setCurrentItem(PAGE_GALLERY, false)`) goes through `onPageSelected`; whether a non-smooth jump reaches the IDLE callback and shows the swipe ad was not verified.
14. **Quiz taps**: tapping a Quiz full ad opens `QuizBrowser`; the Quiz dialog closes after the web view closes, then `next()` runs.
15. **Left side never shows the Home/overlay popup**; only the right side yields to them.

## 4. "The swipe ad does not show" checklist (in order)

1. Is `Screen.MainScreen` present in the active profile (`normal_user` / `paid_user`) of the right parameter (`AppVersion_1_0` vs `AppVersion_Q_1` for the flavor)? Check log `wanted profile=..., using=...` (tag `KaziAds`).
2. `P_Interstitial_Ad_Show` true? `P_Ad_Sequence` parses to >= 1 step (type names valid, not a stringified array)?
3. Did a popup or permission flow take the right swipe? (Home-app popup, overlay popup, first media permission, `AdGate.isHeld`.) Those swipes are skipped on purpose.
4. Global country lists `Ads_Show_countryList` / `Ads_show_List_Exclude` block this country?
5. `P_Interstitial` > 1: is the counter at a multiple? (It restarts at 0 on each config apply.)
6. Does the cursor land on a step with a missing id? (`P_Interstitial_Id`, `P_Native_Id`, root `App_Open_Id`.)
7. Network / SDK: `GoogleAds.canRequest` = SDK started && not held && network. Look for `interstitial failed:`, `app open failed:`, `native failed:` in `KaziAds`.
8. Quiz steps: are all Quiz lists present and equal-length enough (`syncedCount > 0`)? Quiz Browser: is `Quiz_Link_List` non-empty and not excluded by the proxy city/state/country lists?
9. Return trip: the Gallery return only fires on system Back while the fragment is resumed.
10. A previous `leaving` / `busy` stuck? They reset in the `next` callback; if a path forgot to call `next`, Back would be dead.

## 5. "Shows too often / too rarely"

- Too often: `P_Interstitial` 0 or 1 (both swipe-out and return); two ads back to back are possible because out and back are separate triggers.
- Too rarely: high N + frequent config refreshes (counter reset); popups preempting right swipes; skipped unusable steps; timeouts on slow networks.
- There is no per-day cap and no minimum time gap for swipe ads. If a cap is requested, it is a new feature (model it on `AdGate.intervalElapsed` and `markShown` as `UnlockAds` does).

## 6. Debug logging spots (SwipeAds logs nothing today)

Add `Log.d("KaziAdFlow", ...)` in `SwipeAds.perform`: at gate A (print show/steps/adsAllowed), after the counter (count/every), after `SequenceAds.next` (type or null), and at the cached branch. These are the only places where a swipe ad can silently end.

## 7. Manual test matrix (for the user to run)

| Case | Expect |
|---|---|
| Right swipe, `Show` false | no ad; gallery opens |
| Right swipe with Home-app popup due | popup only, no ad, counter unchanged |
| Right swipe, `every 1`, `Google_Inter` | ad after the slide settles, on the gallery page |
| Gallery system Back, `every 1` | ad then Home; no double navigation |
| Report Done tapped 3x fast | one ad / one navigation |
| Left swipe `Quiz_Browser` with empty link list | no ad, report page stays usable |
| `Failed_Show_Quiz` true, airplane mode | Quiz fallback (or nothing if Quiz lists empty), page works |
| `preload` on, wait, then swipe | instant inter, no loading dialog |
| Sequence `[["Google_Inter",2],"Quiz_Browser"]`, `every 1` | G, G, Browser, G, G, Browser ... across trigger count, also after app restart (cursor persists) |
