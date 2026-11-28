package com.photovideo.gallerykz.memories.activity

import com.photovideo.gallerykz.memories.ads.OnboardingAds

import com.photovideo.gallerykz.memories.ads.AdScreen
import com.photovideo.gallerykz.memories.ads.SlotSpec

import com.photovideo.gallerykz.memories.ads.AdRemoteConfig

import com.photovideo.gallerykz.memories.ads.AdHooks

import android.Manifest
import android.content.Intent
import android.os.Bundle
import com.photovideo.gallerykz.memories.helper.MediaPermissionHelper
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Handler
import android.os.Looper
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.photovideo.gallerykz.memories.R
import com.photovideo.gallerykz.memories.databinding.ActivitySplashBinding
import com.photovideo.gallerykz.memories.helper.OnboardingPrefs
import com.photovideo.gallerykz.memories.helper.OnboardingRouter

class SplashActivity : com.photovideo.gallerykz.memories.helper.BaseLocaleActivity() {

    private var binding: ActivitySplashBinding? = null
    private val handler = Handler(Looper.getMainLooper())
    private val openNext = Runnable {
        delayDone = true
        navigateWhenReady()
    }

    // The splash waits for its delay and for the answer to the one-time notification permission question.
    private var delayDone = false
    private var notiAnswered = false

    // On the very first start the Remote Config (Show_Screen_Flow) may not be here yet: wait for it, but never longer than CONFIG_WAIT_MS.
    private var configReady = false
    private val configTimeout = Runnable {
        configReady = true
        navigateWhenReady()
    }

    private val notiLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        notiAnswered = true
        navigateWhenReady()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_ThirdGallery)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val b = ActivitySplashBinding.inflate(layoutInflater)
        binding = b
        setContentView(b.root)

        ViewCompat.setOnApplyWindowInsetsListener(b.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        playEntranceAnimation(b, animate = savedInstanceState == null)
        // The ad follows the Remote Config, also when it arrives after the splash opened (first start, cleared data): a spec read now
        // may still be the default "off", so the place re-reads the config when it is loaded.
        val splashSpec = { SlotSpec.of(AdRemoteConfig.config.screen(AdScreen.SPLASH), "slot_${AdScreen.SPLASH.name}") }
        AdHooks.attachBottom(this, splashSpec(), liveSpec = splashSpec)
        if (savedInstanceState == null) {
            // Every launch fetches and activates the Remote Config again (also in a process that is still alive, which has no
            // cold start), and the flow waits for that answer so the screens and ads use the latest values; never longer than
            // CONFIG_WAIT_MS, then the last activated config is used (offline, slow network, failed fetch).
            handler.postDelayed(configTimeout, CONFIG_WAIT_MS)
            AdRemoteConfig.onLaunch(this) {
                configReady = true
                handler.removeCallbacks(configTimeout)
                if (!isFinishing && !isDestroyed) navigateWhenReady()
            }
        } else if (AdRemoteConfig.loaded || AdRemoteConfig.settled) {
            configReady = true
        } else {
            handler.postDelayed(configTimeout, CONFIG_WAIT_MS)
            AdRemoteConfig.whenSettled {
                configReady = true
                if (!isFinishing && !isDestroyed) navigateWhenReady()
            }
        }
        askNotificationAccess()
    }

    /**
     * The notification permission (Android 13+) is asked here, once per install. A denial or no answer
     * never blocks the onboarding; the gallery page asks again when it opens. Safe to call twice: the asked flag is stored
     * before the dialog opens, so a recreated splash never opens a second dialog.
     */
    private fun askNotificationAccess() {
        if (notiAnswered) return
        if (!MediaPermissionHelper.needsNotificationPermission(this) || MediaPermissionHelper.wasNotificationAskedAtSplash(this)) {
            notiAnswered = true
            return
        }
        MediaPermissionHelper.markNotificationAskedAtSplash(this)
        try {
            notiLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } catch (e: Exception) {
            notiAnswered = true
        }
    }

    private fun navigateWhenReady() {
        if (delayDone && notiAnswered && configReady) navigateNext()
    }

    override fun onStart() {
        super.onStart()
        handler.removeCallbacks(openNext)
        handler.postDelayed(openNext, splashDelayMs())
    }

    override fun onStop() {
        handler.removeCallbacks(openNext)
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        binding = null
        super.onDestroy()
    }

    private fun playEntranceAnimation(b: ActivitySplashBinding, animate: Boolean) {
        if (!animate) return
        b.ivLogo.apply {
            alpha = 0f
            scaleX = 0.8f
            scaleY = 0.8f
            animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(500L).start()
        }
        b.viewGlow.apply {
            alpha = 0f
            animate().alpha(1f).setDuration(700L).start()
        }
        listOf(b.tvTitle, b.tvTagline).forEachIndexed { index, view ->
            view.alpha = 0f
            view.translationY = 16f
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(200L + index * 100L)
                .setDuration(450L)
                .start()
        }
    }

    /** `Splash_Duration` of the config (seconds), else 2 s. */
    private fun splashDelayMs(): Long {
        val seconds = AdRemoteConfig.config.splash.durationSec
        return if (seconds > 0) seconds * 1000L else SPLASH_DELAY_MS
    }

    private var navigating = false

    private fun navigateNext() {
        if (isFinishing || isDestroyed || navigating) return
        navigating = true
        // The after-splash ad (when due) comes first; then the onboarding resumes where the user left off.
        OnboardingAds.afterSplash(this) {
            if (!isFinishing && !isDestroyed) {
                adDone = true
                openNextScreenWhenVisible()
            }
        }
    }

    /**
     * The ad's own window is still being torn down when its dismiss callback fires: the splash behind it is only stopped / not yet
     * redrawn, so starting the next screen right then shows a black frame on some devices. The next screen starts only once the
     * splash is resumed and has drawn a frame again, and without a window animation, so nothing dark can show in between.
     */
    private fun openNextScreenWhenVisible() {
        if (!adDone || nextStarted || isFinishing || isDestroyed) return
        if (!resumed) return // onResume calls this again
        // The splash look stays under everything until the next screen is up.
        window.setBackgroundDrawableResource(R.color.splash_background)
        val decor = window.decorView
        decor.post {
            decor.postOnAnimation {
                if (nextStarted || isFinishing || isDestroyed) return@postOnAnimation
                nextStarted = true
                val next = OnboardingRouter.intent(this)
                startActivity(next)
                suppressTransition()
                finish()
                suppressTransition()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun suppressTransition() {
        overridePendingTransition(0, 0)
    }

    private var adDone = false
    private var nextStarted = false

    private var resumed = false

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        openNextScreenWhenVisible()
    }

    private companion object {
        const val SPLASH_DELAY_MS = 2000L
        const val CONFIG_WAIT_MS = 5000L
    }
}
