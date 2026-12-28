package com.taka.auravinyl.content

import android.os.SystemClock
import com.pico.spatial.tracking.DataProvider
import com.pico.spatial.tracking.hmd.HMDTrackingData
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import java.nio.FloatBuffer

// Viewer pose sets the reference frame for the near field.
// Store only the newest sample. No Compose updates or per-frame allocations.
internal class HeadFeed {
    private companion object {
        // The native hand path can use the last measured frame for up to
        // 250 ms. Beyond 110 ms it cannot acquire a viewer or direct gaze.
        // The original callback time never changes when the buffer is read.
        const val STALE_NS = 250_000_000L
        const val RETRY_NS = 2_000_000_000L
    }

    // A new listener per acquisition keeps callbacks racing a stop from re-entering.
    private class Sample : DataProvider.DataListener<HMDTrackingData> {
        private var live = true
        private var at = 0L
        private var px=0f
        private var py=0f
        private var pz=0f
        private var x=0f; private var y=0f; private var z=0f; private var w=1f

        @Synchronized override fun onProvideData(data: HMDTrackingData) {
            if (!live) return
            val now = SystemClock.elapsedRealtimeNanos()
            val pos=data.hmdPose.position
            if (!pos.x.isFinite() || !pos.y.isFinite() || !pos.z.isFinite()) {
                clear(); return
            }
            px=pos.x; py=pos.y; pz=pos.z
            val q=data.hmdPose.rotation
            val norm=q.x*q.x+q.y*q.y+q.z*q.z+q.w*q.w
            if(norm !in .90f..1.10f){clear();return}
            x=q.x;y=q.y;z=q.z;w=q.w
            at = now
        }

        // Return the original callback time so repeatedly reading a held
        // frame cannot postpone provider recovery.
        @Synchronized fun copyFrame(p: FloatBuffer): Long {
            val age = SystemClock.elapsedRealtimeNanos()-at
            if (!live || at == 0L || age < 0L || age > STALE_NS) {
                clear()
                return 0L
            }
            // Orientation only establishes the local view basis, never a gesture.
            p.put(76,x);p.put(77,y);p.put(78,z);p.put(79,w)
            // The valid bit is still > .5. Pack the callback age in seconds
            // above one so the contact fade can budget for a stale eye point.
            // This never offsets the measured hand or delays its newest pose.
            p.put(87,1f+age*1e-9f);p.put(88,px);p.put(89,py);p.put(90,pz)
            return at
        }

        private fun clear() { at=0L; px=0f; py=0f; pz=0f }
        @Synchronized fun retire() { live=false; clear() }
    }

    // Room alignment needs the viewer pose before the first hand frame.
    // Reuse the same listener, copying only the final pose into the plane.
    private val albumView=FloatBuffer.allocate(91)
    fun prepareAlbum(plane:AlbumPlane,release:Boolean) {
        put(albumView)
        if(release)plane.align(albumView)
        for(i in 76..90)albumView.put(i,0f)
    }

    private var provider: HMDTrackingProvider? = null
    private var sample: Sample? = null
    private var lastOk = 0L
    private var retry = 0L

    // The UI thread owns provider lifetimes; never stop while holding a sample lock.
    fun put(p: FloatBuffer) {
        p.put(87,0f)
        val now = SystemClock.elapsedRealtimeNanos()
        if (now < retry) return
        try {
            if (provider == null) {
                val h = HMDTrackingProvider()
                val listener = Sample()
                provider=h; sample=listener; lastOk=now
                h.addListener(listener)
                val result=h.start()
                if (result!=DataProvider.StartResult.SUCCESS && result!=DataProvider.StartResult.PENDING) {
                    retryLater(now)
                    return
                }
            }
            val measuredAt=sample?.copyFrame(p) ?: 0L
            if (measuredAt!=0L) {
                lastOk=measuredAt
            } else if (now-lastOk > RETRY_NS) {
                retryLater(now)
            }
        } catch (_: RuntimeException) {
            retryLater(now)
        } catch (_: LinkageError) {
            retryLater(now)
        }
    }

    private fun retryLater(now: Long) {
        stop()
        retry=now+RETRY_NS
    }

    fun stop() {
        retry=0L
        val h=provider ?: return
        val receiver=sample
        sample=null; provider=null; lastOk=0L
        receiver?.retire()
        if (receiver!=null) runCatching { h.removeListener(receiver) }
        runCatching { h.stop() }
    }
}
