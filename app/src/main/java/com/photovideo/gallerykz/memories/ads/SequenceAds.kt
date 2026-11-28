package com.photovideo.gallerykz.memories.ads

import com.google.android.gms.ads.interstitial.InterstitialAd

import com.google.android.gms.ads.appopen.AppOpenAd

import android.app.Activity
import android.app.Dialog
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean

/** The units a sequence step may need. */
class AdIds(val interId: String = "", val nativeId: String = "", val appOpenId: String = "")

/**
 * Runs one full-screen ad step (the onboarding ads): Google inter / app open / full-screen native, and Quiz inter / app open / native /
 * browser. A Google failure falls back to the Quiz version when the caller says so. [run] calls `done` exactly once.
 */
object SequenceAds {

    private const val TIMEOUT_MS = 10_000L
    private val main = Handler(Looper.getMainLooper())

    /** Runs one step; `done(true)` when an ad (or the Quiz browser) was shown. */
    fun run(activity: Activity, type: SeqType, ids: AdIds, failedQuiz: Boolean, done: (Boolean) -> Unit) {
        val once = AtomicBoolean(false)
        val finish = { shown: Boolean -> if (once.compareAndSet(false, true)) done(shown) }
        if (activity.isFinishing || activity.isDestroyed) {
            finish(false)
            return
        }
        when (type) {
            SeqType.Q_BROWSER -> QuizBrowser.show(activity, finish)
            SeqType.Q_INTER -> QuizAds.showFull(activity, QuizKind.INTER, finish)
            SeqType.Q_APPOPEN -> QuizAds.showFull(activity, QuizKind.APP_OPEN, finish)
            SeqType.Q_NATIVE -> QuizAds.showFull(activity, QuizKind.NATIVE, finish)
            SeqType.G_INTER -> google<InterstitialAd>(activity, ids.interId, failedQuiz, QuizKind.INTER, finish,
                load = { id, cb -> GoogleAds.loadInterstitial(activity.applicationContext, id, cb) },
                show = { ad, cb -> GoogleAds.showInterstitial(activity, ad, cb) })
            SeqType.G_APPOPEN -> google<AppOpenAd>(activity, ids.appOpenId, failedQuiz, QuizKind.APP_OPEN, finish,
                load = { id, cb -> GoogleAds.loadAppOpen(activity.applicationContext, id, cb) },
                show = { ad, cb -> GoogleAds.showAppOpen(activity, ad, cb) })
            SeqType.G_NATIVE -> FullNativeAd.run(activity, ids.nativeId, failedQuiz, finish)
        }
    }

    private fun <T> google(
        activity: Activity,
        id: String,
        failedQuiz: Boolean,
        quizKind: QuizKind,
        finish: (Boolean) -> Unit,
        load: (String, (T?) -> Unit) -> Unit,
        show: (T, (Boolean) -> Unit) -> Unit,
    ) {
        fun fallback() {
            if (!failedQuiz || activity.isFinishing || activity.isDestroyed) {
                finish(false)
            } else {
                QuizAds.showFallback(activity, quizKind, finish)
            }
        }
        if (id.isEmpty() || !GoogleAds.canRequest(activity)) {
            fallback()
            return
        }
        val dialog: Dialog? = AdLoadingDialog.show(activity)
        val settled = AtomicBoolean(false)
        val timeout = Runnable {
            if (settled.compareAndSet(false, true)) {
                AdLoadingDialog.dismiss(dialog)
                finish(false)
            }
        }
        main.postDelayed(timeout, TIMEOUT_MS)
        load(id) { ad ->
            if (!settled.compareAndSet(false, true)) return@load
            main.removeCallbacks(timeout)
            AdLoadingDialog.dismiss(dialog)
            when {
                ad == null -> fallback()
                activity.isFinishing || activity.isDestroyed -> finish(false)
                else -> show(ad) { shown -> if (shown) finish(true) else fallback() }
            }
        }
    }
}
