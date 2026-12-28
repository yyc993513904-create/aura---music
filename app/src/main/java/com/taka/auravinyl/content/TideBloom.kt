package com.taka.auravinyl.content

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.findRootCoordinates
import com.pico.spatial.ui.geometry.Offset3D
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import com.pico.spatial.ui.foundation.layout.offset
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ViewCoordinateSpace
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import kotlin.math.*

internal fun easeBloom(t:Float):Float {
    val u=t.coerceIn(0f,1f)
    return u*u*(3f-2f*u)
}

// A view with no model. It only converts the physical extent of the moving
// album panel into stage space, including the window's rotation and scale.
@Composable internal fun AlbumRegistration(s:TideSession,modifier:Modifier){
    val size=remember { intArrayOf(0,0) }
    val origin=remember(s) { Entity() }
    var read by remember(s) { mutableStateOf<((Float)->AlbumHit)?>(null) }
    SpatialView(modifier=modifier.onGloballyPositioned {
        s.albumRect=it.boundsInRoot()
        size[0]=it.size.width;size[1]=it.size.height
    },initial={content,_ ->
        content.addEntity(origin)
        val sample: (Float) -> AlbumHit = { scale ->
            // A raised spatial layer has its own backing surface. A pulse
            // magnifies the artwork inside that fixed viewport. Compose
            // bounds alone include the pixels which the shell clips.
            val viewport=s.albumRect.takeIf { s.albumDepth.value!=0f && !it.isEmpty }
            val low=(1f-if(viewport==null)scale else min(1f,scale))*.5f
            val high=1f-low
            fun at(x:Float,y:Float):Vector3{
                return content.convertPosition(Vector3(x*size[0],y*size[1],0f), ViewCoordinateSpace.Local,content.localSpatialCoordinateSpace)
            }
            // The player may have culled the hidden registration view before
            // the visible surface detaches. Keep the two paths independent.
            val points=runCatching {
                check(size[0]>0 && size[1]>0)
                arrayOf(at(low,low),at(high,low),at(low,high),at(high,high),at(.5f,.5f))
            }.getOrElse { emptyArray() }
            val layer=s.albumSurface?.takeIf{it.isAttached && it.size.width>0 && it.size.height>0}
            if(layer==null)AlbumHit(origin,points) else runCatching {
                val w=layer.size.width.toFloat();val h=layer.size.height.toFloat()
                val a=layer.localToRoot(Offset.Zero);val b=layer.localToRoot(Offset(w,h))
                val painted=Rect(a.x,a.y,b.x,b.y)
                val rect=viewport?.let{painted.intersect(it)} ?: painted
                check(rect.width>0f && rect.height>0f && rect.width.isFinite() && rect.height.isFinite())
                val uv=Rect((rect.left-a.x)/painted.width,(rect.top-a.y)/painted.height,
                    (rect.right-a.x)/painted.width,(rect.bottom-a.y)/painted.height)
                // Query the painted Compose node, not the invisible SpatialView.
                // The PICO compositor supplies all three Stage coordinates,
                // including the video layer's real panel elevation.
                val surface=runCatching {
                    val toMetres=requireNotNull(s.albumStage)
                    fun stage(x:Float,y:Float):Vector3{
                        val p=requireNotNull(layer.localToStage(Offset3D(x,y,0f)))
                        return toMetres(Vector3(p.x,p.y,p.z))
                    }
                    val x0=w*uv.left;val x1=w*uv.right
                    val y0=h*uv.top;val y1=h*uv.bottom
                    arrayOf(stage(x0,y0),stage(x1,y0),stage(x0,y1),stage(x1,y1),stage((x0+x1)*.5f,(y0+y1)*.5f))
                }.getOrNull()?.takeIf { AlbumPlane.valid(it) }
                val root=layer.findRootCoordinates().size
                AlbumHit(origin,points,rect,surface,
                    (rect.center.x-root.width*.5f)/rect.width,
                    (root.height*.5f-rect.center.y)/rect.height,uv.takeIf { rect!=painted })
            }.getOrElse { AlbumHit(origin,points) }
        }
        read=sample
        s.registration=sample
    })
    DisposableEffect(s){ onDispose {
        if(s.registration===read){s.registration=null;s.albumRect=Rect.Zero;s.albumSurface=null}
        origin.removeFromParent()
    } }
}

internal class TideBloom(val portrait:Bitmap,val rect:Rect) {
    companion object {
        // Crop once on the preparation worker, after blending the poster
        // with the moving frame. Keep the sub-pixel trim on both edges.
        fun visibleFrame(frame:Bitmap,uv:Rect?):Bitmap {
            if(uv==null || uv.isEmpty)return frame
            val w=frame.width/uv.width;val h=frame.height/uv.height
            val x=-uv.left*w;val y=-uv.top*h
            val visible=Bitmap.createBitmap(frame.width,frame.height,Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(visible).drawBitmap(frame,null,android.graphics.RectF(x,y,x+w,y+h),
                android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
            return visible
        }
        // Match the player’s centre crop and 7% overscan, including on a
        // non-square jacket. Do not destroy or mutate the player-owned image.
        fun holdPoster(art:Bitmap,requestedSide:Int=0):Bitmap {
            val readable=if(art.config==Bitmap.Config.HARDWARE)
                requireNotNull(art.copy(Bitmap.Config.ARGB_8888,false)) else art
            try {
                val sourceSize=min(readable.width,readable.height)
                val side=if(requestedSide>0)requestedSide else min(sourceSize,1536)
                val image=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
                val scale=side*1.07f/sourceSize
                val dx=(side-readable.width*scale)*.5f
                val dy=(side-readable.height*scale)*.5f
                val dst=android.graphics.RectF(dx,dy,side-dx,side-dy)
                android.graphics.Canvas(image).drawBitmap(readable,null,dst,
                    android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                return image
            }finally{if(readable!==art)readable.recycle()}
        }
        // On the PICO 6.3 renderer TextureView.getBitmap copies the whole
        // video buffer, including guard bands outside its centre crop.
        // Request enough samples to avoid stretching a half-width crop.
        fun screenFrame(view:android.view.TextureView,side:Int):Bitmap? {
            val m=FloatArray(9)
            view.getTransform(null).getValues(m)
            val sx=m[0]
            val sy=m[4]
            if(!sx.isFinite() || !sy.isFinite() || sx<1f || sy<1f ||
                !m[2].isFinite() || !m[5].isFinite())return null
            if(sx==1f && sy==1f)return view.getBitmap(side,side)
            val w=(side*sx).roundToInt().coerceIn(side,side*2)
            val h=(side*sy).roundToInt().coerceIn(side,side*2)
            val raw=view.getBitmap(w,h) ?: return null
            try {
                val square=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
                val x=m[2]*side/view.width
                val y=m[5]*side/view.height
                val crop=android.graphics.RectF(x,y,x+side*sx,y+side*sy)
                android.graphics.Canvas(square).drawBitmap(raw,null,crop,
                    android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                return square
            } finally {raw.recycle()}
        }
        // TextureView.getBitmap cannot include the parent layer's
        // animated opacity. Composite only at entry, never in the 90 Hz loop.
        fun blendMotion(poster:Bitmap?,motion:Bitmap,opacity:Float):Bitmap {
            val alpha=(opacity*255f).roundToInt().coerceIn(0,255)
            if(alpha==255 && !motion.hasAlpha())return motion
            val side=motion.width
            val image=poster?.takeUnless{it.isRecycled}?.let{holdPoster(it,side)}
                ?: Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
            val paint=android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            paint.alpha=alpha
            android.graphics.Canvas(image).drawBitmap(motion,null,
                android.graphics.RectF(0f,0f,side.toFloat(),side.toFloat()),paint)
            return image
        }
    }
    // Hold at the real cover. Expansion begins only once each cell is free.
    val picture=portrait.asImageBitmap()
    private val side=128
    private val n=side*side
    val veil:ImageBitmap
    val source=FloatArray(n*3)
    val path=FloatArray(n*12)
    val colors=IntArray(n)
    // Two basis fields for an unbroken continuum of motion. Coordinates
    // are functions of each original pixel. Never select by section or time.
    val current=FloatArray(n*12)
    var pressure=0f;private set
    fun voice(s:TideSession){
        val m=s.music
        pressure=if(s.target)m.openness else easeBloom(.94f*m.breath+.29f*m.openness+.14f*m.lead)
        for(i in 0 until n){
            val k=i*12
            val lag=current[k]+(current[k+1]-current[k])*pressure
            path[k]=lag
        }
    }
    // Integer permutation decorrelates row order from the four original
    // instrumental groups. Each slot takes exactly one pixel, never reseeded.
    private fun cell(i:Int):Int{
        val k=(i*9391+3319) and 16383
        return k xor (k ushr 7)
    }
    private fun hash(k:Int):Float {
        var j=k*0x45d9f3b
        j=(j xor (j ushr 16))*0x45d9f3b
        return ((j xor (j ushr 16)) and 65535)/65535f
    }
    // Stable stratification. The mask retains one phase per cell, while the
    // sub-cell origin remains the same for both directions of travel.
    private fun uOf(i:Int,j:Int)=((j and 127)+.5f+.86f*(hash(i+17637)-.5f))/128f
    private fun vOf(i:Int,j:Int)=((j ushr 7)+.5f+.86f*(hash(i+37291)-.5f))/128f
    // Convert the downsampled frame once. Keep the neutral atlas and the
    // particle's own colour separate, including on the return trip.
    private fun linear(c:Int):Float {
        val v=(c and 255)/255f
        return v*(.16f+.84f*v)
    }
    // A single large bilinear downscale aliases the jacket into bright
    // blocks. Halve in steps, then sample at the particle's actual fractional
    // origin. Keep the full-resolution bitmap for the foreground itself.
    private fun palette():IntArray {
        val width=side*2
        var tile=portrait
        while(tile.width>width || tile.height>width){
            val next=Bitmap.createScaledBitmap(tile,max(width,(tile.width+1)/2),
                max(width,(tile.height+1)/2),true)
            if(tile!==portrait && tile!==next)tile.recycle()
            tile=next
        }
        val w=tile.width
        val h=tile.height
        val pixels=IntArray(w*h)
        tile.getPixels(pixels,0,w,0,0,w,h)
        if(tile!==portrait)tile.recycle()
        return IntArray(n){ i ->
            val j=cell(i)
            val u=(uOf(i,j)*w-.5f).coerceIn(0f,w-1f)
            val v=(vOf(i,j)*h-.5f).coerceIn(0f,h-1f)
            val x=u.toInt();val y=v.toInt()
            val x1=min(x+1,w-1);val y1=min(y+1,h-1)
            val a=pixels[y*w+x];val b=pixels[y*w+x1]
            val c=pixels[y1*w+x];val d=pixels[y1*w+x1]
            var rgb=0
            for(shift in 0..16 step 8){
                // getPixels returns straight ARGB. If no poster arrived yet,
                // transparent video must not contribute full-strength pigment.
                val l=((a ushr shift) and 255)*(a ushr 24)/255f
                val r=((b ushr shift) and 255)*(b ushr 24)/255f
                val p=((c ushr shift) and 255)*(c ushr 24)/255f
                val q=((d ushr shift) and 255)*(d ushr 24)/255f
                val top=l+(r-l)*(u-x)
                val bottom=p+(q-p)*(u-x)
                rgb=rgb or ((top+(bottom-top)*(v-y)).roundToInt() shl shift)
            }
            rgb
        }
    }
    init {
        val cells=palette()
        val quiet=FloatArray(n)
        val cresting=FloatArray(n)
        for(i in 0 until n){
            val j=cell(i)
            val u=uOf(i,j)
            val v=vOf(i,j)
            val rand=hash(i+821)
            val grain=hash(i+29282)-.5f
            val mist=hash(i+657)-.5f
            val k=i*12
            val tint=cells[i]
            colors[i]=tint
            val light=max(tint ushr 16,max((tint ushr 8) and 255,tint and 255))/255f
            val edge=hypot(max(0f,abs(u-.5f)-.414f),max(0f,abs(v-.5f)-.414f))
            // Fine continuous ridges detach on different beats instead of
            // punching a dark hole in the centre of the held picture.
            val fold=sin(20.5f*v+6f*u+1.12f*sin(6.2f*u-4.7f*v))
            val wave=(.35f*v+.39f*(1-u)+.19f*(1-light)+.084f*sin(10*u+5*v)+
                .064f*cos(15*v-6*u)+.039f*fold+.034f*grain).coerceIn(0f,1f)
            // Angular aperture, independent of viewing distance. Vary the
            // core size without thickening the halo on the brightest cells.
            // Limit angular footprint before handoff. Preserve highlights
            // using exposure rather than enlarging pale particles.
            path[k+1]=.00175f+.00055f*rand*rand+.00010f*light
            path[k+2]=easeBloom((.088f-edge)*140f)
            path[k+3]=.46f+rand*.15f
            // Two swept currents break off the same surface. They fold over
            // one another across the front, with the outer eddies wrapping
            // the listener. No fixed shell once the transition settles.
            val x=u-.535f
            val y=.407f-v
            val radius=hypot(x,y)
            val phi=atan2(y,x)+radius*5.6f+grain*.26f+.22f*sin(11f*v)
            path[k+4]=linear(tint ushr 16)
            path[k+5]=linear(tint ushr 8)
            path[k+6]=linear(tint)
            val wrap=easeBloom((radius+.16f*grain+.11f*sin(phi*3f)-.31f)*3.85f)
            val azimuth=phi+.92f+grain*.24f
            val yaw=cos(azimuth)*(.38f+.44f*radius+wrap*2.26f)+mist*.16f
            val range=1.05f+rand*.59f+.25f*sin(phi*4f)
            path[k+7]=sin(yaw)*range
            path[k+8]=(.12f+sin(azimuth)*(.13f+.85f*radius)+mist*.08f)*range
            path[k+9]=-cos(yaw)*range
            path[k+10]=.044f*mist+.034f*sin(phi*2.13f+radius*6f)+.021f*fold
            path[k+11]=1.33f+.29f*hash(i+2341)-.34f*easeBloom((light-.62f)*2.8f)
            // Let the sharp corners release before the last wisp. Use the
            // same delay for the real 3D emitters and the retained colour.
            val crest=.52f+.12f*sin(u*8.6f+v*4f)
            val line=abs(v-crest)*1.31f+.16f*(1f-u)+.17f*(1f-light)+.043f*grain
            val flare=radius*1.29f+.063f*grain+.097f*sin(3f*phi+7f*v)-.07f*light
            val inward=.5f-max(abs(u-.5f),abs(v-.5f))
            val border=1f-easeBloom(inward*(6.2f+1.36f*fold+.92f*grain))
            val rim=.144f+.043f*wave+.018f*fold+.016f*mist
            val loose=.068f+.294f*(.68f*line+.32f*wave+.067f*fold).coerceIn(0f,1f)
            val dense=.062f+.249f*(.72f*flare+.28f*wave+.075f*fold).coerceIn(0f,1f)
            current[k]=loose-border*max(0f,loose-rim)
            current[k+1]=dense-border*max(0f,dense-rim+.016f)
            path[k]=current[k]
            quiet[j]=current[k]
            cresting[j]=current[k+1]
            val drift=5.4f*u+v*1.8f+grain*.115f
            // Spread the turns into eddies so equal phases do not form
            // two bright parallel rails at the crest of the fold.
            val strand=sin(v*18.85f+u*2.6f+.32f*mist+.42f*sin(9f*u-7f*v))
            val sheet=sin(7.8f*v+2.45f*u+.53f*sin(11.4f*u+v))
            current[k+2]=x*1.17f+.077f*strand+.029f*grain+.052f*sheet+.031f*fold
            current[k+3]=.238f*sin(drift)+.072f*strand+y*.34f+.032f*mist+.087f*sheet+.021f*fold
            current[k+4]=sin(drift)
            current[k+5]=cos(drift)
            val arc=atan2(y,x)+radius*1.9f+.13f*grain
            val burst=(.023f+radius*1.47f)*(.89f+.19f*cos(5*arc+.7f)+.11f*grain)
            current[k+6]=cos(arc)*burst+.061f*sin(drift*1.9f+strand)
            current[k+7]=sin(arc)*burst+.047f*sin(drift+strand*2.1f)
            current[k+8]=.85f*sin(arc*2.0f+radius*4f)+.15f*fold
            current[k+9]=strand
            current[k+10]=light
            current[k+11]=radius
        }
        veil=releaseTexture(quiet,cresting)
        portrait.prepareToDraw()
        Log.i("TideRide","coverSample n=$n phaseSide="+veil.width+" rect=$rect")
    }
    fun register(s:TideSession,stage:Entity){
        val plane=s.albumPlane ?: AlbumPlane.capture(s)
        val corners=plane.inMesh(s,stage)
        val measured=corners!=null && !plane.corrected
        if(corners==null){
            Log.w("TideRide","album plane unavailable; using player crossfade")
            if(s.bloom===this)s.bloom=null
            return
        }
        val a=corners[0];val b=corners[1];val c=corners[2]
        // convertPositionFrom already targets this mesh. The native uploader
        // restores 1.65 m once for every vertex, including a low or tilted panel.
        val eyeOffset=1.65f
        Log.i("TideRide","registration measured=$measured frontFallback="+plane.corrected)
        for(i in 0 until n){
            val j=cell(i)
            val u=uOf(i,j)
            val v=vOf(i,j)
            source[i*3]=a.x+(b.x-a.x)*u+(c.x-a.x)*v
            source[i*3+1]=a.y+(b.y-a.y)*u+(c.y-a.y)*v-eyeOffset
            source[i*3+2]=a.z+(b.z-a.z)*u+(c.z-a.z)*v
        }
    }
    // Build both release fields once, on the preparation worker. Every texel
    // contains two phase values, never a frame of the actual animation.
    private fun releaseTexture(a:FloatArray,b:FloatArray):ImageBitmap {
        val width=side*8
        val spacing=side.toFloat()/width
        val pixels=IntArray(width*width)
        fun blend(field:FloatArray,i:Int,k:Int,x:Float,y:Float):Float {
            val p=field[i]+x*(field[i+1]-field[i])
            val q=field[k]+x*(field[k+1]-field[k])
            return p+(q-p)*y
        }
        for(y in 0 until width){
            val v=((y+.5f)*spacing-.5f).coerceIn(0f,side-1f)
            val row=min(v.toInt(),side-2)
            for(x in 0 until width){
                val u=((x+.5f)*spacing-.5f).coerceIn(0f,side-1f)
                val col=min(u.toInt(),side-2)
                val i=row*side+col
                val index=y*width+x
                val grain=(hash(index+4384)-.5f)*.006f
                val r=blend(a,i,i+side,u-col,v-row)+grain
                val g=blend(b,i,i+side,u-col,v-row)+grain
                // Phase is encoded over 0..0.4 of normalised progress.
                pixels[index]=0xff000000.toInt() or ((r*637.5f).roundToInt() shl 16) or
                    ((g*637.5f).roundToInt() shl 8)
            }
        }
        return Bitmap.createBitmap(pixels,width,width,Bitmap.Config.ARGB_8888)
            .also { it.prepareToDraw() }.asImageBitmap()
    }
    fun opacityAt(t:Float):ColorFilter {
        // Cross the two surfaces while the particle is still attached.
        // The native contact reaches 67% at lag. The old half-second
        // overlap let a bright moving copy separate from the flat one.
        val gain=13.25f
        val m=ColorMatrix()
        m[3,0]=.4f*gain*(1f-pressure)
        m[3,1]=.4f*gain*pressure
        m[3,3]=0f
        m[3,4]=255f*(.57f-gain*t)
        return ColorFilter.colorMatrix(m)
    }
}

// The panel is always composited in front of the world. Cut real holes in
// the held cover with the exact per-slot release field used by the mesh.
@Composable internal fun BloomPortrait(s:TideSession) {
    val b=s.bloom ?: return
    if(s.ramp>=.50f || b.rect.isEmpty) return
    Canvas(modifier=Modifier.fillMaxSize().offset(z=s.albumPlane?.depth ?: s.albumDepth).graphicsLayer{compositingStrategy=CompositingStrategy.Offscreen}){
        val rect=b.rect
        val p=Path().apply{ addRoundRect(androidx.compose.ui.geometry.RoundRect(rect,androidx.compose.ui.geometry.CornerRadius(rect.width*.087f))) }
        drawContext.canvas.save()
        drawContext.canvas.clipPath(p)
        // Keep fractional pixels from the beat scale. Rounding the origin
        // and dimensions independently drifts against the 3D emitters.
        val canvas=drawContext.canvas
        canvas.translate(rect.left,rect.top)
        canvas.save()
        canvas.scale(rect.width/b.picture.width,rect.height/b.picture.height)
        drawImage(b.picture,dstSize=IntSize(b.picture.width,b.picture.height),alpha=easeBloom(s.foyer*6.8f),filterQuality=FilterQuality.Medium)
        canvas.restore()
        if(s.ramp>0f){
            canvas.scale(rect.width/b.veil.width,rect.height/b.veil.height)
            drawImage(b.veil,dstSize=IntSize(b.veil.width,b.veil.height),blendMode=BlendMode.DstIn,
                colorFilter=b.opacityAt(s.ramp),filterQuality=FilterQuality.Medium)
        }
        canvas.restore()
    }
}
