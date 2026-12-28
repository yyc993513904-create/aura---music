package com.taka.auravinyl.content

import android.os.Bundle
import androidx.compose.ui.text.font.FontWeight
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.platform.ability.UpperLimbRenderMode
import com.pico.spatial.ui.platform.containers.*
import kotlinx.coroutines.launch

@Composable
internal fun rememberTide(warn:(String)->Unit):TideSession {
    val context=LocalContext.current
    val s=remember{TideSession(context.applicationContext)}
    val nav=LocalSpatialNavigator.current
    val view=LocalView.current
    val window=remember(s,view,nav){ TideWindow(s,view,nav) }
    val jobs=rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    fun request(){
        if(opening||closing||(!s.target&&s.mesh!=null))return
        if(s.target){
            if(s.returnCoverNeeded && s.ramp==1f){
                opening=true
                window.refreshingCover=true
                jobs.launch {
                    try {
                        // A minimized player's frame clock can be suspended. Keep the
                        // Stage rendering and reuse the registered pose of the locked panel.
                        val parked=TideWindow.touchView(s)!=null
                        if(!parked)kotlinx.coroutines.withTimeoutOrNull(300L) {
                            withFrameNanos { }
                            withFrameNanos { }
                        }
                        s.refreshForExit()
                    } catch(cancelled:kotlinx.coroutines.CancellationException){
                        throw cancelled
                    } catch(error:Exception){
                        Log.w("TideRide","refresh unavailable",error)
                    } finally {
                        s.target=false
                        window.refreshingCover=false
                        s.note("leave")
                        opening=false
                    }
                }
            } else {
                s.target=false
                s.note("leave")
            }
        }else if(!s.visible && s.canEnter){
            val generation=s.connectionGeneration
            // Read the visible window and its video together, before openStage.
            s.albumPlane=AlbumPlane.capture(s)
            val entry=s.entryArt()
            s.openingCover=entry
            opening=true
            s.failed=false
            s.target=true
            s.enteredAt=SystemClock.elapsedRealtime()
            s.note("enter")
            jobs.launch {
                val result=runCatching {nav.openStage(TideHost.ROOM,StageStyle.Full,Bundle(),UpperLimbRenderMode.Hidden)}
                Log.i("TideRide","open=$result")
                if(result.getOrNull() is OpenStageResult.Allowed){
                    s.acceptedAt=SystemClock.elapsedRealtime()
                    s.visible=true
                    s.note("allowed")
                    // An ordinary track change keeps the connection. A different
                    // provider or a disarm invalidates this asynchronous request.
                    fun stillConnected()=generation==s.connectionGeneration && !s.closed &&
                        s.armed && !s.unsupported && s.target
                    if(stillConnected())s.holdFrame(entry)
                    if(stillConnected())s.preparedToLift=true
                    else{
                        s.target=false
                        s.openingCover=null
                        s.note("entry_disconnected")
                    }
                }else{
                    s.openingCover=null
                    s.target=false
                    s.visible=false
                    s.albumPlane=null
                    warn("无法打开沉浸空间，音乐会继续播放")
                    s.note("denied")
                }
                opening=false
            }
        }
    }
    DisposableEffect(window){
        TideWindow.current=window
        onDispose {
            window.restore()
            if(TideWindow.current===window)TideWindow.current=null
        }
    }
    DisposableEffect(s){
        TideHost.current=s

        s.request={request()}
        onDispose{
            s.request=null
            s.close()
            if(TideHost.current===s) TideHost.current=null
            s.note("ownerDisposed")
        }
    }
    fun tick(){
                val active=try{s.update()}catch(e:Exception){
                    Log.e("TideRide","update",e)
                    s.failed=true
                    s.target=false
                    runCatching { s.mesh?.hide() }
                    warn("沉浸画面暂时不可用，音乐继续播放")
                    false
                }
                if(s.visible && !opening && !closing){
                    val now=SystemClock.elapsedRealtime()
                    val missing=if(!s.hasPresented) now-s.enteredAt>4600L && (!s.staged || s.mesh==null)
                        else (!s.staged && now-s.stagedAt>2500L)
                    if(s.target && (missing || !active)){
                        s.target=false
                        s.note("leave")
                        warn(if(missing || s.failed)"空间暂时无法加载" else "音乐连接已断开，已返回播放器")
                    }
                    // On restore PICO can stop the Stage clock. Wait until the
                    // whole jacket has landed and its mask is nearly opaque.
                    // Let the real player take over before the kernel fades out.
                    val handover=if(s.bloom!=null).060f else 0f
                    if(!s.target && s.ramp<=handover && TideWindow.touchView(s)!=null)window.restore()
                    if(!s.target && s.ramp==0f && s.foyer==0f){
                        closing=true
                        jobs.launch {
                            runCatching {nav.closeStage()}.onFailure{Log.e("TideRide","close",it)}
                            window.restore()
                            s.clearBloom()
                            s.visible=false
                            s.note("compact")
                            closing=false
                        }
                    }
                }
    }
    DisposableEffect(s){
        s.tick=::tick
        onDispose{s.tick=null}
    }
    // While immersed, the room frame clock has priority over the rear player.
    // A hidden or disposed room can never prevent close or restart.
    LaunchedEffect(s){
        while(true)withFrameNanos{
            if(!s.staged || s.mesh==null || SystemClock.uptimeMillis()-s.stageHeartbeat>42L)tick()
        }
    }
    return s
}

