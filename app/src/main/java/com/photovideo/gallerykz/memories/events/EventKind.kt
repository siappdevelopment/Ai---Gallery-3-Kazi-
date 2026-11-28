package com.photovideo.gallerykz.memories.events

/** The two events that open a screen: an app installed / uninstalled. */
enum class EventKind(val key: String, val notificationId: Int) {
    INSTALL("install", 9104),
    UNINSTALL("uninstall", 9101);

    companion object {
        fun fromKey(key: String?): EventKind? = entries.firstOrNull { it.key == key }
    }
}
