package com.photovideo.gallerykz.memories.events

import android.content.Context

/** Which event screens are switched on (both by default). */
object EventPrefs {

    private const val FILE = "event_screens"

    /** The config's flag of the kind (all on until a config is loaded) and the local switch. */
    fun isEnabled(context: Context, kind: EventKind): Boolean {
        val c = com.photovideo.gallerykz.memories.ads.AdRemoteConfig.config
        val remote = when (kind) {
            EventKind.INSTALL -> c.installShow
            EventKind.UNINSTALL -> c.uninstallShow
        }
        if (!remote) return false
        return try {
            context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("show_" + kind.key, true)
        } catch (e: Exception) {
            true
        }
    }
}
