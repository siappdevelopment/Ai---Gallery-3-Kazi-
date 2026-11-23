# Remote Config reference (swipe ads)

Contents: 1 where it lives · 2 the keys · 3 parsing rules · 4 sequence syntax · 5 lifecycle of the config · 6 examples

## 1. Where it lives

- Fetch: `AdRemoteConfig.startFetch` -> `FirebaseRemoteConfig.fetchAndActivate()`, then `remote.getString(paramName)`; `paramName` = `BuildConfig.REMOTE_CONFIG_PARAM`
  (`AppVersion_1_0` prod, `AppVersion_Q_1` qa; `app/build.gradle.kts` ~35 / ~44). Minimum fetch interval is forced to 0.
- The string is a JSON (an object, or an array whose first object is used). `resolveProfile` picks `normal_user` or `paid_user`
  (paid = install referrer contains `utm_source=apps.facebook.com`, `utm_source=apps.instagram.com`, `utm_source=marketing`, `utm_medium=paid`, `utm_medium=cpc` or `gclid=`),
  falls back to the other profile, then to the root object. The chosen object replaces the root for parsing.
- Swipe keys are read from `Screen.MainScreen` (`main`). Only `*_Failed_Show_Quiz` is also read from the profile root.
- The last good JSON is saved (`ad_config` prefs) and restored at `Application.onCreate` (`AdRemoteConfig.restore`) before the first fetch; a saved JSON from the other flavor's parameter is ignored.
- No Firebase in-app defaults exist. Before any config is applied `AdRemoteConfig.config == AdConfig.EMPTY` (`SwipeCfg()` = all off).

## 2. The keys (prefix `P` = `Right_Swipe` or `Left_Swipe`)

| Key | Type | Parsed as (`AdModels.swipe`) | Default | Runtime meaning |
|---|---|---|---|---|
| `P_Interstitial_Ad_Show` | bool | `main.bool` | false | Master switch of that side, for ALL step types (not only interstitial). false -> no ad, counter untouched |
| `P_Ads_type` | string | `equals("preload", ignoreCase)` -> `preload` | false | true = keep one Google interstitial of that side loaded ahead. Any other text = load on demand |
| `P_Interstitial` | int | `main.int` -> `every` | 0 | Show on every Nth counted swipe. 0 (or missing) = every counted swipe. Negative behaves like 0 (`every > 0` check) |
| `P_Ad_Sequence` | array / string | `parseSteps(main.opt(..))` -> `steps` | empty | Ordered steps (section 4). Empty/unparseable -> no ad |
| `P_Interstitial_Id` | string | `main.str` (trimmed) | "" | Unit id for `Google_Inter` steps and the preload. Empty -> `Google_Inter` steps are skipped as unusable (NO fallback to `inter_ads_id`, unlike tap/back/unlock) |
| `P_Native_Id` | string | `main.str` | "" | Unit id for `Google_Native` (full-screen native) steps. Empty -> step unusable |
| `P_Failed_Show_Quiz` | bool | `main.bool(..) \|\| root.bool(..)` | false | A failed Google step shows the Quiz fallback of the same kind. Never uses `Google_Ad_Failed_Show_Quiz` |
| `App_Open_Id` (root) | string | `AdConfig.appOpenId` | "" | Unit id for `Google_App_Open` steps (swipe has no own App Open id). Empty -> step unusable |
| `Google_ad_Fail_type` (root) | string | `equals("Browser", ignoreCase)` -> `googleFailBrowser` | false | `Browser`: the fallback opens `QuizBrowser` (web view) instead of a Quiz layout |

Also in play (not swipe keys): `Ads_Show_countryList` / `Ads_show_List_Exclude` (root) via `AdGate.adsAllowed` apply to swipe ads (exclude wins; both empty = everyone).
Quiz data lists under `Screen.QuizAdsDesign` (`Quiz_App_Icon`, `Quiz_Banner_Title`, `Quiz_Banner_Description`, `Quiz_Native_*`, `Quiz_Interstitial_*`, `Quiz_*_Media`, `Quiz_Button_Text`) and `AppProxyStructure` (`Quiz_Link_List`, `Quiz_Link_List_Exclude`, `App_Proxy_*`) feed the Quiz steps; see `QuizData.syncedCount` (0 when any required list is empty, else min(3, shortest list)).

Not used by swipe ads: `Ad_Priority`, `Google_Ad_Failed_Show_Quiz`, `inter_ads_*`, `Unlock_*`, any per-day gap (`AdGate.intervalElapsed`) — swipe ads have no per-day limit, only "every Nth".

## 3. Parsing helpers (`AdModels.kt` ~542)

- `str`: key must exist and not be JSON null, then `optString(...).trim()`, else default.
- `bool`: `optBoolean` (accepts JSON booleans and the strings "true"/"false"); anything else -> default false.
- `int`: `optInt` (accepts numbers and numeric strings; garbage -> 0).
- `list`: JSON array of strings or one `a|b|c` string (not used by swipe keys).
- A key of the wrong JSON type does not crash the parse; it just takes the default. A JSON syntax error in the whole string makes `apply()` return false and the previous config stays.

## 4. Sequence syntax (`parseSteps`, `seqType`)

`P_Ad_Sequence` may be:

- an array whose elements are, in any mix:
  - a nested array `["Google_Inter", 2]` -> type = element 0, count = element 1 as text, trimmed, `toIntOrNull() ?: 1`;
  - a string `"Google_Native"` (count 1) or `"quiz_inter,3"` (type before the first comma, count after it, trimmed, invalid -> 1);
  - anything else (numbers, objects, nulls) is ignored silently;
- or a single plain string with the same `"type"` / `"type,count"` form.
  A string that merely contains JSON text such as `"[[\"Google_Inter\",1]]"` is NOT parsed as an array: it is read as one `type,count` pair, the type is unknown and it is dropped -> empty sequence.

Counts are floored to 1 (`coerceAtLeast(1)`), so `0` or negative still means 1 repetition.

Type names are normalized (lower-case, `_`, space, `-` removed), so `Google_Inter`, `google inter`, `GoogleInter` are the same.

| Accepted names (normalized) | `SeqType` | Needs |
|---|---|---|
| `googleinter`, `inter`, `interstitial` | `G_INTER` | `P_Interstitial_Id` |
| `googleappopen`, `appopen` | `G_APPOPEN` | root `App_Open_Id` |
| `googlenative`, `native`, `fullnative` | `G_NATIVE` | `P_Native_Id` |
| `quizinter` | `Q_INTER` | `QuizAds.available()` (Quiz lists complete) |
| `quizappopen` | `Q_APPOPEN` | same |
| `quiznative` | `Q_NATIVE` | same |
| `quizbrowser` | `Q_BROWSER` | always "usable" for the sequence; it still shows nothing if no valid link (see flows file) |

An unknown name drops that step (e.g. a typo like `Google_Intersitial` silently disappears). If every step drops, the sequence is empty and the side never shows an ad.

## 5. Config lifecycle effects on swipe ads

- `AdRemoteConfig.apply` -> `main.post { AdCounters.onConfigApplied }`: `rightSwipe = 0`, `leftSwipe = 0`, `appTap = 0`, `ScreenInterAds.clearCaches()`, `ScreenInterAds.preparePreload`, **`SwipeAds.preparePreload`**, `AppOpenAds.prepare`, IP refresh.
- Fetch triggers: process start (`fetchAtProcessStart`), every splash (`onLaunch`), network back after a loss, `refreshIfDue` after 12 h.
- `SwipeAds`'s own cached interstitials are NOT cleared by a new config (only `ScreenInterAds` caches are). An ad loaded with an old `P_Interstitial_Id` can still be shown once.
- The sequence cursor survives a new config unless the **flattened type list** changed (signature compare), then it restarts at 0.

## 6. Examples (illustrative, not a copy of the live Firebase value)

```json
"MainScreen": {
  "Right_Swipe_Interstitial_Ad_Show": true,
  "Right_Swipe_Ads_type": "preload",
  "Right_Swipe_Interstitial": 2,
  "Right_Swipe_Ad_Sequence": [["Google_Inter", 2], "Quiz_Browser", "Google_Native,1"],
  "Right_Swipe_Interstitial_Id": "ca-app-pub-xxx/inter",
  "Right_Swipe_Native_Id": "ca-app-pub-xxx/native",
  "Right_Swipe_Failed_Show_Quiz": true,

  "Left_Swipe_Interstitial_Ad_Show": true,
  "Left_Swipe_Ads_type": "normal",
  "Left_Swipe_Interstitial": 0,
  "Left_Swipe_Ad_Sequence": "Google_Inter",
  "Left_Swipe_Interstitial_Id": "ca-app-pub-xxx/inter2",
  "Left_Swipe_Native_Id": "",
  "Left_Swipe_Failed_Show_Quiz": false
}
```

Right: every 2nd right trigger shows the next step of `G_INTER, G_INTER, Q_BROWSER, G_NATIVE` (flattened length 4); the first Google inter is preloaded. Left: every left trigger shows a Google inter loaded on demand; a failure just continues.
