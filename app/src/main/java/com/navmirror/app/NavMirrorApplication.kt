package com.navmirror.app

import android.app.Application
import com.google.android.libraries.places.api.Places
import dagger.hilt.android.HiltAndroidApp

/** Application entry point initializing Hilt DI and Places SDK (New). */
@HiltAndroidApp
class NavMirrorApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        val apiKey = BuildConfig.MAPS_API_KEY
        if (apiKey.isNotBlank() && !apiKey.startsWith("REPLACE_WITH") && !Places.isInitialized()) {
            Places.initializeWithNewPlacesApiEnabled(applicationContext, apiKey)
        }
    }
}
