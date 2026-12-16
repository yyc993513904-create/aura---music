package com.taka.auravinyl.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.taka.auravinyl.data.BilibiliAuthManager
import com.taka.auravinyl.data.SpotifyApiClient
import com.taka.auravinyl.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        SpotifyApiClient.init(this)
        BilibiliAuthManager.init(this)
        DebugBridge.register(this)
        launch(::mainApp)
    }
}
