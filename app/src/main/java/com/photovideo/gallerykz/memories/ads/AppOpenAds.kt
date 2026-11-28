package com.photovideo.gallerykz.memories.ads

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import com.google.android.gms.ads.appopen.AppOpenAd

/** The resume App Open ad: shown when the app comes back to the front, within `App_Open_Show_Per_Day`. */
object AppOpenAds {

    private const val EXPIRY_MS = 4L * 60 * 60 * 1000
    private var cached: AppOpenAd? = null
    private var cachedAt = 0L
    private var loading = false
    private var started = 0
    private var showing = false
    private var lastLoadFailed = false

    private fun skip(activity: Activity): Boolean =
        activity.javaClass.simpleName in SKIPPED

    fun install(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (started++ == 0 && !skip(activity)) showIfAvailable(activity)
            }

            override fun onActivityStopped(activity: Activity) {
                if (started > 0) started--
                // Warm the next one for the return.
                if (started == 0) prepare(activity.applicationContext)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    private fun enabled(context: Context): Boolean {
        val c = AdRemoteConfig.config
        return c.appOpenShow && c.appOpenId.isNotEmpty() && !c.priorityQuiz && AdGate.adsAllowed(context) &&
            AdGate.intervalElapsed(context, "app_open", c.appOpenPerDay, zeroIsAlways = true)
    }

    fun prepare(context: Context) {
        val app = context.applicationContext
        if (cached != null || loading || !enabled(app) || !GoogleAds.canRequest(app)) return
        loading = true
        GoogleAds.loadAppOpen(app, AdRemoteConfig.config.appOpenId) { ad ->
            loading = false
            lastLoadFailed = ad == null
            if (ad != null) {
                cached = ad
                cachedAt = SystemClock.elapsedRealtime()
            }
        }
    }

    private fun showIfAvailable(activity: Activity) {
        if (showing || !enabled(activity)) return
        val ad = cached
        if (ad == null || SystemClock.elapsedRealtime() - cachedAt > EXPIRY_MS) {
            cached = null
            val failed = ad == null && lastLoadFailed
            prepare(activity)
            if (failed) quizFallback(activity)
            return
        }
        cached = null
        showing = true
        GoogleAds.showAppOpen(activity, ad) { shown ->
            showing = false
            if (shown) AdGate.markShown(activity, "app_open") else quizFallback(activity)
            prepare(activity)
        }
    }

    /** The Google App Open ad failed (load or show): the Quiz App Open ad when `Google_Ad_Failed_Show_Quiz` says so. */
    private fun quizFallback(activity: Activity) {
        if (showing || !AdRemoteConfig.config.googleFailedQuiz || !QuizAds.available() || activity.isFinishing || activity.isDestroyed) return
        showing = true
        QuizAds.showFallback(activity, QuizKind.APP_OPEN) { shown ->
            showing = false
            if (shown) AdGate.markShown(activity, "app_open")
        }
    }

    /** Screens where an App Open ad must not cover what is going on. */
    private val SKIPPED = setOf(
        "SplashActivity", "LanguageActivity", "Intro1Activity", "Intro2Activity", "Intro3Activity", "Intro4Activity",
        "PrivacyPolicyActivity", "VideoPlayerActivity",
    )
}
