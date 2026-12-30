package com.taka.auravinyl.content

import android.util.Log
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.ui.foundation.content.SpatialView
import java.nio.ByteOrder
import kotlin.math.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest


import kotlinx.coroutines.ensureActive
import java.nio.ByteBuffer

import android.os.SystemClock

// All objects are owned by the full stage. The native writer borrows direct
// buffers only for one call. Holding a typed view keeps its mapping alive.
internal object TideKernel {
    init { System.loadLibrary("tide90") }
    external fun open():Long
    external fun restore(world:Long,data:FloatArray,count:Int)
    external fun exportBook(world:Long,data:FloatArray):Int
    external fun release(world:Long)
    external fun ink(state:ByteBuffer, world:ByteBuffer, strokes:ByteBuffer,
                     dt:Float, motion:Float, travel:Float):Int
    external fun lateLamp(stream:ByteBuffer, state:ByteBuffer, latest:ByteBuffer)
    external fun contact(dst:ByteBuffer,params:ByteBuffer,mask:Int)
    external fun write(world:Long,stream:ByteBuffer,scratch:ByteBuffer,params:ByteBuffer,film:Boolean):Boolean
}
internal class TideMeter {
    private val bins=IntArray(256)
    private var start=0L
    private var last=0L
    private var count=0
    private var worst=0L
    private var work=0L
    private var rejected=0
    private var build=0L
    private var responses=0
    private var reaction=0L
    private var maxResponse=0L
    private var longFrames=0
    private var skipped=0
    private var inkFrames=0
    private var coastFrames=0
    private var mistFrames=0
    fun reset(){
        start=0L;last=0L;count=0;worst=0L;work=0L;build=0L;rejected=0;bins.fill(0);responses=0;reaction=0L;maxResponse=0L;longFrames=0;skipped=0;inkFrames=0;coastFrames=0;mistFrames=0
    }
    fun retry(){ rejected++ }
    fun commit(from:Long,calc:Long,actionAt:Long,ink:Boolean,coast:Boolean,flow:Boolean){
        val now=SystemClock.elapsedRealtimeNanos()
        if(start==0L){start=now;last=now;return}
        if(actionAt>0L){
            val us=(now-actionAt)/1000L
            responses++;reaction+=us;maxResponse=max(maxResponse,us)
        }
        val gap=(now-last)/1000L
        if(gap>16667L)longFrames++
        if(gap>22222L)skipped++
        if(ink)inkFrames++
        if(coast)coastFrames++
        if(flow)mistFrames++
        bins[(gap/100L).toInt().coerceIn(0,255)]++
        last=now;worst=max(worst,gap);work+=now-from+calc;build+=calc;count++
        val dt=(now-start)/1000L
        if(dt>=995000L){
            var total=0;var rank=0
            while(rank<255 && total+bins[rank]<(count*95+99)/100){total+=bins[rank];rank++}
            Log.i("TidePerf","frames="+count+" dtUs="+dt+" maxUs="+worst+" p95Us="+((rank+1)*100)+" workUs="+(work/1000/count)+" retries="+rejected+" calcUs="+(build/1000/count)+" actionFrames="+responses+" actionUs="+reaction+" actionMaxUs="+maxResponse+" over16="+longFrames+" over22="+skipped+" inkFrames="+inkFrames+" coastFrames="+coastFrames+" mistFrames="+mistFrames)
            reset();start=now;last=now
        }
    }
}
internal class TideGeometry(private val ride:TideSession,private val textures:List<TextureResource>) {
    private val n=TideSession.COUNT
    private val halos=1536
    private val stars=768
    private val rows=7
    private val cols=40
    private val leaves=12
    private val first=n*3+(stars+halos)*4+rows*cols*leaves
    private val baseVerts=first+2*65*7+121*15+6*34*5
    // Keep every old offset, including the album and the joint witnesses.
    // Static indices draw the tail with the original stardust material.
    private val fine=2912
    private val bands=baseVerts+fine*3
    private val glints=bands+8*65*7+4*49*7+2*97*9+10*33*5+2*49*5
    private val original=glints+640*3
    private val farX=45
    private val farY=17
    private val shells=10
    private val verts=original+farX*farY*shells
    private val dustIndices=(n+fine+640)*3
    private val echoes=384
    private val haze=dustIndices+(stars+halos+echoes)*6+(rows-1)*(cols-1)*leaves*6
    private val panes=haze+6*6*(8*64+4*48)+6*8*2*96+6*4*10*32+6*4*2*48
    // The independent Lyra build never sends a film/ridge weight.
    // The first 384 independent quads here reuse the old inactive vertex range.
    private val oldEnd=panes+6*2*64*6
    private val indexCount=oldEnd+shells*(farX-1)*(farY-1)*6
    private val buffer=ByteBuffer.allocateDirect(verts*24).order(ByteOrder.nativeOrder())
    private val scratch=ByteBuffer.allocateDirect(n*32*4).order(ByteOrder.nativeOrder())
    private val filmFloats=scratch.asFloatBuffer()
    private val filmInts=scratch.asIntBuffer()
    private var cached:TideBloom?=null
    private var entering=false

    private val meter=TideMeter()
    private var drawn=false
    private var rejectedSince=0L
    val pendingUpload get()=rejectedSince!=0L
    private val materials=textures.mapIndexed { index,tex->
        UnlitMaterial.create(if(index==4) BlendingMode.TRANSPARENT else BlendingMode.ADD).apply{
            val k=when(index){0->2.58f;1->.51f;else->1f}
            setBaseColor(com.pico.spatial.core.math.Color4(k,k,k,1f))
            setBaseColorTexture(tex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setDepthTest(false)
            setApplyToneMapping(false)
        }
    }
    private val mesh:MeshResource
    var words: NebulaWords? = null
    val model:ModelEntity
    private val registration=StageRegistration()
    init{
        check(baseVerts==65473 && glints==83107 && original==85027 && verts==92677)
        val q=dustIndices+(halos+echoes)*6
        val d=RawMeshDescriptorBuilder().use{ b->
            b.streamLayout(RawMeshStreamLayout(0,0,24))
             .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.POSITION,MeshVertexAttributeType.FLOAT3,false,0,0))
             .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.UV0,MeshVertexAttributeType.HALF2,false,12,0))
             .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.COLOR,MeshVertexAttributeType.HALF4,false,16,0))
             .vertexCount(verts).indexCount(indexCount).indexType(MeshIndexSizeType.UNSIGNED_INT).isDynamic(true)
             .boundingBox(BoundingBox(Vector3.ZERO,Vector3(38f,38f,38f)))
             .addSubMesh(0,dustIndices,0,"current",PrimitiveType.TRIANGLES)
             .addSubMesh(dustIndices,(halos+echoes)*6,1,"vapour",PrimitiveType.TRIANGLES)
             .addSubMesh(q,haze-q,2,"wake",PrimitiveType.TRIANGLES)
             .addSubMesh(haze,panes-haze,4,"silhouette",PrimitiveType.TRIANGLES)
             .addSubMesh(panes,oldEnd-panes,3,"horizon",PrimitiveType.TRIANGLES)
             .addSubMesh(oldEnd,indexCount-oldEnd,5,"deepLight",PrimitiveType.TRIANGLES).build()
        }
        mesh=d.use{desc-> RawMesh.create(desc).use{raw->
            check(raw.populateVertexBuffer(0){buffer.clear();it.put(buffer);true})
            check(raw.populateIndicesBuffer{buf->
                val w=buf.order(ByteOrder.nativeOrder()).asIntBuffer()
                for(i in 0 until n*3)w.put(i)
                for(i in baseVerts until bands)w.put(i)
                for(i in glints until original)w.put(i)
                // Quads of diffused light sit on actual ink samples. No strips between hands and type.
                for(i in 0 until stars+halos+echoes){
                    val j=if(i<halos)n*3+i*4 else if(i<halos+echoes)first+910+(i-halos)*4 else n*3+(i-echoes)*4
                    w.put(j).put((j+1)).put((j+2))
                    w.put((j+2)).put((j+1)).put((j+3))
                }
                for(l in 0 until leaves)for(x in 0 until cols-1)for(y in 0 until rows-1){
                    val j=n*3+(stars+halos)*4+l*cols*rows+x*rows+y
                    w.put(j).put((j+1)).put((j+rows))
                    w.put((j+rows)).put((j+1)).put((j+rows+1))
                }
                var base=bands
                fun patch(count:Int,width:Int,height:Int){
                    repeat(count){
                        for(x in 0 until width-1)for(y in 0 until height-1){
                            val j=base+x*height+y
                            w.put(j).put((j+1)).put((j+height))
                            w.put((j+height)).put((j+1)).put((j+height+1))
                        }
                        base+=width*height
                    }
                }
                // Separate emission and partial absorption. Write this
                // index range before horizon, even though its vertices follow.
                patch(8,65,7)
                patch(4,49,7)
                patch(2,97,9)
                patch(10,33,5)
                patch(2,49,5)
                check(base==glints && w.position()==panes)
                base=first
                patch(2,65,7)
                check(base==first+910 && w.position()==oldEnd)
                base=original
                patch(shells,farX,farY)
                check(base==verts && w.position()==indexCount);true
            })
            MeshResource.createWithRawMesh(raw,"TideStream")
        }}
        model=ModelEntity(mesh,materials.toTypedArray<Material>()).apply{enabled=false}

        Log.i("TideRide","ready vertices="+verts+" stride=24 buffers=3")
    }

    // The UI can be copying one result while the FIFO owns another and
    // a third carries the newest request. No extra frame of queued latency:
    // consume the newest complete result and replace only unstarted input.
    private class Slot(val vertex:ByteBuffer) {
        val uniform=ByteBuffer.allocateDirect(256*4).order(ByteOrder.nativeOrder())
        val params=uniform.asFloatBuffer()
        var film:TideBloom?=null
        var entering=false
        var epoch=0L
        var kickAt=0L
        var snapAt=0L
        val partAt=LongArray(4)
        var submitted=0L
        var songMs=-1L
        var songSerial=Long.MIN_VALUE
        var begin=0L
        var end=0L
    }
    // Construct the UI snapshot outside the mailbox lock. Hand tracking
    // may query the runtime. A slow call must never park the geometry worker.
    private val input=java.nio.FloatBuffer.allocate(256)
    private val nowLamp=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder())
    private val nowFloats=nowLamp.asFloatBuffer()
    private val contactInput=ByteBuffer.allocateDirect(256*4).order(ByteOrder.nativeOrder())
    private val wiped=FloatArray(256)
    private val contactValues=contactInput.asFloatBuffer()
    private val guard=Any()
    private val free=java.util.ArrayDeque<Slot>(3).apply {
        add(Slot(buffer))
        repeat(2){ add(Slot(ByteBuffer.allocateDirect(verts*24).order(ByteOrder.nativeOrder()))) }
    }
    private var epoch=0L
    private var track=Long.MIN_VALUE
    private var queued:Slot?=null
    private var latest:Slot?=null
    private var busy=false
    private var failure=false
    private var watchdog=0L
    private var sent=0L
    private var lastUpload=0L
    private var late=0
    private var coalesced=0
    private var lastStats=0L
    private fun recycle(f:Slot){
        f.film=null
        free.addLast(f)
    }
    private fun invalidate(carryAt:Long=0L) {
        synchronized(guard) {
            ++epoch
            queued?.let { recycle(it) };queued=null
            // A track boundary drops all unprocessed music. The frame already
            // ready for this display interval can still complete the gesture.
            // No cover frames, stale poses, or newly arriving old jobs pass.
            val ready=latest
            if(carryAt!=0L && ready!=null && ready.film==null && ready.entering &&
                carryAt-ready.submitted in 0L..28_000_000L) return
            latest?.let { recycle(it) };latest=null
            sent=0L
        }
        lastUpload=0L
        late=0;coalesced=0
    }
    // No lock is held during native computation, film upload or mesh upload.
    // Always drain on TideSession.executor so release() follows the last write.
    // Inspect only aggregate counters. Worker-confined, no per-frame log or poses.
    private val interaction=IntArray(6)
    private var countFrom=0L
    private fun count(f:Slot){
        val now=f.end
        if(countFrom==0L)countFrom=now
        val g=interaction
        val p=f.params
        val attacks=p.get(89).toInt()
        if(p.get(56)>0f)g[0]++
        if(p.get(57)>0f)g[1]++
        if(p.get(57)==3f)g[2]++
        if(attacks and 1 != 0)g[3]++
        if(attacks and 2 != 0)g[4]++
        if(p.get(90)>0f)g[5]++
        if(now-countFrom<3_000_000_000L)return
        Log.i("Drift","silkFrames="+g[0]+" touchFrames="+g[1]+" bothFrames="+g[2]+
            " leftPlucks="+g[3]+" rightPlucks="+g[4]+" duetPlucks="+g[5])
        g.fill(0);countFrom=now
    }
    private val produce=Runnable {
        while(true){
            val f=synchronized(guard){
                val job=queued
                queued=null
                if(job==null){
                    busy=false
                    watchdog=0L
                }else{
                    job.begin=SystemClock.elapsedRealtimeNanos()
                    watchdog=job.begin
                }
                job
            } ?: break
            val ok=try{
                val film=f.film
                if(film!=null && (cached!==film || f.entering!=entering)){
                    filmFloats.position(n*4)
                    filmFloats.put(film.path).put(film.source).put(film.current)
                    filmInts.position(n*31);filmInts.put(film.colors)
                    cached=film;entering=f.entering
                }
                val world=ride.nativeWorld()
                val success=TideKernel.write(world,f.vertex,scratch,f.uniform,film!=null)
                success
            }catch(e:Throwable){Log.e("TideRide","live kernel",e);false}
            f.end=SystemClock.elapsedRealtimeNanos()
            if(ok)count(f)
            synchronized(guard){
                if(!ok || f.epoch!=epoch){
                    if(!ok)failure=true
                    recycle(f)
                }else{
                    latest?.let { recycle(it) }
                    latest=f
                }
            }
        }
    }
    fun hide(){
        rejectedSince=0L
        if(sent!=0L)invalidate()
        if(!drawn)return
        model.enabled=false;drawn=false;meter.reset()
        ride.note("points_hidden")
    }
    private var protectingDeck=false
    fun render(s:TideSession){
        val protect=s.target && s.anchored && s.deckOpen && s.ramp==1f
        if(protectingDeck!=protect){
            materials.forEach { it.setDepthTest(protect) }
            protectingDeck=protect
        }
        if(s.kernel<=0f || s.closed){hide();return}
        val t=SystemClock.elapsedRealtimeNanos()
        val serial=s.trackSerial.toLong()
        if(serial!=track){
            if(track!=Long.MIN_VALUE) {
                val staying=s.armed && s.visible && s.target && s.ramp==1f
                invalidate(if(staying)t else 0L)
            }
            track=serial
        }
        val film=if(s.ramp<1f)s.bloom else null
        val dt=if(sent==0L)1f/90f else ((t-sent)*1e-9f).coerceIn(.001f,.060f)
        input.clear()
        input.put(s.ramp).put(s.kernel).put(film?.pressure?:0f)
        input.put(dt).put(s.bins)
        s.writeView(input,dt)
        java.util.Arrays.fill(input.array(),56,256,0f)
        s.writeHands(input)
        registration.apply(model,input)
        s.keepsakes.writeKey(input)
        s.colors.apply(s,input)
        for(i in 0..7)input.put(56+i,s.five[i])
        input.put(95,if(s.target)1f else -1f)
        input.put(94,when { s.nearOnDeck -> 2f; s.handsEnabled && s.target && s.ramp==1f -> 1f; else -> 0f })
        input.put(93,if(s.ramp==1f && s.target && s.visible && !s.deckOpen)1f else 0f)
        input.clear()
        val active=s.active
        val enteringNow=s.target
        var launch=false
        val show=synchronized(guard){
            check(!failure){"Invalid stream"}
            check(watchdog==0L || t-watchdog<500000000L){"Frame timeout"}
            val done=latest
            latest=null
            if(done==null && sent!=0L)late++
            val pending=queued
            val f=pending ?: free.removeFirst()
            val p=f.params
            // Preserve unmatched impulses while merging an unstarted input.
            // A stale attack cannot survive a long, continuously busy queue.
            val kick=if(active)input.get(39) else 0f
            val snap=if(active)input.get(40) else 0f
            val oldKick=if(active && pending!=null && t-f.kickAt<105000000L)p.get(39) else 0f
            val oldSnap=if(active && pending!=null && t-f.snapAt<105000000L)p.get(40) else 0f
            val elapsed=if(pending!=null)min(.060f,dt+p.get(3)) else dt
            if(pending!=null)coalesced++
            if(kick>=oldKick)f.kickAt=t
            if(snap>=oldSnap)f.snapAt=t
            // Slots 56..63 are inputs only until JNI consumes the queued frame.
            // An already rendered slot contains output counters, never merge it.
            val samePart=pending!=null && input.get(63)>.5f && p.get(63)>.5f && p.get(73)==input.get(73)
            for(i in 0..3){
                val idx=59+i
                if(samePart && t-f.partAt[i]<85000000L && p.get(idx)>input.get(idx))
                    input.put(idx,p.get(idx))
                else f.partAt[i]=t
            }
            p.clear()
            p.put(input)
            if(done!=null && done.params.get(95)>0f){
                input.clear();contactValues.clear();contactValues.put(input)
            }
            java.util.Arrays.fill(input.array(),64,256,0f)
            p.put(3,elapsed)
            p.put(39,max(kick,oldKick))
            p.put(40,max(snap,oldSnap))
            f.epoch=epoch;f.film=film;f.entering=enteringNow
            f.songMs=if(s.lyricRunning && !s.deckOpen && s.lyricsVisible) s.songClock(t) else -1L
            f.songSerial=serial
            sent=t;f.submitted=SystemClock.elapsedRealtimeNanos()
            queued=f
            if(!busy){busy=true;watchdog=f.submitted;launch=true}
            done
        }
        if(launch)s.executor.execute(produce)
        if(show==null)return
        val cost=show.end-show.begin
        val queue=(show.begin-show.submitted)/1000L
        val margin=(SystemClock.elapsedRealtimeNanos()-show.end)/1000L
        val previousStart=lastUpload
        val completed=show.vertex
        completed.clear()
        // Sample ingestion through successful mesh upload. This excludes
        // tracking, physical movement, display scan-out and compositor delay.
        // Copy counters before recycling this slot; never read a reused buffer.
        val actionAt=if(show.params.get(89)>0f)show.submitted else 0L
        val flowing=show.params.get(152)>.05f
        val coasting=flowing && actionAt==0L && show.params.get(57)==0f && show.params.get(91)<5f
        val accepted=try {
            // Glyphs exclude contact donors. Do their work before the last
            // read of tracking data, keeping the simulation input unchanged.
            if(show.songSerial!=serial)show.songMs=-1L
            words?.frame(completed,t,s,show.params,show.songMs)
            // Direct light may use a fresh onset while physics finishes the next pose.
            if(s.ramp==1f && s.target && s.active && s.five[7]>.5f &&
               show.songSerial==serial && show.film==null && show.params.get(165)>.98f){
                nowFloats.clear(); nowFloats.put(s.five,0,8)
                TideKernel.lateLamp(completed,show.uniform,nowLamp)
            }
            val contactMask=show.params.get(95).toInt()
            if(contactMask>0){
                // Ephemeral contact neighbourhoods for the two hands, tint and growth.
                for(k in 0..51)contactValues.put(4+k,show.params.get(96+k))
                if(s.refreshHands(contactValues)) registration.transformHands(contactValues)
                TideKernel.contact(completed,contactInput,contactMask)
            }
            mesh.updateRawMeshVertexBuffer(0){it.put(completed);true}
        }finally{
            if(show.params.get(95)>0f) {
                contactValues.clear()
                contactValues.put(wiped)
            }
            synchronized(guard){recycle(show)}
        }
        if(!accepted){
            meter.retry()
            val now=SystemClock.elapsedRealtime()
            if(!pendingUpload){rejectedSince=now;s.note("upload_retry")}
            check(now-rejectedSince<550L)
            return
        }
        lastUpload=t
        if(s.active)meter.commit(t,cost,actionAt,words?.inkVisible==true,coasting,flowing) else meter.reset()
        if(lastStats==0L)lastStats=t
        val copied=(SystemClock.elapsedRealtimeNanos()-t)/1000L
        val age=if(previousStart>0L)(t-previousStart)/1000L else 0L
        if(age>18000 || copied>6500 || cost>9500000 || lastStats+10000000000L<=t){
            Log.i("TideRide","timing dispatchUs="+age+" computeUs="+cost/1000L+" uploadUs="+copied+" queueUs="+queue+" marginUs="+margin+" workerMiss="+late+" merged="+coalesced)
            late=0;coalesced=0;lastStats=t
        }
        if(pendingUpload){rejectedSince=0L;s.note("upload_resumed")}
        if(!drawn){s.hasPresented=true;model.enabled=true;drawn=true;s.note("points_visible")}
    }
    fun close(){
        invalidate()
        model.removeFromParent();mesh.close()
        materials.forEach{it.close()}
    }
}
@Composable internal fun TideRoom(){
    val s=TideHost.current ?: return
    val container = com.pico.spatial.ui.platform.LocalSpatialContainerStateManager.current
    val onstage by container.isOnstage
    val focused by container.isFocused
    LaunchedEffect(onstage, focused){
        Log.i("TideRide","stage onstage=$onstage focused=$focused")
        s.stageVisibility(onstage && focused)
    }
    var owned by remember { mutableStateOf<TideGeometry?>(null) }
    var wordsPanel by remember(s) { mutableStateOf<NebulaWords?>(null) }
    LaunchedEffect(s, wordsPanel) {
        val words = wordsPanel ?: return@LaunchedEffect
        snapshotFlow { if (s.visible && s.target && s.ramp == 1f && s.lyricsVisible) s.dustCue else null }.collectLatest { cue ->
            words.show(cue) { s.dustCue == cue && s.lyricsVisible && s.target && s.ramp == 1f }
            if (cue != null && cue == s.dustCue) words.prepare(s.dustFollowing)
        }
    }
    var placeDeck by remember(s) { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val parked=s.handsEnabled && !s.deckOpen
    LaunchedEffect(placeDeck,parked) { placeDeck?.invoke(parked) }

    // Decode once on a worker, publishing only after all atlases are ready.
    // An early exit releases partial loads and cannot resurrect a closed stage.
    val atlases=remember(s){ArrayList<TextureResource>(6)}
    var ready by remember(s){mutableStateOf(false)}
    LaunchedEffect(s){
        var published=false
        val started=SystemClock.elapsedRealtime()
        try{
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){
                for(name in arrayOf("prism.png","vapour.png","silk.png","fieldlight.png","loom/strata.png","aurorae.png")){
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    atlases.add(TextureResource.load(name,com.pico.spatial.core.ecs.LoadType.FROM_ASSETS,TextureCreateOption().apply{
                        colorSpace=TextureColorSpace.RAW
                        mipmapMode=if(name=="loom/strata.png"||name=="aurorae.png") TextureMipmapMode.GENERATE_ALL else TextureMipmapMode.NONE
                    }))
                }
            }
            if(s.target){
                published=true; ready=true
                Log.i("TideRide","atlasReady ms="+(SystemClock.elapsedRealtime()-started))
            }
        }catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:Exception){Log.e("TideRide","atlas failed",e);s.target=false}
        finally{ if(!published) atlases.forEach{it.close()} }
    }
    LaunchedEffect(s){
        while(true)withFrameNanos {
            if(s.staged && s.mesh!=null){
                s.stageHeartbeat=SystemClock.uptimeMillis()
                s.tick?.invoke()
            }
        }
    }
    if(ready) SpatialView(modifier=Modifier.fillMaxSize(),attachments={
        AttachmentPanel(id="musicControls",size=androidx.compose.ui.unit.IntSize(1560,312),
            alignment=com.pico.spatial.core.ecs.AttachmentPanelComponent.Alignment.CENTER) {
            val deck=androidx.compose.ui.platform.LocalView.current
            DisposableEffect(deck) {
                s.deckView=deck
                onDispose { if(s.deckView===deck)s.deckView=null }
            }
            if(s.anchored && s.visible && s.target && s.ramp==1f) TideReturn(s, anchored=true)
        }
    },initial={ content, panels ->
        runCatching {
            val g=TideGeometry(s,atlases)
            owned=g
            content.addEntity(g.model)
            // Compose's localToStage returns Stage *pixels*. Convert in the
            // receiving Stage view so its own density, origin and depth apply.
            s.albumStage={ pixel ->
                val frame=content.localSpatialCoordinateSpace
                val local=content.convertPosition(pixel,com.pico.spatial.core.ecs.ViewCoordinateSpace.Global,frame)
                frame.origin.convertPositionTo(local,null)
            }
            // Stage coordinates are in metres. Keep the control surface below
            // the horizon, independent of the hidden player's window transform.
            runCatching {
                val panel=requireNotNull(panels.entity("musicControls"))
                val transform=panel.components[com.pico.spatial.core.ecs.TransformComponent::class.java]
                    ?: com.pico.spatial.core.ecs.TransformComponent()
                transform.position=Vector3(0f,1.06f,-1.22f)
                panel.components[com.pico.spatial.core.ecs.TransformComponent::class.java]=transform
                content.addEntity(panel)
                // Park the collapsed shortcut outside the usual right-hand playing area.
                // The expanded transport stays at the original, central position.
                placeDeck={ collapsed ->
                    val at=if(collapsed)Vector3(.39f,.985f,-1.22f) else Vector3(0f,1.06f,-1.22f)
                    transform.position=at
                    panel.components[com.pico.spatial.core.ecs.TransformComponent::class.java]=transform
                }
                s.anchored=true
                s.note("deck_attached")
            }.onFailure{Log.w("TideRide","deck fallback",it)}
            runCatching {
                val words = NebulaWords(s.skyAssets)
                g.words = words
                wordsPanel = words
            }.onFailure { Log.w("TideRide","Lyrics panel unavailable",it) }
            s.mesh=g
            s.note("meshReady")
            }.onFailure{Log.e("TideRide","mesh failed",it);s.target=false}
    })
    DisposableEffect(s){
        onDispose {
            if(s.mesh===owned){s.albumStage=null;s.anchored=false;s.deckView=null;s.stageVisibility(false);s.mesh=null;s.visible=false;s.target=false;s.clearBloom()}
            runCatching { wordsPanel?.close() }
            wordsPanel=null
            placeDeck=null
            s.note("stageDisposed")
            runCatching { owned?.close() };owned=null
            if(ready)atlases.forEach{it.close()}
        }
    }
}
