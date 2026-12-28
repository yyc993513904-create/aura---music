package com.taka.auravinyl.content

import android.os.SystemClock
import com.pico.spatial.tracking.DataProvider
import java.nio.FloatBuffer

// A single current sample per provider, including a monotonic arrival time.
// Scoped listener instances keep a late callback out of a newly opened stage.
internal abstract class SpatialSample<T : Any> {
    // Provider objects may be pooled. Capture primitives during the callback,
    // not a reference to SDK storage that may change before the frame is built.
    private inner class Receiver : DataProvider.DataListener<T> {
        private val frame = FloatBuffer.allocate(256)
        private var at = 0L
        private var live = true
        private var lastRead = 0L
        @Synchronized override fun onProvideData(data:T) {
            if (!live) return
            val now = SystemClock.elapsedRealtimeNanos()
            invalidate(frame)
            try {
                submit(data, ((now-origin)*1e-9).toFloat(),frame)
                at=now
            } catch(_:RuntimeException) {
                at=0L
            } catch(_:LinkageError) {
                at=0L
            }
        }
        @Synchronized fun copyTo(p:FloatBuffer,newOnly:Boolean):Boolean {
            if (!live || at==0L || (newOnly && at==lastRead)) return false
            if (SystemClock.elapsedRealtimeNanos()-at !in 0L..85_000_000L) {
                invalidate(frame);at=0L
                return false
            }
            copySnapshot(frame,p)
            lastRead=at
            return true
        }
        @Synchronized fun retire() { live=false; invalidate(frame); at=0L; lastRead=0L }
    }

    // Only hand ranges. Keep head age, palette, control flags and buffer positions intact.
    protected open fun copySnapshot(src:FloatBuffer,p:FloatBuffer) {
        for(i in 64..71)p.put(i,src.get(i))
        for(i in 96..255)p.put(i,src.get(i))
    }
    private var readable=false
    fun refresh(p:FloatBuffer):Boolean = readable && receiver?.copyTo(p,true)==true

    private val origin=SystemClock.elapsedRealtimeNanos()
    private var receiver: Receiver? = null
    private var provider: DataProvider<T>? = null
    private var pendingSince=-1L
    private var retryAfter=0L
    protected abstract fun create(): DataProvider<T>
    protected abstract fun submit(data:T, time:Float, p:FloatBuffer)
    protected abstract fun invalidate(p:FloatBuffer)

    // The frame pump owns starting/stopping. Reading a missing pose is an
    // ordinary event (a blink or hands at rest), never a request for tracking.
    fun put(p:FloatBuffer) {
        readable=false
        val now=SystemClock.elapsedRealtimeNanos()
        if (now<retryAfter) return
        try {
            if (provider==null) {
                val next=create()
                val listener=Receiver()
                provider=next; receiver=listener; pendingSince=now
                next.addListener(listener)
                when(next.start()) {
                    DataProvider.StartResult.SUCCESS, DataProvider.StartResult.PENDING -> Unit
                    else -> { retry(now); return }
                }
            }
            val current=provider ?: return
            if (current.state != DataProvider.State.STARTED) {
                // A running provider can go pending and recover on its own.
                // Measure only the uninterrupted gap, not time since startup.
                if(pendingSince<0L)pendingSince=now
                if(now-pendingSince>2_000_000_000L) retry(now)
                return
            }
            pendingSince=-1L
            val listener=receiver ?: return
            listener.copyTo(p,false)
            readable=true
        } catch (_: RuntimeException) {
            invalidate(p);retry(now)
        } catch (_: LinkageError) {
            invalidate(p);retry(now)
        }
    }

    private fun retry(now:Long) { stop(); retryAfter=now+2_000_000_000L }
    fun stop() {
        readable=false
        retryAfter=0L; pendingSince=-1L
        val old=provider ?: return
        val listener=receiver
        receiver=null;provider=null
        listener?.retire()
        if(listener!=null)runCatching { old.removeListener(listener) }
        runCatching { old.stop() }
    }
}
