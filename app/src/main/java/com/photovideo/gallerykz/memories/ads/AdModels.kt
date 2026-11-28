package com.photovideo.gallerykz.memories.ads

import org.json.JSONArray
import org.json.JSONObject

/** Every screen that has an ad block in the Remote Config (object name under "Screen" and the prefix of its keys). */
/**
 * [backByDefault]: the screen's block has no `on_back_inter_ads_show` key in the Remote Config (the Main / gallery pages and the
 * cleaning report), so its Back / Done interstitial follows the master `inter_ads_on_back` flag alone.
 */
enum class AdScreen(val obj: String, val prefix: String, val nativeOnly: Boolean = false, val backByDefault: Boolean = false) {
    SPLASH("SplashScreen", "Splash"),
    LANGUAGE("LanguageScreen", "Language"),
    // Each intro screen has its own block (IntroScreen1..4, keys Intro1_* .. Intro4_*); IntroScreen1 also holds Intro_Screen_Count and Intro_Interstitial_Ad_Show.
    INTRO1("IntroScreen1", "Intro1"),
    INTRO2("IntroScreen2", "Intro2"),
    INTRO3("IntroScreen3", "Intro3"),
    INTRO4("IntroScreen4", "Intro4"),
    MEDIA_PERMISSION("MediaPermissionScreen", "MediaPermission"),
    NOTI_PERMISSION("NotiPermissionScreen", "NotiPermission"),
    MAIN("MainScreen", "Main", backByDefault = true),
    GALLERY("GalleryScreen", "Gallery", nativeOnly = true, backByDefault = true),
    ALBUMS("AlbumsScreen", "Albums", nativeOnly = true, backByDefault = true),
    FOR_YOU("ForYouScreen", "ForYou_Highlights", nativeOnly = true, backByDefault = true),
    ALBUM_DETAIL("AlbumDetailScreen", "AlbumDetail"),
    CATEGORY_MEDIA("CategoryMediaScreen", "CategoryMedia"),
    VIEWER("ViewerScreen", "Viewer"),
    VIDEO_PLAYER("VideoPlayerScreen", "VideoPlayer"),
    EDITOR("EditorScreen", "Editor"),
    SEARCH("SearchScreen", "Search"),
    TRASH("TrashScreen", "Trash"),
    VAULT_SETUP("VaultSetupScreen", "VaultSetup"),
    VAULT_PIN("VaultPinScreen", "VaultPin"),
    VAULT("VaultScreen", "Vault"),
    VAULT_SETTING("VaultSettingScreen", "VaultSetting"),
    PEOPLE("PeopleScreen", "People"),
    PLACES("PlacesScreen", "Places"),
    SETTINGS("SettingsScreen", "Settings"),
    ABOUT("AboutScreen", "About"),
    HIGHLIGHT("HighlightScreen", "Highlight"),
    STORAGE("StorageScreen", "Storage"),
}

/** One slot of a screen: the bottom ad (banner or native) and the interstitial switches of that screen. */
class ScreenAd(
    val show: Boolean = false,
    val native: Boolean = true,
    val bannerId: String = "",
    val nativeId: String = "",
    val onBackInter: Boolean = false,
    val onClickInter: Boolean = false,
    val autoRefresh: Boolean = false,
    val autoSeconds: Int = 0,
)

enum class SeqType { G_INTER, G_APPOPEN, G_NATIVE, Q_INTER, Q_APPOPEN, Q_NATIVE, Q_BROWSER }

class InterGlobal(
    val clickShow: Boolean = false,
    val clickEvery: Int = 0,
    val clickPreload: Boolean = false,
    val backShow: Boolean = false,
    val backEvery: Int = 0,
    val backPreload: Boolean = false,
    val clickId: String = "",
    val backId: String = "",
    val nativePreload: Boolean = false,
    val bannerPreload: Boolean = false,
    /** `inter_ads_show_type`: true = "Full_native" (the full-screen native replaces the interstitial on click / Back); anything else = "inter". */
    val showFullNative: Boolean = false,
    /** `inter_ads_back_show_type`: the same choice for the Back interstitial. */
    val backShowFullNative: Boolean = false,
    /** The full-screen native units of the `inter_ads` block: `full_native_ads_id` (click) and `full_native_back_ads_id` (Back). */
    val clickNativeId: String = "",
    val backNativeId: String = "",
)


class MainAd(
    val bottomNavShow: Boolean = false,
    val bottomNavPreload: Boolean = false,
    val bottomNavId: String = "",
    val bottomNavEvery: Int = 0,
    /** `bottom_nav_inter_ads_show_type`: true = "Full_native" (the full-screen native replaces the interstitial on a tab switch). */
    val bottomNavFullNative: Boolean = false,
    /** `bottom_nav_full_native_ads_id`: the full-native unit of the tab switch; empty = the interstitial is used. */
    val bottomNavNativeId: String = "",
)

class QuizData(
    val appIcons: List<String> = emptyList(),
    val nativeMedia: List<String> = emptyList(),
    val interMedia: List<String> = emptyList(),
    val appOpenMedia: List<String> = emptyList(),
    val bannerTitle: List<String> = emptyList(),
    val bannerDesc: List<String> = emptyList(),
    val nativeTitle: List<String> = emptyList(),
    val nativeDesc: List<String> = emptyList(),
    val interTitle: List<String> = emptyList(),
    val interDesc: List<String> = emptyList(),
    val buttonText: String = "",
) {
    /** How many quiz ads can be built: 0 when any needed list is empty, else at most 3. */
    val syncedCount: Int
        get() {
            val lists = listOf(appIcons, bannerTitle, bannerDesc, nativeTitle, nativeDesc, interTitle, interDesc)
            if (lists.any { it.isEmpty() }) return 0
            return minOf(3, lists.minOf { it.size })
        }
}

class ProxyData(
    val checkIp: Boolean = false,
    val checkerUrl: String = "",
    val links: List<String> = emptyList(),
    val excludeLinks: List<String> = emptyList(),
    val cities: List<String> = emptyList(),
    val states: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
)

class SplashAd(
    val durationSec: Int = 0,
    val afterShow: Boolean = false,
    val afterAppOpen: Boolean = false,
    val afterInterId: String = "",
)

class AdConfig(
    val loaded: Boolean = false,
    val priorityQuiz: Boolean = false,
    val googleFailedQuiz: Boolean = false,
    val googleFailBrowser: Boolean = false,
    val labelColor: String = "",
    val buttonLight: String = "",
    val buttonDark: String = "",
    val appOpenId: String = "",
    val appOpenShow: Boolean = false,
    val appOpenDialog: Boolean = false,
    val appOpenPerDay: Int = 0,
    /** `Privacy_Policy` of the Remote Config: the page the privacy policy link opens. */
    val privacyPolicyUrl: String = "",
    /** `Show_Screen_Flow`: the onboarding screens after the splash, in order (empty = the default order). */
    val screenFlow: List<String> = emptyList(),
    val showCountries: List<String> = emptyList(),
    val excludeCountries: List<String> = emptyList(),
    val inter: InterGlobal = InterGlobal(),
    val screens: Map<AdScreen, ScreenAd> = emptyMap(),
    val splash: SplashAd = SplashAd(),
    val languageInterShow: Boolean = false,
    val introInterShow: Boolean = false,
    /** `Intro_Screen_Count`: how many intro screens to show (0 / missing = all). */
    val introCount: Int = 0,
    val main: MainAd = MainAd(),
    val quiz: QuizData = QuizData(),
    val proxy: ProxyData = ProxyData(),
) {
    fun screen(screen: AdScreen): ScreenAd = screens[screen] ?: ScreenAd()

    /** The unit of the Language and Intro interstitials: Other id, else the click interstitial id. */
    val onboardingInterId: String get() = inter.clickId

    companion object {
        val EMPTY = AdConfig()

        fun parse(root: JSONObject): AdConfig {
            val screen = root.optJSONObject("Screen") ?: JSONObject()
            val inter = root.optJSONObject("inter_ads") ?: JSONObject()
            val quizBlock = screen.optJSONObject("QuizAdsDesign") ?: JSONObject()
            val proxyBlock = screen.optJSONObject("AppProxyStructure") ?: root.optJSONObject("AppProxyStructure") ?: JSONObject()
            val main = screen.optJSONObject("MainScreen") ?: JSONObject()
            val splash = screen.optJSONObject("SplashScreen") ?: JSONObject()
            val language = screen.optJSONObject("LanguageScreen") ?: JSONObject()
            // The screen count and the final interstitial are controlled by IntroScreen1 only (an older config that has them in the single
            // IntroScreen block still works when IntroScreen1 does not have the key).
            val intro1 = screen.optJSONObject("IntroScreen1") ?: JSONObject()
            val introLegacy = screen.optJSONObject("IntroScreen") ?: JSONObject()
            val intro = if (intro1.has("Intro_Screen_Count") || intro1.has("Intro_Interstitial_Ad_Show")) intro1 else introLegacy

            val screens = HashMap<AdScreen, ScreenAd>()
            for (s in AdScreen.entries) {
                val block = screen.optJSONObject(s.obj) ?: continue
                val p = s.prefix
                // `banner` / `native` as configured; a missing or unknown type uses the screen default (Language: native, others: banner).
                val type = block.str("${p}_Ad_Type").trim().lowercase()
                val isNative = when (type) {
                    "native" -> true
                    "banner" -> false
                    else -> s == AdScreen.LANGUAGE
                }
                screens[s] = ScreenAd(
                    show = block.bool("${p}_Ad_Show"),
                    native = s.nativeOnly || isNative,
                    bannerId = block.str("${p}_Banner_Id"),
                    nativeId = block.str("${p}_Native_Id"),
                    onBackInter = if (block.has("on_back_inter_ads_show")) block.bool("on_back_inter_ads_show") else s.backByDefault,
                    onClickInter = block.bool("on_click_inter_ads_show"),
                    autoRefresh = block.bool("${p}_Ad_Auto_Refresh"),
                    autoSeconds = block.int("${p}_Ad_Auto_Second"),
                )
            }
            // Main also has its own auto-refresh names.
            screens[AdScreen.MAIN]?.let {
                screens[AdScreen.MAIN] = ScreenAd(
                    it.show, it.native, it.bannerId, it.nativeId, it.onBackInter, it.onClickInter,
                    main.bool("Main_Bottom_Ad_Auto_Refresh"), main.int("Main_Bottom_Ad_Auto_Second"),
                )
            }

            val failedQuizRoot = root.bool("Google_Ad_Failed_Show_Quiz") || quizBlock.bool("Google_Ad_Failed_Show_Quiz")
            val priority = quizBlock.str("Ad_Priority").ifEmpty { root.str("Ad_Priority") }
            return AdConfig(
                loaded = true,
                priorityQuiz = priority.equals("QUIZ", true),
                googleFailedQuiz = failedQuizRoot,
                googleFailBrowser = root.str("Google_ad_Fail_type").equals("Browser", true),
                labelColor = root.str("Native_Ad_Label_Color"),
                buttonLight = root.str("Native_Ad_Button_Color_light"),
                buttonDark = root.str("Native_Ad_Button_Color_dark"),
                appOpenId = root.str("App_Open_Id"),
                appOpenShow = root.bool("App_Open_Ad_Show"),
                appOpenDialog = root.bool("App_Open_Dialog_Show"),
                appOpenPerDay = root.int("App_Open_Show_Per_Day"),
                privacyPolicyUrl = root.str("Privacy_Policy").trim(),
                screenFlow = root.list("Show_Screen_Flow"),
                showCountries = root.list("Ads_Show_countryList"),
                excludeCountries = root.list("Ads_show_List_Exclude"),
                inter = InterGlobal(
                    clickShow = inter.bool("inter_ads_show"),
                    clickEvery = inter.int("inter_ads_click"),
                    clickPreload = inter.str("inter_ads_click_type").equals("preload", true),
                    backShow = inter.bool("inter_ads_on_back"),
                    backEvery = inter.int("inter_ads_back_click"),
                    backPreload = inter.str("inter_ads_back_click_type").equals("preload", true),
                    clickId = inter.str("inter_ads_id"),
                    backId = inter.str("inter_back_ads_id").ifEmpty { inter.str("inter_ads_id") },
                    nativePreload = inter.str("native_ads_type").equals("preload", true),
                    bannerPreload = inter.str("banner_ads_type").equals("preload", true),
                    showFullNative = inter.str("inter_ads_show_type").lowercase().replace(Regex("[\\s_-]"), "").let { it == "fullnative" || it == "native" },
                    clickNativeId = inter.str("full_native_ads_id"),
                    backShowFullNative = inter.str("inter_ads_back_show_type").lowercase().replace(Regex("[\\s_-]"), "").let { it == "fullnative" || it == "native" },
                    backNativeId = inter.str("full_native_back_ads_id"),
                ),
                screens = screens,
                splash = SplashAd(
                    durationSec = splash.int("Splash_Duration"),
                    afterShow = splash.bool("After_Splash_Ad_Show"),
                    afterAppOpen = splash.str("After_Splash_Ad_Type").equals("appopen", true),
                    afterInterId = splash.str("After_Splash_Interstitial_Id").ifEmpty { inter.str("inter_ads_id") },
                ),
                languageInterShow = language.bool("Language_Interstitial_Ad_Show"),
                introInterShow = intro.bool("Intro_Interstitial_Ad_Show"),
                introCount = intro.int("Intro_Screen_Count"),
                main = MainAd(
                    bottomNavShow = main.bool("bottom_nav_inter_ads_show"),
                    bottomNavPreload = main.str("bottom_nav_inter_ads_type").equals("preload", true),
                    bottomNavId = main.str("bottom_nav_inter_ads_id"),
                    bottomNavEvery = main.int("bottom_nav_inter_click"),
                    bottomNavFullNative = main.str("bottom_nav_inter_ads_show_type").lowercase().replace(Regex("[\\s_-]"), "").let { it == "fullnative" || it == "native" },
                    bottomNavNativeId = main.str("bottom_nav_full_native_ads_id"),
                ),
                quiz = QuizData(
                    appIcons = quizBlock.list("Quiz_App_Icon"),
                    nativeMedia = quizBlock.list("Quiz_Native_Media"),
                    interMedia = quizBlock.list("Quiz_Interstitial_Media"),
                    appOpenMedia = quizBlock.list("Quiz_App_Open_Media"),
                    bannerTitle = quizBlock.list("Quiz_Banner_Title"),
                    bannerDesc = quizBlock.list("Quiz_Banner_Description"),
                    nativeTitle = quizBlock.list("Quiz_Native_Title"),
                    nativeDesc = quizBlock.list("Quiz_Native_Description"),
                    interTitle = quizBlock.list("Quiz_Interstitial_Title"),
                    interDesc = quizBlock.list("Quiz_Interstitial_Description"),
                    buttonText = quizBlock.str("Quiz_Button_Text"),
                ),
                proxy = ProxyData(
                    checkIp = proxyBlock.bool("App_Proxy_Check_Ip"),
                    checkerUrl = proxyBlock.str("App_Proxy_Ip_Checker_Url"),
                    links = proxyBlock.list("Quiz_Link_List"),
                    excludeLinks = proxyBlock.list("Quiz_Link_List_Exclude"),
                    cities = proxyBlock.list("App_Proxy_List_City"),
                    states = proxyBlock.list("App_Proxy_List_State"),
                    countries = proxyBlock.list("App_Proxy_List_Country"),
                ),
            )
        }
    }
}

internal fun JSONObject.str(key: String, def: String = ""): String =
    if (has(key) && !isNull(key)) optString(key, def).trim() else def

internal fun JSONObject.bool(key: String, def: Boolean = false): Boolean =
    if (has(key) && !isNull(key)) optBoolean(key, def) else def

internal fun JSONObject.int(key: String, def: Int = 0): Int =
    if (has(key) && !isNull(key)) optInt(key, def) else def

/** A list of strings: a JSON array, or one text with the items separated by `|`. */
internal fun JSONObject.list(key: String): List<String> {
    val v = opt(key)
    val out = ArrayList<String>()
    when (v) {
        is JSONArray -> for (i in 0 until v.length()) v.optString(i).trim().takeIf { it.isNotEmpty() && it != "null" }?.let(out::add)
        is String -> v.split('|').map { it.trim() }.filter { it.isNotEmpty() }.forEach(out::add)
    }
    return out
}
