package com.taka.auravinyl.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.core.math.Quat
import java.nio.FloatBuffer

// Stage tracking samples and the mesh inhabit different spaces. Sample the
// actual parent chain once on the stage thread, before copying to either slot.
// Points include translation. Beam directions must never include translation.
internal class StageRegistration {
    private val ox=Vector3(1f,0f,0f)
    private val oy=Vector3(0f,1f,0f)
    private val oz=Vector3(0f,0f,1f)
    private val basis=FloatArray(12)
    private fun axis(i:Int,r:Vector3) {
        basis[i]=r.x-basis[0];basis[i+1]=r.y-basis[1];basis[i+2]=r.z-basis[2]
        val n=basis[i]*basis[i]+basis[i+1]*basis[i+1]+basis[i+2]*basis[i+2]
        check(n in .01f..100f)
    }
    private fun transform(p:FloatBuffer,i:Int,dir:Boolean=false,optional:Boolean=false) {
        val x=p.get(i);val y=p.get(i+1);val z=p.get(i+2)
        if(optional && x==0f&&y==0f&&z==0f)return
        val a=basis
        val u=x*a[3]+y*a[6]+z*a[9]
        val v=x*a[4]+y*a[7]+z*a[10]
        val w=x*a[5]+y*a[8]+z*a[11]
        if(dir) {
            val f=1f/kotlin.math.sqrt(u*u+v*v+w*w)
            if(!f.isFinite()){p.put(80,0f);return}
            p.put(i,u*f);p.put(i+1,v*f);p.put(i+2,w*f)
        } else {
            p.put(i,u+a[0]);p.put(i+1,v+a[1]);p.put(i+2,w+a[2])
        }
    }
    // Same basis used by apply() on this frame. p already contains the
    // transformed head position, so only transform newly copied joints.
    fun transformHands(p:FloatBuffer) {
        for(side in 0..1) {
            val start=96+80*side
            if(p.get(start)<.5f)continue
            for(k in 0..25)transform(p,start+2+3*k,optional=true)
            val palm=65+4*side
            for(k in 0..2)p.put(palm+k,p.get(start+2+k))
        }
    }
    fun apply(model:Entity,p:FloatBuffer) {
        // Opening the hand tracking panel or a blink can leave a valid
        // head pose on its own. It still belongs to the same model space.
        if(p.get(75)==0f && p.get(80)==0f && p.get(87)==0f)return
        try {
            val t=model.convertPositionFrom(Vector3.ZERO,null)
            check(t.x.isFinite()&&t.y.isFinite()&&t.z.isFinite())
            basis[0]=t.x;basis[1]=t.y;basis[2]=t.z
            axis(3,model.convertPositionFrom(ox,null))
            axis(6,model.convertPositionFrom(oy,null))
            axis(9,model.convertPositionFrom(oz,null))
            if(p.get(87)>.5f) {
                transform(p,88)
                val n=p.get(76)*p.get(76)+p.get(77)*p.get(77)+p.get(78)*p.get(78)+p.get(79)*p.get(79)
                val q=if(n in .9f..1.1f) Quat(p.get(76),p.get(77),p.get(78),p.get(79)) else Quat.identity()
                val result=model.convertRotationFrom(q,null)
                p.put(76,result.x);p.put(77,result.y);p.put(78,result.z);p.put(79,result.w)
            }
            if(p.get(80)>.5f){transform(p,81);transform(p,84,dir=true)}
            transformHands(p)
        } catch(_:RuntimeException) {
            // No feeding a partially transformed pose on attach or on resume.
            for(i in 64..71)p.put(i,0f)
            for(i in 76..90)p.put(i,0f)
            for(i in 96..255)p.put(i,0f)
        }
    }
}
