package com.taka.auravinyl.content

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import kotlin.math.*
import java.util.concurrent.Executors

internal enum class ListeningMode(val title:String, val detail:String, val id:String) {
    Nebula("星云","星尘随旋律在身边聚散","C")
}
internal object SpectrumPermission {
    var hands: (((Boolean) -> Unit) -> Unit)? = null
    var request: (((Boolean) -> Unit) -> Unit)? = null
    var share: (((Int, android.content.Intent?) -> Unit) -> Unit)? = null
}
internal class CoverPulse {
    var lead=0f;var openness=0f;var breath=0f;var stroke=1f
    private var tail=0f
    fun push(b:FloatArray,dt:Float){
        val a=1f-exp(-dt*6f)
        lead+=a*(b[33]-lead)
        openness+=a*(easeBloom((b[37]-.3f)*1.7f+.75f*b[34])-openness)
        breath+=(1f-exp(-dt*2f))*(b[37]-breath)
        tail=max(max(b[35],.48f*b[36]),tail*exp(-dt*9.5f))
        stroke=.77f+.29f*openness+.108f*tail
    }
}
// A live field belongs to the session, including across stage disposal.
// The single FIFO has at most one geometry task per stage. Workers never own a spatial entity.
internal class TideSession(private val context:Context) {
    companion object { const val COUNT=16384 }
    val keepsakes=Keepsakes(context)
    val colors=LyraColors()
    var remainingMs:(()->Long)?=null
    private val input=LiveInput(context)
    private val owner=System.identityHashCode(this)
    private val born=SystemClock.elapsedRealtime()
    val music=CoverPulse()
    val five=FloatArray(8)
    val bins=FloatArray(LiveInputFrame.WIDTH)
    var permissionDenied by mutableStateOf(false)
    var requesting by mutableStateOf(false)
    var armed by mutableStateOf(false)
    var status by mutableStateOf("只读取当前播放的音乐频谱")
    var pos=-1L
    var transportPlaying by mutableStateOf(false)
    var canResume by mutableStateOf(false)
    private var heardTrack by mutableStateOf(false)
    // Metadata does not prove that the current player has a working FFT.
    val canEnter get()=armed && active && !unsupported
    var transport: ((Int) -> Boolean)? = null
    fun sendTransport(command:Int):Boolean {
        if(closed || unsupported || command !in 1..3 ||
            !(visible && target && ramp==1f)) return false
        val ok=runCatching { transport?.invoke(command)==true }.getOrDefault(false)
        note(if(ok) "transport_"+command else "transport_unavailable")
        return ok
    }
    var hasPresented=false
    val executor=Executors.newSingleThreadExecutor { task -> Thread({
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY)
        task.run()
    },"AuraLive") }
    private var handle=0L
    var closed=false
    fun nativeWorld():Long {
        if(handle==0L)handle=TideKernel.open()
        return handle
    }

    // null = external player. Zero means the owned player is still preparing.
    var ownedId by mutableStateOf<Int?>(null)
        private set
    var unsupported by mutableStateOf(false)
        private set
    var externalPackage by mutableStateOf(SPOTIFY)
        private set
    val cloud get() = CloudCapture.supports(externalPackage)
    private var attempt = 0L
    val connectionGeneration get()=attempt
    var openingCover by mutableStateOf<EntryArt?>(null)
    private var captureId: Int? = null
    fun selectPlayer(id:Int?,other:Boolean,player:String=SPOTIFY){
        // Changing between two PCM players must also revoke the previous projection.
        if(closed || (ownedId==id && other==unsupported && player==externalPackage)) return
        val resume=armed
        disarm()
        ownedId=id
        unsupported=other
        externalPackage=player
        permissionDenied=false
        if (cloud) status="仅共享${CloudCapture.label(player)}播放音频，不开麦、不保存"
        if(resume && !other && !cloud) enable()
    }
    fun nextTrack(){
        if(closed || !armed)return
        trackSerial++
        heardTrack=false
        active=false
        if(cloud) CloudCapture.nextTrack() else input.nextTrack()
        five.fill(0f);bins.fill(0f)
        invalidateCover()
        note("track_boundary")
    }
    private fun invalidateCover(){
        if(visible){
            // Keep only the measured plane. Never reuse the old image or model coordinates.
            bloom=null
            returnCoverNeeded=true
        }
    }
    private fun grant(token: Long, allowed: Boolean) {
        if(closed || attempt!=token || !requesting) return
        permissionDenied=!allowed
        if(!allowed || unsupported) {
            requesting=false; status="需要系统音频权限才能接收频谱"; return
        }
        if(cloud) {
            val player=externalPackage
            val share=SpectrumPermission.share
            if(share==null) { requesting=false;status="系统共享暂不可用，请重新打开播放器";return }
            status="请在系统弹窗中确认共享"
            share { code, data ->
                if(!closed && attempt==token && externalPackage==player && requesting) {
                    requesting=false
                    if(code!=android.app.Activity.RESULT_OK || data==null) {
                        status="未开启系统共享，可重新授权"
                    } else if (CloudCapture.start(context, player, code, data)) {
                        captureId=CloudCapture.epoch()
                        armed=true
                        status=CloudCapture.status()
                    } else status=CloudCapture.status()
                }
            }
            return
        }
        requesting=false
        ownedId?.let { input.startOwned(it) } ?: input.start()
        armed=true
        status=input.status
    }
    fun enable(){
        if(armed||closed||requesting||unsupported)return
        if(cloud && runCatching { context.packageManager.getApplicationInfo(externalPackage,0).uid }.getOrDefault(-1)<=0) {
            status="请先安装${CloudCapture.label(externalPackage)}"; return
        }
        val token=++attempt
        requesting=true
        if(context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED) grant(token,true)
        else {
            val ask=SpectrumPermission.request
            if(ask==null){grant(token,false);return}
            runCatching { ask { grant(token,it) } }.onFailure { grant(token,false) }
        }
    }
    fun disarm(){
        attempt++; requesting=false
        trackSerial++
        invalidateCover()
        stopTracking()
        heardTrack=false
        if(cloud) {
            if(captureId==CloudCapture.epoch()) CloudCapture.stop(context)
            captureId=null
        } else if(armed) input.stop()
        armed=false;active=false;pos=-1L
        five.fill(0f);bins.fill(0f);status="频谱已断开"
    }
    fun close(){
        closed=true;colors.close();disarm()
        executor.execute { if(handle!=0L) TideKernel.release(handle);handle=0L }
        executor.shutdown()
    }
    var mode by mutableStateOf(ListeningMode.Nebula)
        private set
    val distant get()=true
    private val prefs=context.getSharedPreferences("aura_listening",Context.MODE_PRIVATE)
    private var calm by mutableStateOf(prefs.getBoolean("calm",true))
    var comfort:Boolean
        get()=calm
        set(v){calm=v;prefs.edit().putBoolean("calm",v).apply()}
    var trackLabel by mutableStateOf("")
    // Playback time only. During pause the stroke transition holds its position.
    val skyAssets get() = context.assets
    var dustCue by mutableStateOf<DustWindow?>(null)
    var dustTime = 0L
    var dustFollowing = ""
    var lyricAtNs = 0L
    var lyricRunning = false
    var lyricRate = 1f
    fun songClock(now:Long)=wordClock(dustTime,lyricAtNs,now,lyricRunning,lyricRate)
    var lyricAgeMs = 0L
    var lyricSpanMs = 0L
    var lyricLine by mutableStateOf("")
    private var showWords by mutableStateOf(prefs.getBoolean("nebula_lyrics",true))
    var lyricsVisible:Boolean
        get() = showWords
        set(value) {
            showWords=value
            prefs.edit().putBoolean("nebula_lyrics",value).apply()
        }
    var lyricHint by mutableStateOf("")
    val showLine get()=visible && target && ramp==1f && lyricsVisible && lyricLine.isNotBlank()
    var trackSerial=0
        private set
    private val head=HeadFeed()
    // Hands can continue through rests and track changes. Pause input while controls are open.
    private val interactionsLive get()=!closed && !failed && staged && visible &&
        target && ramp==1f && armed
    val nearOnDeck get()=interactionsLive && deckOpen && handsEnabled
    // The camera is needed to reject a floor-level panel even when hand
    // input is off. No hand provider or gesture processing during entry.
    private val aligningAlbum get()=!closed && !failed && staged && visible &&
        target && armed && preparedToLift && ramp==0f && !registered &&
        bloom!=null && albumPlane!=null
    private val palms=PalmFeed()
    var handsEnabled by mutableStateOf(prefs.getBoolean("palms",false) && PalmFeed.allowed(context))
        private set
    val anyInteraction get()=handsEnabled
    var motionPrompt by mutableStateOf(false)
        private set

    private fun stopTracking(){
        palms.stop()
        head.stop()
    }

    fun toggleHands(){
        if(closed || motionPrompt || requesting)return
        fun applyHandChoice(on:Boolean){
            if(closed)return
            handsEnabled=on
            if(!on)palms.stop()
            prefs.edit().putBoolean("palms",on).apply()
        }
        if(handsEnabled){applyHandChoice(false);return}
        if(PalmFeed.allowed(context)){ applyHandChoice(true);return }
        val ask=SpectrumPermission.hands ?: return
        motionPrompt=true
        ask{granted->
            motionPrompt=false
            if(!closed){
                applyHandChoice(granted)
                if(!granted)android.widget.Toast.makeText(context,"未开启手部追踪，仍可正常听歌",android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    fun refreshHands(p:java.nio.FloatBuffer):Boolean =
        p.get(75)>.5f && p.get(87)>.5f && p.get(93)>.5f && p.get(94)==1f &&
            handsEnabled && !deckOpen && interactionsLive && palms.refresh(p)

    fun writeHands(p:java.nio.FloatBuffer){
        // Geometry clears all interaction slots before collecting this frame.
        p.put(72,if(comfort)1f else 0f)
        p.put(73,trackSerial.toFloat())
        p.put(74,if(active)1f else 0f)
        if(!interactionsLive || !anyInteraction){
            if(!aligningAlbum)stopTracking()
            return
        }
        // Viewer position shares the same stage frame as the hands and eyes.
        // The deck owns the gesture. Keep only the viewer pose for world-space dust.
        if(deckOpen){
            palms.stop()
            if(handsEnabled)head.put(p) else head.stop()
            return
        }
        head.put(p)
        if(handsEnabled){
            p.put(75,1f)
            palms.put(p)
        }else palms.stop()
    }


    @Suppress("UNUSED_PARAMETER")
    fun writeView(params:java.nio.FloatBuffer,dt:Float){
        // Keep all four native view slots in their original order for the nebula.
        params.put(1f).put(0f).put(0f).put(0f)
    }
    var mix by mutableFloatStateOf(0f)
    var acceptedAt=0L
    var staged=false
    var tick:(()->Unit)?=null
    var stageHeartbeat=-1000L
    var stagedAt=0L
    fun stageVisibility(shown:Boolean){
        if(staged==shown) return
        staged=shown
        stagedAt=SystemClock.elapsedRealtime()
        if(!shown) {
            stopTracking()
            canDisplay=false
            mesh?.hide()
        }
        note(if(shown) "onstage" else "offstage")
    }
    var target by mutableStateOf(false)
    var visible by mutableStateOf(false)
    var active by mutableStateOf(false)
    var deckView by mutableStateOf<android.view.View?>(null)
    var anchored by mutableStateOf(false)
    var deckOpen by mutableStateOf(true)
    var mesh: TideGeometry? = null
    var request: (() -> Unit)? = null
    var failed = false
    private var lastFrame = 0L
    // PICO can stage content before the room compositor finishes switching.
    var ramp by mutableFloatStateOf(0f)
    fun curve(low:Float,high:Float):Float{
        val u=((ramp-low)/(high-low)).coerceIn(0f,1f)
        return u*u*(3f-2f*u)
    }
    // The cover stays visible while PICO replaces the room. The two renderers
    // only overlap once the full stage has taken the foreground.
    data class Cover(val key:String,val poster:android.graphics.Bitmap?)
    data class EntryArt(val key:String,val serial:Int,val texture:android.graphics.Bitmap?,val poster:android.graphics.Bitmap?,val opacity:Float=1f)
    var coverProvider:(()->Cover?)?=null
    var artKey=""
    var previewKey=""
    var previewOpacity:(()->Float)?=null
    private var heldCoverKey=""
    var preview:android.view.TextureView?=null
    var art:android.graphics.Bitmap?=null
    var wantMotion=false
    // The visible artwork layer includes the actual scale and Z lift.
    var albumSurface:androidx.compose.ui.layout.LayoutCoordinates?=null
    var albumStage:((com.pico.spatial.core.math.Vector3)->com.pico.spatial.core.math.Vector3)?=null
    var albumRect=androidx.compose.ui.geometry.Rect.Zero
    var albumDepth by mutableStateOf(10.dp)
    var albumScale=1f
    var albumPlane by mutableStateOf<AlbumPlane?>(null)
    var registration:((Float)->AlbumHit)?=null
    var bloom by mutableStateOf<TideBloom?>(null)
    var preparedToLift=false
    var foyer by mutableFloatStateOf(0f)
    private var registered=false
    var returnCoverNeeded=false
        get()=field || (bloom!=null && heldCoverKey!=coverProvider?.invoke()?.key)
        private set
    suspend fun refreshForExit(){
        if(!visible || !target || ramp<1f || !returnCoverNeeded)return
        holdFrame(entryArt(allowVideo=false))
        if(visible && target && !closed){
            note("cover_refreshed")
        }
    }
    // Main thread, exactly once before locking/minimizing the album window.
    // Read only this player's own album TextureView, never an XR surface.
    fun entryArt(allowVideo:Boolean=true):EntryArt? {
        val current=coverProvider?.invoke() ?: return null
        val same=current.key==artKey
        val poster=art?.takeIf { same && !it.isRecycled } ?: current.poster?.takeUnless { it.isRecycled }
        val opacity=if(allowVideo && same && wantMotion && previewKey==current.key)
            (previewOpacity?.invoke() ?: 1f).coerceIn(0f,1f) else 0f
        val texture=if(opacity>=.002f) runCatching {
            preview?.takeIf { it.isAvailable && it.isShown && min(it.width,it.height)>=2 }?.let { view ->
                val side=min(1024,min(view.width,view.height))
                TideBloom.screenFrame(view,side)
            }
        }.getOrNull() else null
        return EntryArt(current.key,trackSerial,texture,poster,opacity)
    }
    // A black, transparent, or unavailable video frame must not replace the album.
    private fun readableFrame(b:android.graphics.Bitmap):Boolean {
        // A sparse grid misses moving edges and can select one compression
        // artefact. Use the fraction of visible pixels, weighted by coverage.
        val threshold=max(4L,(b.width.toLong()*b.height+399)/400)*255L
        val row=IntArray(b.width)
        var sum=0L
        for(y in 0 until b.height){
            b.getPixels(row,0,b.width,0,y,b.width,1)
            for(pixel in row){
                if((pixel and 0x00fcfcfc)!=0)sum+=(pixel ushr 24)
            }
            if(sum>=threshold)return true
        }
        return false
    }
    private fun matches(entry:EntryArt?)=entry!=null && entry.serial==trackSerial &&
        entry.key==coverProvider?.invoke()?.key
    suspend fun holdFrame(request:EntryArt?){
        returnCoverNeeded=false
        registered=false
        val entry=if(matches(request))request else entryArt(allowVideo=false)
        if(entry==null){bloom=null;returnCoverNeeded=true;return}
        val poster=entry.poster
        val rect=albumPlane?.rect ?: albumRect
        val crop=albumPlane?.crop
        val prepared=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){
            runCatching {
                val frame=entry.texture?.takeIf { readableFrame(it) }
                    ?.let{TideBloom.blendMotion(poster,it,entry.opacity)}
                    ?: poster?.takeUnless{it.isRecycled}?.let{TideBloom.holdPoster(it)}
                frame?.let{TideBloom(TideBloom.visibleFrame(it,crop),rect)}
            }.onFailure{ Log.w("TideRide","cover read failed",it) }.getOrNull()
        }
        if(target && visible && !closed){
            if(matches(entry)){
                heldCoverKey=entry.key
                colors.enter(entry.key,prepared?.portrait ?: poster)
                bloom=prepared
                returnCoverNeeded=prepared==null
            }else{
                bloom=null
                returnCoverNeeded=true
            }
        }
    }
    fun clearBloom(){
        stopTracking()
        dustCue=null
        lyricLine=""
        openingCover=null;albumPlane=null;heldCoverKey="";returnCoverNeeded=false
        hasPresented=false;bloom=null;preparedToLift=false;registered=false;foyer=0f;ramp=0f;mix=0f;canDisplay=false
    }
    val cardAlpha get()=if(bloom==null||albumRect.isEmpty)1f-curve(.04f,.30f) else 1f-easeBloom(foyer*1.08f)
    private var canDisplay=false
    val kernel get()=if(!canDisplay)0f else if(bloom==null)curve(.06f,.6f) else curve(.002f,.067f)
    var enteredAt=0L
    fun note(event:String){
        Log.i("TideRide","event=$event t=${SystemClock.elapsedRealtime()} pos=$pos owner=$owner fft="+(if(active)1 else 0)+" mix=$mix")
    }
    init { note("init") }
    fun update(): Boolean {
        if(closed)return false
        val now=SystemClock.elapsedRealtime()
        val dt=if(lastFrame==0L)0f else ((now-lastFrame)*.001f).coerceIn(0f,.065f)
        lastFrame=now
        if(armed && cloud && (!CloudCapture.running() || captureId!=CloudCapture.epoch())) {
            disarm()
            status=CloudCapture.status()
        }
        five.fill(0f)
        val ok=armed && (if(cloud) CloudCapture.read(bins,five) else input.read(bins))
        if(armed)status=if(cloud) CloudCapture.status() else input.status
        if(ok)heardTrack=true
        pos=if(ok)now-born else -1L
        if(active!=ok){
            active=ok
            note(if(ok)"signal" else "silence")
        }
        if(!aligningAlbum && (!interactionsLive || !anyInteraction))stopTracking()
        music.push(bins,dt)
        val prev=ramp
        // PICO's onstage flag precedes the compositor, it isn't a fade-complete callback.
        val previousGate=canDisplay
        canDisplay=!failed && mesh!=null && visible && staged && now-acceptedAt>=1470L && now-stagedAt>=150L
        if(target && visible && preparedToLift)foyer=(foyer+dt/1.49f).coerceAtMost(1f)
        // Resolve the visible window into the Stage once before the
        // compositor is allowed to cull the faded player subtree.
        if(target && staged && foyer>.23f && foyer<.92f && now-stagedAt>=150L)
            mesh?.let { albumPlane?.prepare(it.model,this) }
        if(aligningAlbum){
            albumPlane?.let { head.prepareAlbum(it,canDisplay && foyer==1f) }
        }
        if(target && canDisplay && foyer==1f){
            if(!registered){
                mesh?.let{ bloom?.register(this,it.model);bloom?.voice(this);registered=true }
            }
            ramp=(ramp+dt*music.stroke/4.72f).coerceAtMost(1f)
        } else if(!target){
            if(prev==1f) {
                // The room may have been recentered mid-song. Recover pixels
                // from the same world-space plane using the current model transform.
                mesh?.let { bloom?.register(this,it.model) }
                bloom?.voice(this)
            }
            ramp=if(failed)0f else (ramp-dt*music.stroke/4.11f).coerceAtLeast(0f)
            if(ramp==0f)foyer=(foyer-dt/.97f).coerceAtLeast(0f)
        }
        if(failed && !target){ ramp=0f;foyer=0f }
        if(prev!=ramp){
            mix=curve(0f,1f)
            // Opted-in hands should work on the first frame. Explicit tap still opens the deck.
            if(ramp==1f){openingCover=null;deckOpen=!handsEnabled;note("immersed")}
            if(ramp==0f)note("landed")
        }
        if(!failed) mesh?.render(this)
        // Stale observations already clear bins. A pause, buffering or a new track
        // must not destroy the mounted mesh, its transform, or the native world.
        // Explicit disconnection, lost sharing, scene failure and Back still exit.
        return ok || (visible && armed && !unsupported && !failed)
    }
}
internal object TideHost {
    const val ROOM="TideFull"
    var current by mutableStateOf<TideSession?>(null)
}
