package com.taka.auravinyl.platform

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.taka.auravinyl.data.SpotifyApiClient

/**
 * Lightweight translucent callback receiver for Spotify PKCE OAuth (`auramusic://callback`).
 * Exchanges the authorization code in SpotifyApiClient and brings the PICO spatial window back to front
 * without disturbing PICO's SpatialLaunchActivity lifecycle.
 */
class SpotifyAuthCallbackActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        Log.i("AuraSpotifyAuth", "Callback received uri=$uri")
        if (uri != null && uri.scheme == "auramusic") {
            SpotifyApiClient.handleCallbackUri(applicationContext, uri)
        }
        val back = packageManager.getLaunchIntentForPackage(packageName)
        if (back != null) {
            back.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(back)
        }
        finish()
    }
}
