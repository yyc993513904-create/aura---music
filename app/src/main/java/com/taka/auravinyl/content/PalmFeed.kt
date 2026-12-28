package com.taka.auravinyl.content

import android.content.Context
import android.content.pm.PackageManager
import com.pico.spatial.tracking.hand.HandTrackingProvider
import com.pico.spatial.tracking.hand.HandTrackingData
import com.pico.spatial.tracking.hand.HandPose
import java.nio.FloatBuffer

internal class PalmFeed : SpatialSample<HandTrackingData>() {
    companion object {
        const val PERMISSION="com.picovr.permission.HAND_TRACKING"
        fun allowed(context:Context)=context.checkSelfPermission(PERMISSION)==PackageManager.PERMISSION_GRANTED
    }
    override fun create()=HandTrackingProvider()

    // SDK 6.3.4 indexes follow OpenXR order. Write by joint index, not list
    // position. Missing joints stay zero in the cleared per-frame buffer.
    private fun hand(pose:HandPose?, p:FloatBuffer, old:Int, base:Int, time:Float) {
        val joints=pose?.handJoints ?: return
        for (i in joints.indices) {
            val joint=joints[i]
            val index=joint.index.ordinal
            if(index !in 0..25)continue
            val pos=joint.position
            val x=pos.x;val y=pos.y;val z=pos.z
            if(!x.isFinite() || !y.isFinite() || !z.isFinite() || (x==0f && y==0f && z==0f))continue
            val k=base+2+3*index
            p.put(k,x);p.put(k+1,y);p.put(k+2,z)
            if(index==0){
                p.put(old,1f);p.put(old+1,x);p.put(old+2,y);p.put(old+3,z)
                p.put(base,1f);p.put(base+1,time)
            }
        }
    }
    override fun submit(data:HandTrackingData, time:Float, p:FloatBuffer) {
        hand(data.left,p,64,96,time)
        hand(data.right,p,68,176,time)
    }
    override fun invalidate(p:FloatBuffer) {
        for(i in 64..71)p.put(i,0f)
        for(i in 96..255)p.put(i,0f)
    }
}
