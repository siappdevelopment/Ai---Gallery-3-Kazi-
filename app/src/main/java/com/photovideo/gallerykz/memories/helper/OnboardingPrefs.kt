package com.photovideo.gallerykz.memories.helper

import android.content.Context

/**
 * Tracks how far the user got in the Splash -> Language -> Privacy policy
 * -> Intro1..4 -> Main flow so a killed
 * app resumes on the same screen. Lives in the same file as [LanguagePrefs], so clearing app
 * data resets both.
 */
object OnboardingPrefs {

    const val STEP_LANGUAGE = 0
    const val STEP_INTRO1 = 1
    const val STEP_INTRO2 = 2
    const val STEP_INTRO3 = 3
    const val STEP_INTRO4 = 4
    const val STEP_DONE = 5

    // The media / notification permission screens are gone (asked on the splash and the gallery page now); these values can still be
    // stored by earlier builds, so they stay valid and [isRemovedPermissionStep] sends them on.
    const val STEP_MEDIA = 6
    const val STEP_MEDIA_DENIED = 7
    const val STEP_NOTI = 8
    /** The removed default-app step; an earlier build can still have stored it (it continues with the first screen of the flow). */
    const val STEP_DEFAULT = 9

    // Privacy policy (after Language, before the permissions); appended so stored values keep their meaning.
    const val STEP_POLICY = 10

    /** A stored step of a screen that no longer exists (media permission, its denied screen, notification permission). */
    fun isRemovedPermissionStep(step: Int): Boolean = step == STEP_MEDIA || step == STEP_MEDIA_DENIED || step == STEP_NOTI

    internal const val FILE = "gallery_prefs"
    internal const val KEY_STEP = "onboarding_step"
    private const val KEY_LANGUAGE_SELECTED = "language_selected"
    private const val KEY_POLICY_ACCEPTED = "policy_accepted"

    /**
     * Current step. When no step was ever stored, an install from before this feature that
     * already picked a language is treated as finished (it used to go straight to Main).
     */
    fun getStep(context: Context): Int = try {
        val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_STEP)) {
            prefs.getInt(KEY_STEP, STEP_LANGUAGE).takeIf { it in STEP_LANGUAGE..STEP_POLICY } ?: STEP_LANGUAGE
        } else if (prefs.getBoolean(KEY_LANGUAGE_SELECTED, false)) {
            STEP_DONE
        } else {
            // A fresh install starts with the first screen of the configured flow (Show_Screen_Flow).
            OnboardingFlow.first().step
        }
    } catch (e: Exception) {
        STEP_LANGUAGE
    }

    /** True once the privacy policy screen was agreed to (it is never shown again). */
    fun isPolicyAccepted(context: Context): Boolean = try {
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_POLICY_ACCEPTED, false)
    } catch (e: Exception) {
        false
    }

    fun setPolicyAccepted(context: Context) {
        try {
            context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_POLICY_ACCEPTED, true).commit()
        } catch (e: Exception) {
            // Best effort.
        }
    }

    /** Written synchronously so the step is on disk before the next screen starts. */
    fun setStep(context: Context, step: Int) {
        if (step !in STEP_LANGUAGE..STEP_POLICY) return
        try {
            context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_STEP, step)
                .commit()
        } catch (e: Exception) {
            // Best effort; worst case the flow restarts from the previous stored step.
        }
    }
}
