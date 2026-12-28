package com.taka.auravinyl.content

import android.graphics.Bitmap
import android.os.SystemClock
import java.nio.FloatBuffer
import kotlinx.coroutines.*

// Only downsample the supplied player artwork, away from both frame threads.
internal class LyraColors {
    private val worker=CoroutineScope(SupervisorJob()+Dispatchers.Default)
    private class Selection(val key:String,val source:Bitmap?,val entry:Boolean,
                            val deadline:Long,val previous:IntArray?){
        @Volatile var result:IntArray?=null
        fun active(now:Long)=result ?: previous?.takeIf { now<deadline }
    }
    @Volatile private var current:Selection?=null
    private var request:Job?=null
    private var next=0L
    private var clock=0L
    private var remaining=0f
    @Synchronized private fun select(k:String,p:Bitmap?,entry:Boolean,now:Long){
        if(!worker.isActive)return
        val old=current
        // Session updates may announce the next track before its artwork.
        // Bridge a short gap; if no image arrives native fades to its default.
        // Another metadata-only update must not restart the grace period.
        val deadline=if(old?.result!=null)now+1700L else old?.deadline ?: 0L
        val candidate=Selection(k,p,entry,deadline,old?.active(now))
        current=candidate
        request?.cancel()
        if(p==null)return
        request=worker.launch {
            val result=runCatching {
                val src=if(p.config==Bitmap.Config.HARDWARE)p.copy(Bitmap.Config.ARGB_8888,false)?:return@launch else p
                val v=IntArray(1600)
                try{
                    val dst=Bitmap.createBitmap(40,40,Bitmap.Config.ARGB_8888)
                    try{
                        android.graphics.Canvas(dst).drawBitmap(src,null,android.graphics.Rect(0,0,40,40),android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                        dst.getPixels(v,0,40,0,0,40,40)
                    }finally {dst.recycle()}
                }finally {if(src!==p)src.recycle()}
                LyraPalette.lighting(v)
            }.getOrNull()
            // A late worker can only write to its own selection.
            if(isActive)candidate.result=result
        }
    }
    fun enter(k:String,poster:Bitmap?){
        select(k,poster?.takeUnless{it.isRecycled},true,SystemClock.elapsedRealtime())
    }
    fun apply(s:TideSession,p:FloatBuffer){
        val now=SystemClock.elapsedRealtime()
        if(now>=clock){
            clock=now+95
            val left=s.remainingMs?.invoke()?:-1L
            remaining=if(left in 0L..6200L)1f-left/6200f else 0f
        }
        p.put(92,remaining)
        if(now>=next && s.ramp>=.98f && s.target){
            next=now+430
            val cover=s.coverProvider?.invoke()
            val old=current
            if(cover!=null){
                val image=cover.poster?.takeUnless{it.isRecycled}
                    ?:s.art?.takeIf{s.artKey==cover.key && !it.isRecycled}
                val replace=image!=null && old?.source!==image &&
                    (old?.entry!=true || old.source==null || (old.result==null && request?.isCompleted==true))
                if(cover.key!=old?.key || replace)select(cover.key,image,false,now)
            }else if(old!=null && old.key.isNotEmpty()){
                select("",null,false,now)
            }
        }
        val color=current?.active(now) ?: run {p.put(80,-9f);return}
        // These six values occupy the retired gaze input. The negative
        // sentinel cannot pass any old positive tracking validity test.
        p.put(80,-7f)
        for(i in 0..5)p.put(81+i,color[i].toFloat())
    }
    @Synchronized fun close(){worker.cancel();current=null}
}
