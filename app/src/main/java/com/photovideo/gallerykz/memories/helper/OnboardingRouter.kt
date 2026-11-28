package com.photovideo.gallerykz.memories.helper

import android.content.Context
import android.content.Intent
import com.photovideo.gallerykz.memories.activity.HomeActivity
import com.photovideo.gallerykz.memories.activity.Intro1Activity
import com.photovideo.gallerykz.memories.activity.Intro2Activity
import com.photovideo.gallerykz.memories.activity.Intro3Activity
import com.photovideo.gallerykz.memories.activity.Intro4Activity
import com.photovideo.gallerykz.memories.activity.LanguageActivity
import com.photovideo.gallerykz.memories.activity.PrivacyPolicyActivity

/** The one place that maps an onboarding step to its screen (the splash uses it). */
object OnboardingRouter {

    fun screenOf(step: Int): Class<*> = when (step) {
        OnboardingPrefs.STEP_INTRO1 -> Intro1Activity::class.java
        OnboardingPrefs.STEP_INTRO2 -> Intro2Activity::class.java
        OnboardingPrefs.STEP_INTRO3 -> Intro3Activity::class.java
        OnboardingPrefs.STEP_INTRO4 -> Intro4Activity::class.java
        OnboardingPrefs.STEP_POLICY -> PrivacyPolicyActivity::class.java
        OnboardingPrefs.STEP_DONE -> HomeActivity::class.java
        else -> LanguageActivity::class.java
    }

    /** The screen of [step] (the stored step by default). */
    fun intent(context: Context, step: Int = OnboardingPrefs.getStep(context)): Intent =
        Intent(context, screenOf(OnboardingFlow.resolveStep(context, step)))
}
