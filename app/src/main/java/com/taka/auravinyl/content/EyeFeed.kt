package com.taka.auravinyl.content

import android.content.Context
import android.content.pm.PackageManager
import com.pico.spatial.tracking.eye.EyeTrackingProvider
import com.pico.spatial.tracking.eye.EyeTrackingData
import java.nio.FloatBuffer

internal class EyeFeed : SpatialSample<EyeTrackingData>() {
    companion object {
        const val PERMISSION="com.picovr.permission.EYE_TRACKING"
        fun allowed(context:Context)=context.checkSelfPermission(PERMISSION)==PackageManager.PERMISSION_GRANTED
    }
    override fun create()=EyeTrackingProvider()
    override fun submit(data:EyeTrackingData,time:Float,p:FloatBuffer) {
        val pose=data.eyePose
        val pos=pose.position
        if(!pos.x.isFinite() || !pos.y.isFinite() || !pos.z.isFinite())return
        val q=pose.rotation
        val x=q.x; val y=q.y; val z=q.z; val w=q.w
        val n=x*x+y*y+z*z+w*w
        if(!n.isFinite() || n !in .9f..1.1f)return
        // Rotate optical forward (0, 0, -1) into global tracking space.
        val k=2f/n
        p.put(81,pos.x); p.put(82,pos.y); p.put(83,pos.z)
        p.put(84,-k*(x*z+w*y))
        p.put(85,k*(w*x-y*z))
        p.put(86,k*(x*x+y*y)-1f)
        p.put(80,1f)
    }
    override fun copySnapshot(src:FloatBuffer,p:FloatBuffer) { for(i in 80..86)p.put(i,src.get(i)) }
    override fun invalidate(p:FloatBuffer) { for(i in 80..86)p.put(i,0f) }
}
