package com.taka.auravinyl.content

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import java.nio.ByteOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import java.nio.ByteBuffer

// No separate text model. Only original star triangles enter the letters.
internal class NebulaWords(private val assets:android.content.res.AssetManager) {
    private val script by lazy {
        runCatching { Typeface.createFromAsset(assets, "type/LXGWWenKaiLite-Regular.ttf") }
            .getOrElse { Typeface.SANS_SERIF }
    }
    private val useHandwriting = true
    private val field = direct(1024*1024)
    // Each of the two stencils owns a stable cue id, even when adjacent
    // timestamps contain exactly the same text. Only the stencil is cached.
    // Keep the reserved third stride zeroed for the existing JNI layout.
    private val strokes = direct(3*(4+2*COUNT)*4)
    private val mapped = strokes.asFloatBuffer()
    private var last = 0L
    private var clock = -1L
    private var serial = 0
    private var held: DustWindow? = null
    private var ids = IntArray(2)
    private var changed = false
    private var settleOnSeek=false
    private var travel = 0f
    private var closed = false
    private var failed = false
    private var resting = true
    private val masks = object : android.util.LruCache<String, Pair<FloatArray,Float>>(8) {}

    fun frame(world:ByteBuffer,t:Long,s:TideSession) {
        if (closed || failed) return
        val cue=held?.lines?.firstOrNull()
        val paused=!s.lyricRunning
        val dt=if(last==0L) .016f else ((t-last)*1e-9f).coerceIn(.001f,.06f)
        last=t
        val ms=s.dustTime + if(paused) 0L else ((t-s.lyricAtNs)/1000000L).coerceIn(0L,40L)
        if(cue==null && resting){clock=ms;return}
        val jump=clock<0 || ms-clock !in -125L..220L
        val delta=if(paused) 0f else if(jump) dt else ((ms-clock)*.001f).coerceIn(0f,.055f)
        clock=ms
        if(changed) {
            changed=false
            settleOnSeek=paused && cue!=null && ms>=cue.start
            val until=cue?.let { (it.start-ms)*.001f } ?: 0f
            travel=when {
                cue==null -> .48f
                until>0f -> until.coerceIn(.065f,1.02f)
                else -> (cue.span*.00051f).coerceIn(.065f,if(resting) .36f else .42f)
            }
        }
        try {
            val signature=ids[0]
            val count=TideKernel.ink(field,world,strokes,dt,
                if(signature==0 || (paused && settleOnSeek)) dt else delta,travel)
            if(count<0) error("bad star buffer")
            resting=count==0
            if(!paused)settleOnSeek=false
        } catch (_:Exception){
            failed=true
            Log.w("TideRide","Star geometry unavailable")
        }
    }

    // Prepare coordinates only. The future line owns no particles and draws nothing.
    suspend fun prepare(text:String) {
        if(closed || failed || text.isBlank() || masks.get(text)!=null)return
        try {
            val mask=withContext(Dispatchers.Default) {
                val pts=FloatArray(2*COUNT)
                pts to raster(text,pts,if(useHandwriting) script else Typeface.SANS_SERIF,useHandwriting)
            }
            if(!closed)masks.put(text,mask)
        } catch(e:CancellationException){ throw e }
          catch(_:Exception) { /* Retry on demand if still relevant. */ }
    }

    private fun clearRows(){
        if(held==null)return
        held=null
        changed=true
        ids.fill(0)
        for(row in 0..1) mapped.put(row*(4+2*COUNT),0f)
    }

    suspend fun show(window:DustWindow?,current:()->Boolean){
        if(closed || failed)return
        if(window==null){clearRows();return}
        if(held?.lines?.first()?.key != window.lines.first().key) clearRows()
        try {
            val ready=window.lines.map { line ->
                prepare(line.text)
                masks.get(line.text) ?: error("No stroke addresses")
            }
            if(closed || failed || !current())return
            val nextIds=IntArray(2)
            for(row in 0..1){
                mapped.position(row*(4+2*COUNT))
                if(row>=ready.size || ready[row].second<=0f){mapped.put(0f);continue}
                val line=window.lines[row]
                val prior=held?.lines?.indexOfFirst { it.start==line.start && it.text==line.text } ?: -1
                if(prior>=0 && ids[prior]!=0) nextIds[row]=ids[prior] else {
                    serial=serial%1000000+1
                    nextIds[row]=serial
                }
                val points=ready[row].first
                var height=0f
                for(i in 1 until points.size step 2) height=maxOf(height,kotlin.math.abs(points[i]-.5f))
                mapped.put(nextIds[row].toFloat()).put(ready[row].second)
                    .put(line.span*.001f).put(height).put(points)
            }
            held=window
            ids=nextIds
            changed=true
        } catch(e:CancellationException){throw e}
          catch(_:Exception) {clearRows();Log.w("TideRide","No stroke addresses")}
    }
    fun close(){ closed=true; masks.evictAll() }

    private companion object {
        const val WIDTH=1664
        const val HEIGHT=256
        const val COUNT=8192
        fun direct(n:Int) = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())

        // Sorted stroke samples let each local cluster recruit nearby dust.
        fun sample(image:Bitmap, points:FloatArray):Float {
            val pixels=IntArray(WIDTH*HEIGHT)
            image.getPixels(pixels,0,WIDTH,0,0,WIDTH,HEIGHT)
            val occupied=IntArray(WIDTH)
            var n=0
            var extent=0
            for(y in 0 until HEIGHT)for(x in 0 until WIDTH){
                if((pixels[y*WIDTH+x] ushr 24)<92)continue
                occupied[x]++
                n++
                extent=maxOf(extent,kotlin.math.abs(x-WIDTH/2))
            }
            if(n==0) {points.fill(.5f);return 0f}
            val seq=IntArray(n)
            var index=0
            for(x in 0 until WIDTH)if(occupied[x]>0) for(y in 0 until HEIGHT){
                val k=y*WIDTH+x
                if((pixels[k] ushr 24)>=92) seq[index++]=k
            }
            // One site per real triangle. Balance the samples in the stroke
            // interiors on the worker, otherwise sparse letters get clumps and holes.
            val sites=2016
            val xs=FloatArray(sites)
            val ys=FloatArray(sites)
            val next=IntArray(sites)
            val pitch=6
            val cols=(WIDTH+pitch-1)/pitch
            val rows=(HEIGHT+pitch-1)/pitch
            val heads=IntArray(cols*rows)
            val sx=FloatArray(sites)
            val sy=FloatArray(sites)
            val mass=FloatArray(sites)
            var seed=23627
            for(i in 0 until sites) {
                seed=seed*1664525+1013904223
                val a=(seed ushr 8)/16777216f
                val pos=seq[(((i+.28f+.44f*a)/sites)*n).toInt().coerceIn(0,n-1)]
                xs[i]=pos%WIDTH+a
                ys[i]=pos/WIDTH+.5f
            }
            repeat(3) {
                heads.fill(-1)
                sx.fill(0f);sy.fill(0f);mass.fill(0f)
                for(j in 0 until sites) {
                    val cell=ys[j].toInt()/pitch*cols+xs[j].toInt()/pitch
                    next[j]=heads[cell]
                    heads[cell]=j
                }
                for(raw in seq) {
                    val x=raw%WIDTH+.5f
                    val y=raw/WIDTH+.5f
                    val u=x.toInt()/pitch
                    val v=y.toInt()/pitch
                    var best=-1
                    var cost=121f
                    for(by in maxOf(0,v-1)..minOf(rows-1,v+1))for(bx in maxOf(0,u-1)..minOf(cols-1,u+1)){
                        var j=heads[by*cols+bx]
                        while(j>=0){
                            val dx=xs[j]-x
                            val dy=ys[j]-y
                            val d=dx*dx+dy*dy
                            if(d<cost){best=j;cost=d}
                            j=next[j]
                        }
                    }
                    if(best>=0){sx[best]+=x;sy[best]+=y;mass[best]+=1f}
                }
                for(j in 0 until sites)if(mass[j]>0f){
                    xs[j]+=.92f*(sx[j]/mass[j]-xs[j])
                    ys[j]+=.92f*(sy[j]/mass[j]-ys[j])
                }
            }
            // Preserve horizontal transport order and the existing native address space.
            for(i in 0 until COUNT){
                val j=i*sites/COUNT
                points[2*i]=xs[j]/WIDTH
                points[2*i+1]=ys[j]/HEIGHT
            }
            return 2f*extent/WIDTH
        }

        fun raster(text: String,points:FloatArray,face:Typeface,hand:Boolean): Float {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                textLocale=java.util.Locale.SIMPLIFIED_CHINESE
                typeface=face
                isDither=true
                if(!hand) {
                    pathEffect=android.graphics.CornerPathEffect(1.85f)
                    strokeJoin=Paint.Join.ROUND
                    strokeCap=Paint.Cap.ROUND
                }
                color = android.graphics.Color.WHITE
                letterSpacing = if(text.length>30) .025f else if(hand) .089f else .066f
            }
            // One time stamp occupies one baseline, even with a translation
            // or a long phrase. Fit to the line before trimming pathological
            // payloads. Don't change the size of the other row.
            val source=text.replace('\n',' ').replace('\r',' ').replace('\u2028',' ').replace('\u2029',' ')
            val limit=WIDTH-104f
            val normal=if(hand)90f else 81f
            paint.textSize=normal
            if(paint.measureText(source)>limit)paint.letterSpacing=.009f
            val fitted=normal*limit/paint.measureText(source).coerceAtLeast(1f)
            paint.textSize=fitted.coerceIn(60f,normal)
            paint.textScaleX=(limit/paint.measureText(source).coerceAtLeast(1f)).coerceIn(.63f,1f)
            val layout=StaticLayout.Builder.obtain(source,0,source.length,paint,WIDTH-88)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .setMaxLines(1)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
                .build()
            val image = Bitmap.createBitmap(WIDTH,HEIGHT,Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            canvas.translate(44f,(HEIGHT-layout.height)*.5f)
            layout.draw(canvas)
            // The font is a stencil only. There is no glyph texture or text surface.
            return try { sample(image,points) } finally { image.recycle() }
        }

    }
}
