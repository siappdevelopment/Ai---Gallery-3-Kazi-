package com.photovideo.gallerykz.memories.ads

import android.app.Activity

/** The ads of the onboarding screens: after the splash, after Language and after the last intro page. */
object OnboardingAds {

    /** One full-screen ad (interstitial or app open); the Quiz version when the priority says so. [next] runs exactly once. */
    private fun fullScreen(activity: Activity, appOpen: Boolean, interId: String, next: () -> Unit) {
        val c = AdRemoteConfig.config
        if (!AdGate.adsAllowed(activity) || !AdGate.isNetworkAvailable(activity) && !c.priorityQuiz) {
            next()
            return
        }
        val type = when {
            c.priorityQuiz -> if (appOpen) SeqType.Q_APPOPEN else SeqType.Q_INTER
            appOpen -> SeqType.G_APPOPEN
            else -> SeqType.G_INTER
        }
        SequenceAds.run(activity, type, AdIds(interId, "", c.appOpenId), c.googleFailedQuiz) { next() }
    }

    fun afterSplash(activity: Activity, next: () -> Unit) {
        val s = AdRemoteConfig.config.splash
        if (!s.afterShow) next() else fullScreen(activity, s.afterAppOpen, s.afterInterId, next)
    }

    fun afterLanguage(activity: Activity, next: () -> Unit) {
        val c = AdRemoteConfig.config
        if (!c.languageInterShow) next() else fullScreen(activity, false, c.onboardingInterId, next)
    }

    fun afterIntro(activity: Activity, next: () -> Unit) {
        val c = AdRemoteConfig.config
        if (!c.introInterShow) next() else fullScreen(activity, false, c.onboardingInterId, next)
    }
}
