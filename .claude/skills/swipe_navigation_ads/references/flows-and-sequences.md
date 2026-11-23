# Flows, sequences and step behaviour

Contents: 1 trigger: going out · 2 trigger: coming back · 3 engine · 4 sequence cursor · 5 step runner and failure ladder · 6 preload · 7 Quiz pieces · 8 worked examples

## 1. Going out: Home -> Gallery / Report (`LauncherHomeActivity` ~148-171)

```
user swipes (or taps rlQuickAction / empty memory card -> openGallery())
  ViewPager2.onPageSelected(position)
     if settledPage == PAGE_HOME && position != PAGE_HOME:  pendingFromHome = position
  ViewPager2.onPageScrollStateChanged(IDLE)
     page = currentItem; settledPage = page
     if pendingFromHome == page && page != PAGE_HOME:
          popupShown     = (page == GALLERY) && popups.onExplicitEntry()      // Home-app role popup, overlay popup
          permissionFlow = (page == GALLERY) && (AdGate.isHeld || MediaPermissionHelper.firstMediaFlowPending())
          if (!popupShown && !popups.isActive && !permissionFlow)
               SwipeAds.onSwipe(activity, right = (page == PAGE_GALLERY))
     pendingFromHome = -1
```

- The ad waits for IDLE: it runs after the slide animation, on the destination page, so the page is visible behind the loading dialog.
- `onSwipe` = `perform(activity, right) { }` (nothing to continue; navigation already happened).
- Right swipe yields to a popup (`LauncherPopups.onExplicitEntry`, one popup per entry, shared gap) and to the first media-permission flow. In those cases `perform` is not called, so the **counter does not move**.
- Left swipe never yields to the popups (`popupShown` is false for the report page) but still checks `popups.isActive`.
- `isUserInputEnabled` is true only on the settled Home page (`onPagerChanged`, ~348), so a second swipe cannot start while on the gallery/report page; the way back is Back / Done only.
- Entering Home does NOT trigger a swipe ad: when you arrive at Home `settledPage` is the old page so `pendingFromHome` stays -1. The "return" ad ran before the navigation (section 2).

## 2. Coming back: Gallery / Report -> Home

Gallery (`GalleryPageFragment` ~83): only the system Back / gesture. No on-screen back button exists on this page.
```
AdHooks.fragmentBack(activity, viewLifecycleOwner, { a, next -> SwipeAds.onReturn(a, right = true, next) })   // proceed == null
  callback enabled only while the fragment is RESUMED
  handleOnBackPressed: if busy return; busy = true
      ad(activity) { busy = false; if (!activity.isFinishing && !isDestroyed) pass() }
      pass(): isEnabled=false; activity.onBackPressedDispatcher.onBackPressed(); isEnabled=true
         -> falls through to LauncherHomeActivity.backHandler -> showHomePage(smooth=true)
```

Report (`CleaningReportFragment`): three entries.
```
system Back : fragmentBack(..., SwipeAds.onReturn(right=false, next)) { host?.showHome() }     // own busy flag
btnBack, doneButton : leave()
   if (leaving) return; leaving = true
   SwipeAds.onReturn(activity, right = false) { leaving = false; if (isAdded && _binding != null) host?.showHome() }
```
`next` runs exactly once whether an ad was shown, skipped, failed or timed out; no ad -> `next` runs synchronously inside the call.

## 3. Engine (`SwipeAds.perform`, `ads/LauncherAds.kt` ~77)

Order matters; keep it:
1. `once` guard + `done`.
2. Gate A: `s.show`, `s.steps` non-empty, `AdGate.adsAllowed(activity)` (no permission hold, global country lists), activity alive. Fail -> `done()`.
3. Counter: `++AdCounters.rightSwipe` / `leftSwipe`.
4. Gate B: `s.every > 0 && count % s.every != 0` -> `done()`.
5. `ids = AdIds(s.interId, s.nativeId, config.appOpenId)`; `type = SequenceAds.next(...)` (advances the cursor). null -> `done()`.
6. Cached Google inter (preload) else `SequenceAds.run`.

## 4. Sequence cursor (`SequenceAds.next`, `ads/SequenceAds.kt` ~48)

- Flatten: `[["Google_Inter",2],"Quiz_Browser"]` -> `[G_INTER, G_INTER, Q_BROWSER]` (length = sum of counts).
- Cursor stored in prefs `ad_sequence`: `right_swipe_sig`, `right_swipe_idx` (and `left_swipe_*`). `sig` = flattened type names joined by `,`. If the saved `sig` differs from the current one the index is 0.
- Starting at `idx`, take the first **usable** candidate walking forward (wrapping); `used` = number of positions walked including the chosen one. The cursor is saved as `(idx + used) % size` (always, `advance = true`).
  - Usable: `G_INTER` needs `interId`; `G_APPOPEN` needs `appOpenId`; `G_NATIVE` needs `nativeId`; Quiz types need `QuizAds.available()`; `Q_BROWSER` is always usable.
  - So an unusable step costs nothing visible: it is skipped and consumed in the same call.
  - If nothing is usable `null` is returned and the cursor ends where it started.
- The cursor advances even when the ad then fails or times out (the failure does not retry the same step).
- The cursor persists across app restarts; the swipe counter does not.
- Changing only the repetition counts changes the flattened list and so resets the cursor; changing the order resets it too.

## 5. Step runner (`SequenceAds.run`) and the failure ladder

`run` wraps `done` in a once-guard and finishes `false` immediately if the activity is finishing/destroyed.

| Step | What happens | Fallback (only when `P_Failed_Show_Quiz` is true) |
|---|---|---|
| `Q_BROWSER` | `QuizBrowser.show`: pick link (`QuizAds.pickLink`: excluded by proxy city/state/country lists and `Quiz_Link_List_Exclude`, random from `Quiz_Link_List`), normalize to http(s); empty link, finishing activity, or another browser already `active` -> `done(false)` immediately. Else full-screen web view dialog; returns `true` when closed. Page load error -> toast `policy_link_unavailable` + close | n/a |
| `Q_INTER` / `Q_APPOPEN` / `Q_NATIVE` | `QuizAds.showFull(kind)`: needs `syncedCount > 0` else `done(false)`; non-cancelable dialog, close button, tap opens `QuizBrowser` then closes; `true` when dismissed | n/a |
| `G_INTER` | `google<InterstitialAd>`: empty id or `!GoogleAds.canRequest` -> fallback. Else `AdLoadingDialog.show` + 10 s timer; load ok -> `showInterstitial` | see below |
| `G_APPOPEN` | same generic path with `loadAppOpen` / `showAppOpen` (on demand, never preloaded here) | see below |
| `G_NATIVE` | `FullNativeAd.run`: full-screen dialog, shimmer page first, 10 s timer, ad page replaces it; close button | `QuizKind.NATIVE` |

Google failure ladder inside `google()` / `FullNativeAd`:
- id empty / SDK not started / no network / ads held -> fallback.
- load error (`onAdFailedToLoad`) -> fallback.
- **10 s timeout -> `done(false)` with NO fallback** (and a load that completes later is ignored: `settled` already true; for inter/app open the loaded ad is dropped).
- activity finishing after load -> `done(false)`.
- show error (`onAdFailedToShowFullScreenContent` or exception) -> fallback.
- fallback = `failedQuiz && activity alive` ? `QuizAds.showFallback(kind)` : `done(false)`.

`QuizAds.showFallback(kind)`: `googleFailBrowser` (root `Google_ad_Fail_type == Browser`) -> `QuizBrowser.show`, else `showFull(kind)` (inter / app open / native layout).

`done(shown)` ignores the boolean in `SwipeAds` (swipe never retries and records nothing "shown"; there is no per-day mark).

## 6. Preload (`P_Ads_type = preload`)

- Only for the **Google interstitial** of that side. State: `inters: HashMap<Boolean, InterstitialAd>` (key = right), `loading: HashSet<Boolean>`.
- `warm(context, right)` requires: `show`, `preload`, `interId` non-empty, a `G_INTER` step somewhere in the sequence, `GoogleAds.canRequest`. It never loads twice at once (`loading.add`) and keeps one ad per side.
- Warm times: `AdCounters.onConfigApplied` -> `SwipeAds.preparePreload` (both sides); after each ad run when the type was `G_INTER`; after a cached ad is shown.
- Consumption: when the cursor says `G_INTER` and `preload` is on, the cached ad is **removed** and shown directly (no loading dialog, instant). If there is none it falls to the normal on-demand path (dialog + load).
- If the cursor says another type (`Q_BROWSER`, `G_NATIVE`, `G_APPOPEN`) the cached inter stays for a later `G_INTER` step.
- No expiry: unlike `ScreenInterAds` (55 min), `SwipeAds` never discards an old cached ad, and a new config does not clear it. An expired ad's show would fail -> `shown == false` -> Quiz fallback if enabled.
- When the cached ad's show fails: `warm()` is called, then Quiz INTER via `showFallback` only if `failedQuiz`.

## 7. Where the dialogs sit

All ad windows are dialogs/activities over `LauncherHomeActivity` (loading dialog `dialog_ad_loading`, Quiz dialogs, native full dialog, AdMob full-screen). The loading dialog is shown by `AdLoadingDialog` (only one at a time, not cancelable).

## 8. Worked examples (config of remote-config.md section 6, right side)

Right: `every = 2`, steps flatten to `[G_INTER, G_INTER, Q_BROWSER, G_NATIVE]`, `preload` on, `failedQuiz` on. Fresh install, cursor 0, counter 0.

| Trigger # | counter | `% 2` | action |
|---|---|---|---|
| 1 swipe out (gallery) | 1 | 1 | skipped, `done()`; cursor untouched |
| 1 Back return | 2 | 0 | cursor 0 -> `G_INTER` (cursor -> 1); cached inter shown instantly if loaded, else loading dialog + load; then `warm()`; Back continues |
| 2 swipe out | 3 | 1 | skipped |
| 2 Back return | 4 | 0 | `G_INTER` (cursor -> 2) |
| 3 swipe out | 5 | 1 | skipped |
| 3 Back return | 6 | 0 | `Q_BROWSER` (cursor -> 3): web view opens, Back continues after it closes |
| 4 / 4 | 8 | 0 | `G_NATIVE` (cursor -> 0): shimmer dialog then native full page |

So with `every = 2` and swipe-out + return both counting, an ad lands on the return trip each time; with `every = 1` (or 0) both the swipe-out and the return show.

Failure example: `G_INTER` with a network drop -> `canRequest` false -> fallback: `failedQuiz` true and `Google_ad_Fail_type` empty -> Quiz INTER dialog; if Quiz lists are incomplete -> `done(false)`, `next()` still runs.

Unusable-step example: `Right_Swipe_Native_Id = ""` and cursor at the `G_NATIVE` position -> that step is skipped and consumed; the next usable step (wrapping to `G_INTER`) is returned in the same call.

Left side example (`every 0`, `"Google_Inter"`, not preload): every left trigger (swipe out and Done/Back return) loads an inter behind the loading dialog (max 10 s); on timeout or failure the page navigation proceeds without any ad (`failedQuiz` false).
