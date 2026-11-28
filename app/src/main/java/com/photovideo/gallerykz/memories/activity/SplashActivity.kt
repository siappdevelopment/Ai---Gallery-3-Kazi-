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
import com.photovideo.gallerykz.memories.callend.CallEndPermission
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
import com.photovideo.gallerykz.memories.launcher.LauncherHomeActivity
import com.photovideo.gallerykz.memories.launcher.DefaultHomeRequest
import com.photovideo.gallerykz.memories.launcher.LauncherNav
import com.photovideo.gallerykz.memories.notification.DefaultLauncherReminder

class SplashActivity : com.photovideo.gallerykz.memories.helper.BaseLocaleActivity() {

    private var binding: ActivitySplashBinding? = null
    private val handler = Handler(Looper.getMainLooper())
    private val openNext = Runnable {
        delayDone = true
        navigateWhenReady()
    }

    // The splash waits for its delay and for the answers to the one-time phone and notification permission questions (asked one after the other).
    private var delayDone = false
    private var phoneAnswered = false
    private var notiAnswered = false

    // On the very first start the Remote Config (Show_Screen_Flow) may not be here yet: wait for it, but never longer than CONFIG_WAIT_MS.
    private var configReady = false
    private val configTimeout = Runnable {
        configReady = true
        navigateWhenReady()
    }

    // The phone question is answered first; the notification question follows it (never two dialogs at once).
    private val phoneLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        phoneAnswered = true
        askNotificationAccess()
        navigateWhenReady()
    }

    private val notiLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        notiAnswered = true
        navigateWhenReady()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_ThirdGallery)
        super.onCreate(savedInstanceState)
        if (restartInFreshTask()) return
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
            // Every launch fetches and activates the Remote Config again (also in a process that lived on as the Home app, which has no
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
        askPhoneAccess()
    }

    /**
     * The splash is singleTask, so a tap on the icon always shows it, also when the app already has a task. When that task is an old one
     * (not the splash at its root, for instance the launcher home left over from the time this app was the Home app) it can be a Home type
     * task, which the system does not list in Recents. Then (this app is no longer the Home app) the old task is removed and the splash is
     * started again in a new, normal task. Returns true when this instance is going away.
     */
    private fun restartInFreshTask(): Boolean {
        if (isTaskRoot || intent.getBooleanExtra(EXTRA_FRESH, false) || LauncherNav.isHomeAppOrRoleHolder(this)) return false
        val again = Intent(this, SplashActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(EXTRA_FRESH, true)
            .putExtra(DefaultLauncherReminder.EXTRA_FROM_REMINDER, intent.getBooleanExtra(DefaultLauncherReminder.EXTRA_FROM_REMINDER, false))
        finishAndRemoveTask()
        startActivity(again)
        return true
    }

    /**
     * The call summary needs phone access: asked here first, once per install. A denial (or no answer) never blocks the
     * onboarding and is not asked again here; the gallery page asks again when the user swipes to it.
     */
    private fun askPhoneAccess() {
        if (CallEndPermission.isGranted(this) || CallEndPermission.wasAskedAtSplash(this)) {
            phoneAnswered = true
            askNotificationAccess()
            return
        }
        CallEndPermission.markAskedAtSplash(this)
        try {
            phoneLauncher.launch(CallEndPermission.PERMISSION)
        } catch (e: Exception) {
            phoneAnswered = true
            askNotificationAccess()
        }
    }

    /**
     * The notification permission (Android 13+) is asked here, once per install, right after the phone question. A denial or no answer
     * never blocks the onboarding; the gallery page asks again when the user swipes to it. Safe to call twice: the asked flag is stored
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
        if (delayDone && phoneAnswered && notiAnswered && configReady) navigateNext()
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

    /**
     * The onboarding screen to resume. Force_Set_As_Default: when the onboarding is already done and this app is no longer the
     * Home app, the Default screen asks again on every fresh launch (it leaves the stored step alone and ends at the launcher).
     */
    private fun nextScreen(): Intent {
        val target = OnboardingRouter.intent(this)
        // The "Make Gallery your home screen" notification was tapped: once the onboarding is done and Gallery is not the Home app, the
        // Default screen opens in reminder mode (system Home settings first, then the launcher). Otherwise the normal flow goes on.
        if (intent.getBooleanExtra(DefaultLauncherReminder.EXTRA_FROM_REMINDER, false)) {
            DefaultLauncherReminder.dismiss(this)
            if (OnboardingPrefs.getStep(this) == OnboardingPrefs.STEP_DONE && !LauncherNav.isHomeAppOrRoleHolder(this)) {
                return Intent(this, DefaultAppActivity::class.java).putExtra(DefaultLauncherReminder.EXTRA_FROM_REMINDER, true)
            }
        }
        if (OnboardingPrefs.getStep(this) == OnboardingPrefs.STEP_DONE && AdRemoteConfig.config.forceSetAsDefault &&
            !LauncherNav.isHomeAppOrRoleHolder(this)
        ) {
            return Intent(this, DefaultAppActivity::class.java).putExtra(DefaultAppActivity.EXTRA_FORCED_REASK, true)
        }
        return target
    }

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
                removeOldAppTasks()
                val next = nextScreen()
                if (opensSystemHomeFirst(next)) {
                    // The system Home settings open straight from the splash (which is on screen), so the Default app screen is never
                    // shown before them and the tutorial card can start while this app still has a visible window. The Default app screen
                    // follows when the settings are closed (it then skips its own first opening of them).
                    next.putExtra(DefaultAppActivity.EXTRA_SYSTEM_SHOWN, true)
                    pendingAfterSystem = next
                    if (systemHome.requestSettings()) return@postOnAnimation
                    pendingAfterSystem = null
                    next.removeExtra(DefaultAppActivity.EXTRA_SYSTEM_SHOWN)
                }
                startActivity(next)
                suppressTransition()
                finish()
                suppressTransition()
            }
        }
    }

    /** The first opening of the Default app screen (not a forced re-ask): Android's Home settings come first. */
    private fun opensSystemHomeFirst(next: Intent): Boolean =
        next.component?.className == DefaultAppActivity::class.java.name && !next.getBooleanExtra(DefaultAppActivity.EXTRA_FORCED_REASK, false)

    private val systemHome = DefaultHomeRequest(this) { onSystemHomeClosed() }
    private var pendingAfterSystem: Intent? = null

    /** The Home settings opened from the splash are closed again: on to the Default app screen. */
    private fun onSystemHomeClosed() {
        val next = pendingAfterSystem ?: return
        pendingAfterSystem = null
        if (isFinishing || isDestroyed) return
        startActivity(next)
        suppressTransition()
        finish()
        suppressTransition()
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

    /**
     * When this app is no longer the Home app, an old task of it (the launcher home from the time it was the Home app) can still be
     * alive. That task is a Home type task, which Recents does not list, and the singleTask launcher home would be brought back from it
     * instead of being created in this splash's normal task. So the other tasks of the app are removed before the next screen starts.
     */
    private fun removeOldAppTasks() {
        if (LauncherNav.isHomeAppOrRoleHolder(this)) return
        // The launcher home of an old Home type task is not in the list below: it is ended through its own activity.
        com.photovideo.gallerykz.memories.launcher.LauncherHomeTasks.finishOtherHomes(this)
        try {
            val manager = getSystemService(android.app.ActivityManager::class.java) ?: return
            @Suppress("DEPRECATION")
            manager.appTasks.forEach { task ->
                if (task.taskInfo?.id != taskId) task.finishAndRemoveTask()
            }
        } catch (e: Exception) {
            // The old task simply stays.
        }
    }

    private companion object {
        const val EXTRA_FRESH = "splash_fresh_task"
        const val SPLASH_DELAY_MS = 2000L
        const val CONFIG_WAIT_MS = 5000L
    }
}
