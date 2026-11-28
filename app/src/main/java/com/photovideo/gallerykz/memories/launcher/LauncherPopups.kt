package com.photovideo.gallerykz.memories.launcher

import android.util.Log
import androidx.activity.ComponentActivity
import com.photovideo.gallerykz.memories.ads.AdGate
import com.photovideo.gallerykz.memories.ads.AdRemoteConfig
import com.photovideo.gallerykz.memories.helper.DialogGate

/**
 * The popup of the launcher's right swipe (Home to the gallery), from the Remote Config:
 * "Make this the Home app" (`Default_App_Popup_Show` / `Default_App_Popup_Count`): the role dialog.
 * It starts only from [onExplicitEntry] (the user's swipe or tap), never from onResume, so coming back from a settings page cannot
 * fire it again. Create it as a property of the activity.
 */
class LauncherPopups(
    private val activity: ComponentActivity,
    private val defaultHome: DefaultHomeRequest,
    /** True only while the gallery page is the settled, visible page. */
    private val isGalleryVisible: () -> Boolean,
) {

    private var defaultActive = false

    /** Tells the gallery page whether the popup (or the system screen it opened) is up. */
    private val probe: () -> Boolean = { isActive }

    init {
        DialogGate.popupProbe = probe
    }

    /** True while the popup (or the system screen it opened) is up: nothing else (the swipe ad) should cover it. */
    val isActive: Boolean get() = defaultActive

    /**
     * The user swiped or tapped to the gallery. Starts the Home popup.
     * @return true when the popup started (the swipe ad then yields).
     */
    fun onExplicitEntry(): Boolean {
        if (isActive) return true
        if (activity.isFinishing || activity.isDestroyed) return false
        // The media access comes first: no popup while a permission dialog is open or the media question is still to be asked (it is then
        // asked as the page opens); the popup follows on a later swipe.
        if (DialogGate.permissionOpen() || DialogGate.mediaPending(activity)) {
            Log.d(TAG, "no popup: permission dialog open=${DialogGate.permissionOpen()}, media still to ask=${DialogGate.mediaPending(activity)}")
            return false
        }
        return maybeShowDefaultHome()
    }

    fun onDestroy() {
        if (DialogGate.popupProbe === probe) DialogGate.popupProbe = null
        defaultActive = false
        AdGate.release(ADS_HOLD)
    }

    /** Called when the Home role / settings attempt is over. */
    fun onDefaultResult() {
        val was = defaultActive
        defaultActive = false
        releaseAdsIfIdle()
        // The permission questions that waited for this popup go on.
        if (was) DialogGate.popupEnded()
    }

    /** The ads come back once the popup flow is closed. */
    private fun releaseAdsIfIdle() {
        if (!isActive) AdGate.release(ADS_HOLD)
    }

    private fun maybeShowDefaultHome(): Boolean {
        val c = AdRemoteConfig.config
        if (!c.defaultPopupShow || !isGalleryVisible()) {
            Log.d(TAG, "no Home popup: Default_App_Popup_Show=${c.defaultPopupShow}, gallery page settled=${isGalleryVisible()}")
            return false
        }
        if (LauncherNav.isHomeAppOrRoleHolder(activity)) return false
        if (!AdGate.intervalElapsed(activity, KEY_DEFAULT, c.defaultPopupPerDay, zeroIsAlways = true)) {
            Log.d(TAG, "no Home popup: its interval has not passed (Default_App_Popup_Count=${c.defaultPopupPerDay})")
            return false
        }
        if (LauncherNav.defaultHomeIntent(activity) == null) return false

        AdGate.markShown(activity, KEY_DEFAULT)
        defaultActive = true
        // No ad while the Home app dialog (or the system screen it opens) is up.
        AdGate.hold(ADS_HOLD)
        defaultHome.request()
        // The request did not start (it toasts the failure itself): nothing is open, so nothing is pending.
        if (!defaultHome.isInFlight) {
            defaultActive = false
            releaseAdsIfIdle()
        }
        Log.d(TAG, "Home popup started=$defaultActive")
        return defaultActive
    }

    private companion object {
        const val TAG = "LauncherPopups"
        const val ADS_HOLD = "launcher_popups"
        const val KEY_DEFAULT = "default_app_popup"
    }
}
