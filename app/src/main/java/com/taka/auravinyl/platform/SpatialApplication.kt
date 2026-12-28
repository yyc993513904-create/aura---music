package com.taka.auravinyl.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.taka.auravinyl.data.BilibiliAuthManager
import com.taka.auravinyl.data.RemoteImageCache
import com.taka.auravinyl.data.SourcePolicy
import com.taka.auravinyl.data.SpotifyApiClient
import com.taka.auravinyl.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Unity lives in a private renderer process. Only the player owns the Spatial app.
        if (Application.getProcessName() != packageName) return
        RemoteImageCache.init(this)
        SpotifyApiClient.init(this)
        if (SourcePolicy.experimentalEnabled) {
            BilibiliAuthManager.init(this)
        }
        DebugBridge.register(this)
        launch(::mainApp)
    }
}
