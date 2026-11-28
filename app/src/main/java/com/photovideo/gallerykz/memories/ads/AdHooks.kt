package com.photovideo.gallerykz.memories.ads

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.LifecycleOwner
import com.photovideo.gallerykz.memories.helper.SystemNav

/** How a screen joins the ad system: one line after `setContentView`. */
object AdHooks {

    /**
     * Gives [screen] its bottom ad (below the screen's own content, moved up over the system bar) and its Back interstitial.
     * Nothing changes on a screen whose block is off, except that the Back hook stays ready for a later config.
     */
    fun install(activity: AppCompatActivity, screen: AdScreen, large: Boolean = false, navWithBigNative: Boolean = false, darkAd: Boolean = false) {
        // The screen counts its clicks (opening another screen) for the click interstitial through the base class.
        (activity as? AdAwareActivity)?.adScreen = screen
        try {
            val spec = { SlotSpec.of(AdRemoteConfig.config.screen(screen), "slot_${screen.name}", large) }
            attachBottom(activity, spec(), navWithBigNative, darkAd, liveSpec = spec)
            attachBackAd(activity, screen)
        } catch (e: Exception) {
            android.util.Log.w("KaziAds", "ads for ${screen.name} could not be attached: $e")
        }
    }

    /** The screen's content gets a container below it; the container is only visible while an ad is. */
    fun attachBottom(activity: AppCompatActivity, screen: AdScreen, large: Boolean = false): AdSlot? =
        attachBottom(activity, SlotSpec.of(AdRemoteConfig.config.screen(screen), "slot_${screen.name}", large))

    /** [navWithBigNative]: the system navigation bar is shown while the ad is a big native ad (else it stays hidden). */
    /** [liveSpec]: the place follows the config; a screen opened before the config arrived still gets its ad when it does. */
    fun attachBottom(
        activity: AppCompatActivity, spec: SlotSpec, navWithBigNative: Boolean = false, darkAd: Boolean = false,
        liveSpec: (() -> SlotSpec)? = null, noQuiz: Boolean = false,
    ): AdSlot? {
        if (!spec.show && (liveSpec == null || AdRemoteConfig.loaded)) return null
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return null
        val child = content.getChildAt(0) ?: return null
        content.removeView(child)
        val wrapper = LinearLayout(activity)
        wrapper.orientation = LinearLayout.VERTICAL
        wrapper.addView(child, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val container = FrameLayout(activity)
        container.visibility = View.GONE
        // A dark ad sits on a dark strip too (the viewer's own background), so no light band shows around it.
        if (darkAd) {
            // The strip takes the screen's own dark background (the screen's root colour), else the viewer's dark.
            val screenColor = (child.background as? android.graphics.drawable.ColorDrawable)?.color
            container.setBackgroundColor(screenColor ?: androidx.core.content.ContextCompat.getColor(activity, com.photovideo.gallerykz.memories.R.color.viewer_background))
        }
        wrapper.addView(container, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(wrapper, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // While an ad is there it sits above the system navigation bar and the content above it does not add the bar again.
        var hiddenByKeyboard = false
        ViewCompat.setOnApplyWindowInsetsListener(wrapper) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // With the keyboard open the ad steps aside, so a screen with a search field is not squeezed between the two.
            val keyboard = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (keyboard && container.visibility == View.VISIBLE) {
                hiddenByKeyboard = true
                container.visibility = View.GONE
            } else if (!keyboard && hiddenByKeyboard) {
                hiddenByKeyboard = false
                container.visibility = View.VISIBLE
                wrapper.post { ViewCompat.requestApplyInsets(wrapper) }
            }
            if (container.visibility == View.VISIBLE) {
                // 10dp above the ad, so it never touches the content (the media) over it.
                container.setPadding(0, (10 * activity.resources.displayMetrics.density).toInt(), 0, bars.bottom)
                WindowInsetsCompat.Builder(insets)
                    .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(bars.left, bars.top, bars.right, 0))
                    .build()
            } else {
                container.setPadding(0, 0, 0, 0)
                insets
            }
        }
        val slot = AdSlot(
            activity, container, activity, spec,
            onVisibility = { wrapper.post { ViewCompat.requestApplyInsets(wrapper) } },
            onBigNative = { big -> if (navWithBigNative) SystemNav.setVisible(activity, big) },
            darkAd = darkAd,
            liveSpec = liveSpec,
            noQuiz = noQuiz,
        )
        slot.start()
        return slot
    }

    /** The container with id `adContainer` of an onboarding layout, if the layout has one. */
    fun adContainer(activity: Activity): ViewGroup? {
        val id = activity.resources.getIdentifier("adContainer", "id", activity.packageName)
        return if (id != 0) activity.findViewById(id) else null
    }

    /**
     * Back: when this screen's back interstitial is due, the ad shows first and the Back goes on after it; otherwise the Back is
     * handled as if this hook was not there.
     */
    fun attachBackAd(activity: AppCompatActivity, screen: AdScreen) {
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val pass = {
                    isEnabled = false
                    activity.onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
                if (!ScreenInterAds.counts(screen, back = true)) {
                    pass()
                    return
                }
                ScreenInterAds.onBack(activity, screen) { if (!activity.isFinishing && !activity.isDestroyed) pass() }
            }
        }
        activity.onBackPressedDispatcher.addCallback(activity, callback)
    }

    /** A click that opens something: the click interstitial may come first, then [open] runs. */
    fun onClick(activity: Activity, screen: AdScreen, open: () -> Unit) = ScreenInterAds.onClick(activity, screen, open)
}
