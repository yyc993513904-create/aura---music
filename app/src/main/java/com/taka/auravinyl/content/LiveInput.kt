package com.taka.auravinyl.content

import android.content.Context

/** Only one opted-in source at a time. Never read the global mix. */
internal class LiveInput(ctx: Context) {
    private val source = AuraSessionSpectrum(ctx.applicationContext)

    val status: String get() = source.status()
    val epoch: Int get() = source.epoch()
    fun start() { source.start() }
    fun startOwned(id: Int) { source.startOwned(id) }
    fun nextTrack() { source.nextTrack() }
    fun stop() { source.stop() }
    fun receiving(now: Long) = source.receiving(now)
    fun read(dst: FloatArray): Boolean = source.read(dst)
}
