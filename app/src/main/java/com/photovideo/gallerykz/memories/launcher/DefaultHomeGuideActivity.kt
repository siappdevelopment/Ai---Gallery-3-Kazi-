package com.photovideo.gallerykz.memories.launcher

import android.content.Context
import android.content.Intent
import android.content.ComponentName
import android.content.pm.PackageManager
import android.util.Log
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import com.photovideo.gallerykz.memories.R
import com.photovideo.gallerykz.memories.databinding.ActivityDefaultHomeGuideBinding

/**
 * A short tutorial drawn over the system "Default home app" settings: the app's icon and name, a hint and a
 * hand tapping the radio. It lasts [SHOW_MS] and then goes away by itself. It can neither be touched nor take
 * focus, so every tap and the Back key still reach the settings screen underneath.
 *
 * It is a translucent activity. The system settings often open their real screen a moment after they are started (and that
 * screen would cover an activity opened at the same time), so the activity is opened again shortly after; the first, covered
 * one closes itself as soon as it is stopped.
 */
class DefaultHomeGuideActivity : com.photovideo.gallerykz.memories.helper.BaseLocaleActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private val dismiss = Runnable { closeGuide() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Not focusable and not touch-modal: taps outside the card go straight to the settings screen, and the
        // window is told about them (ACTION_OUTSIDE) so it can close. A tap on the card itself closes it too.
        window.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        )
        // The window is only as big as the card (taps outside it reach the settings), centred; the theme dims behind it.
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        window.setGravity(Gravity.CENTER)
        Log.d(TAG, "guide activity created")
        val binding = ActivityDefaultHomeGuideBinding.inflate(layoutInflater)
        setContentView(binding.root)
        fill(binding)
        binding.guideCard.setOnClickListener { closeGuide() }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            closeGuide()
            return false
        }
        return super.onTouchEvent(event)
    }

    /** Safe to call any number of times (timer, tap, stop). */
    private fun closeGuide() {
        // The user saw it (timer, tap): no more attempts to show it again.
        seen = true
        if (!isFinishing && !isDestroyed) finish()
    }

    override fun onStart() {
        super.onStart()
        handler.removeCallbacks(dismiss)
        handler.postDelayed(dismiss, SHOW_MS)
    }

    override fun onResume() {
        super.onResume()
        alive = true
    }

    override fun onPause() {
        // Covered (or left) already at pause, long before the stop: a new attempt may be made at once.
        alive = false
        super.onPause()
    }

    override fun onStop() {
        // Covered by the settings screen, or the user went elsewhere: never leave the guide behind.
        handler.removeCallbacks(dismiss)
        alive = false
        Log.d(TAG, "guide activity stopped (covered or left), it closes")
        if (!isFinishing) finish()
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacks(dismiss)
        super.onDestroy()
    }

    companion object {
        private const val TAG = "KaziGuide"
        private const val SHOW_MS = 2_000L
        private const val DEBOUNCE_MS = 3_000L
        private val ATTEMPTS_MS = longArrayOf(150L, 250L, 350L, 450L, 600L, 800L, 1100L, 1500L, 2000L, 3000L)
        private const val ATTEMPT_GAP_MS = 500L
        private var lastAttemptAt = 0L

        private val handler = Handler(Looper.getMainLooper())
        private var lastShownAt = 0L

        // The activity guide is on screen / was shown to the end. On a first launch the system settings can take over a second to come up
        // (cold start), so a guide started before they are in front is covered and closed at once; the attempts below repeat until one
        // really stays in front, instead of the two fixed attempts that could both land too early or be refused.
        @Volatile private var alive = false
        @Volatile private var seen = false

        /**
         * Call right after the system Default home settings were started. A second call within a few seconds
         * (a double tap) does nothing.
         */
        fun show(context: Context) {
            Log.d(TAG, "show() called")
            val now = SystemClock.elapsedRealtime()
            if (lastShownAt != 0L && now - lastShownAt < DEBOUNCE_MS) {
                Log.d(TAG, "show() ignored: called again within ${DEBOUNCE_MS}ms")
                return
            }
            lastShownAt = now
            seen = false
            val app = context.applicationContext
            // Attempts while no guide is in front and none was shown yet (see `alive`). Not at once: a guide started together with the
            // settings lies under the screen they forward to a moment later and is covered. Later, this app is no longer the top app
            // and phones that block background starts (HyperOS / MIUI) refuse the guide, so the attempts are dense in the short
            // window after the settings were requested.
            for (delay in ATTEMPTS_MS) {
                handler.postDelayed({
                    val now = SystemClock.elapsedRealtime()
                    // Not while the guide started a moment ago is still coming up (it would be a second copy).
                    if (!seen && !alive && now - lastAttemptAt > ATTEMPT_GAP_MS) {
                        lastAttemptAt = now
                        startActivityGuide(app)
                    }
                }, delay)
            }
        }

        private fun startActivityGuide(context: Context) {
            try {
                context.startActivity(
                    Intent(context, DefaultHomeGuideActivity::class.java)
                        .addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or
                                Intent.FLAG_ACTIVITY_NO_HISTORY or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                        )
                )
            } catch (e: Exception) {
                Log.w(TAG, "guide activity could not start: ${e.javaClass.simpleName} (the system may block starting it while the settings screen is in front)")
            }
        }

        /** The name the system lists for this app's Home screen: the launcher activity's own label (the app name when it has none). */
        private fun systemLabel(context: Context): CharSequence = try {
            val pm = context.packageManager
            pm.getActivityInfo(ComponentName(context, LauncherHomeActivity::class.java), 0).loadLabel(pm)
        } catch (e: Exception) {
            context.getString(R.string.app_name)
        }

        /** The app's real icon and name, so nothing in the guide is hardcoded. */
        private fun fill(binding: ActivityDefaultHomeGuideBinding) {
            val context = binding.root.context
            binding.guideTitle.text = systemLabel(context)
            try {
                binding.guideAppIcon.setImageDrawable(context.packageManager.getApplicationIcon(context.packageName))
            } catch (e: PackageManager.NameNotFoundException) {
                // No icon to show; the name and the hint still explain what to tap.
            }
        }
    }
}
