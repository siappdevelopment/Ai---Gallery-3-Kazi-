package com.photovideo.gallerykz.memories.activity

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentContainerView
import com.photovideo.gallerykz.memories.R
import com.photovideo.gallerykz.memories.ads.AdAwareActivity
import com.photovideo.gallerykz.memories.ads.AdHooks
import com.photovideo.gallerykz.memories.ads.AdScreen
import com.photovideo.gallerykz.memories.fragment.GalleryPageFragment

/**
 * The Gallery home screen, opened after the splash and the onboarding. The gallery itself is [GalleryPageFragment]; this activity holds
 * it. What is opened from here counts for the click interstitial and its Back for the Back interstitial of the Main screen block
 * (`MainScreen` of the Remote Config); the page keeps its own bottom ad.
 */
class HomeActivity : AdAwareActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        adScreen = AdScreen.MAIN
        AdHooks.attachBackAd(this, AdScreen.MAIN)

        val container = FragmentContainerView(this).apply { id = R.id.galleryPageContainer }
        setContentView(container)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .setReorderingAllowed(true)
                .add(R.id.galleryPageContainer, GalleryPageFragment(), TAG)
                .commit()
        }
    }

    private companion object {
        const val TAG = "gallery_page"
    }
}
