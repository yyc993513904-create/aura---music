package com.taka.auravinyl.content

// The Cadence trial has no saved gestures and never requests a replay.
// Keep the two input slots stable across transitions for this ABI.
@Suppress("UNUSED_PARAMETER")
internal class Keepsakes(context: android.content.Context) {
    fun identify(src:String,mediaId:String,name:String,by:String,
                 album:String="",durationMs:Long=0L,keepLive:Boolean=false) {}
    fun writeKey(p:java.nio.FloatBuffer){p.put(91,0f);p.put(92,0f)}
}
