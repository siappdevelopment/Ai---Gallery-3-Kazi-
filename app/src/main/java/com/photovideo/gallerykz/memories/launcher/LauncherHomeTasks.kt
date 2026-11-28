package com.photovideo.gallerykz.memories.launcher

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.lang.ref.WeakReference

/**
 * Keeps track of the launcher homes that are alive in this process (one per task), so a Home type task left over from the time this
 * app was the Home app can be ended (see [finishOtherHomes]).
 */
object LauncherHomeTasks {

    /** The launcher homes that are alive in this process (one per task). */
    private val homes = ArrayList<WeakReference<Activity>>()

    fun install(application: Application) {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (activity is LauncherHomeActivity) synchronized(homes) { homes.add(WeakReference(activity)) }
            }

            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) {
                synchronized(homes) { homes.retainAll { it.get() != null && it.get() !== activity } }
            }
        })
    }

    /**
     * Ends every launcher home (with its whole task) that is not in [keep]'s task. The Home type task made while this app was the Home app
     * is not in the app task list the system hands out, and its home would be brought back instead of a new one being created in the
     * normal task (which Recents lists); only the activity itself can end that task.
     */
    fun finishOtherHomes(keep: Activity) {
        val others = synchronized(homes) { homes.mapNotNull { it.get() } }
        others.forEach { home ->
            if (home.taskId != keep.taskId && !home.isFinishing) {
                android.util.Log.d("LauncherHomeTasks", "ending the old launcher home task ${home.taskId}")
                home.finishAndRemoveTask()
            }
        }
    }
}
