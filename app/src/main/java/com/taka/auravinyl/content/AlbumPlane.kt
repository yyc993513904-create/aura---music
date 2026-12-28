package com.taka.auravinyl.content

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.math.Vector3
import kotlin.math.*

// 'null' in Entity conversions is the root of THAT scene. The desktop
// window's root is not the Stage's root. Bridge through both live entities
// first, then persist points relative to the Stage for the return trip.
internal class AlbumHit(val origin:Entity,val points:Array<Vector3>,
    val surface:Rect?=null,val projected:Array<Vector3>?=null,
    val windowX:Float=0f,val windowY:Float=0f,val crop:Rect?=null
) {
    fun stagePoints(model:Entity):Array<Vector3>? = runCatching {
        check(points.size==5 && origin.hasParent() && model.hasParent())
        Array(points.size) { i ->
            val p=points[i]
            val q=origin.convertPositionTo(p,model)
            val back=model.convertPositionTo(q,origin)
            val dx=p.x-back.x;val dy=p.y-back.y;val dz=p.z-back.z
            check(dx*dx+dy*dy+dz*dz<1e-6f)
            model.convertPositionTo(q,null)
        }
    }.getOrNull()?.takeIf { AlbumPlane.valid(it) }
}

internal class AlbumPlane private constructor(
    val rect:Rect, val depth:Dp, val scale:Float,
    private var original:AlbumHit?
) {
    // Normalized visible pixels of the original image, also used on return.
    val crop=original?.crop
    private var preflight=false
    private var painted:Array<Vector3>?=null
    private var backup:Array<Vector3>?=null
    private var placed:Array<Vector3>?=null

    // A valid entity-to-entity round trip says nothing about whether the
    // square is in view. Only keep this orientation for the single hand-off.
    private var sight:AlbumSight?=null
    var corrected=false
        private set
    fun align(view:java.nio.FloatBuffer) {
        if(placed==null)sight=AlbumSight.from(view)
    }
    fun prepare(model:Entity,s:TideSession?=null) {
        if(preflight)return
        preflight=true
        // The Stage can be absent at tap time and the desktop can be
        // detached by the first visible mesh. Read in the overlap as well.
        painted=s?.let { sample(it,scale)?.projected }
        backup=original?.stagePoints(model)
    }

    companion object {
        fun capture(s:TideSession):AlbumPlane {
            val r=s.albumRect
            val scale=s.albumScale.takeIf { it.isFinite() && it>0f } ?: 1f
            val dx=r.width*(scale-1f)*.5f
            val dy=r.height*(scale-1f)*.5f
            val shown=sample(s,scale)
            // The rendered bounds already include the live graphics scale.
            // Apply a measured scale only when the artwork was not laid out.
            return AlbumPlane(shown?.surface ?: Rect(r.left-dx,r.top-dy,r.right+dx,r.bottom+dy),
                s.albumDepth,scale,shown)
        }

        private fun sample(s:TideSession,scale:Float):AlbumHit? =
            runCatching { s.registration?.invoke(scale) }.getOrNull()

        // Check the opposite corner and centre too. A zero, detached or
        // temporarily non-affine view cannot define a useful release plane.
        internal fun valid(v:Array<Vector3>):Boolean = valid(v,false)

        private fun valid(v:Array<Vector3>,inModel:Boolean):Boolean {
            if(v.size!=5 || v.any{!it.x.isFinite()||!it.y.isFinite()||!it.z.isFinite()})return false
            val a=v[0];val b=v[1];val c=v[2]
            val ux=b.x-a.x;val uy=b.y-a.y;val uz=b.z-a.z
            val vx=c.x-a.x;val vy=c.y-a.y;val vz=c.z-a.z
            val w=sqrt(ux*ux+uy*uy+uz*uz)
            val h=sqrt(vx*vx+vy*vy+vz*vz)
            // A nonuniformly scaled model can turn a perfectly rectangular
            // world-space panel into an oblique, still valid parallelogram.
            val range=if(inModel).0025f..40f else .025f..4f
            if(w !in range || h !in range ||
                abs(ux*vx+uy*vy+uz*vz)>w*h*(if(inModel).995f else .10f))return false
            fun agrees(p:Vector3,t:Float):Boolean {
                val x=a.x+(ux+vx)*t-p.x
                val y=a.y+(uy+vy)*t-p.y
                val z=a.z+(uz+vz)*t-p.z
                return x*x+y*y+z*z<1e-6f
            }
            return agrees(v[3],1f) && agrees(v[4],.5f)
        }
    }

    private fun locate(s:TideSession,model:Entity):Array<Vector3>? {
        val view=sight
        fun usable(v:Array<Vector3>?)=v?.takeIf { valid(it) && (view==null || view.visible(it)) }
        // The held portrait belongs to the tap, so prefer the first
        // usable painted surface over any later desktop measurements.
        usable(original?.projected)?.let { return it }
        usable(painted)?.let { return it }
        val now=sample(s,scale)
        usable(now?.projected)?.let { return it }
        // A detached or culled canvas can still have a valid sibling.
        val prior=backup ?: original?.stagePoints(model)
        usable(prior)?.let { return it }
        val live=now?.stagePoints(model)
        usable(live)?.let { return it }
        if(view==null)return null
        corrected=true
        val desktop=original ?: now
        return view.inFront(prior ?: live ?: desktop?.points?.takeIf{valid(it)},
            desktop?.windowX ?: 0f,desktop?.windowY ?: 0f)
    }
    fun inMesh(s:TideSession,model:Entity):Array<Vector3>? {
        val world=placed ?: locate(s,model) ?: return null
        val local=runCatching { Array(world.size){model.convertPositionFrom(world[it],null)} }
            .getOrNull()?.takeIf { valid(it,true) } ?: return null
        placed=world
        original=null;painted=null;backup=null;sight=null
        return local
    }
}

// Tracking and the registered panel both use metres in the Stage root here.
// Compare before converting into a potentially rotated or scaled mesh.
// In the HMD basis, -Z looks forward and +Y looks up, as in Reach::Basis.
private class AlbumSight(
    private val eye:Vector3,private val right:Vector3,
    private val up:Vector3,private val forward:Vector3
) {
    companion object {
        fun from(p:java.nio.FloatBuffer):AlbumSight {
            val x=p.get(76);val y=p.get(77);val z=p.get(78);val w=p.get(79)
            val n=x*x+y*y+z*z+w*w
            val a=p.get(88);val b=p.get(89);val c=p.get(90)
            // The tracking listener can be temporarily unavailable at a
            // room switch. Use the normal stage view only as a last resort.
            if(p.get(87) !in 1f..1.11f || n !in .9f..1.1f ||
                !a.isFinite() || !b.isFinite() || !c.isFinite())
                return AlbumSight(Vector3(0f,1.65f,0f),Vector3(1f,0f,0f),
                    Vector3(0f,1f,0f),Vector3(0f,0f,-1f))
            val k=2f/n
            return AlbumSight(Vector3(a,b,c),
                Vector3(1f-k*(y*y+z*z),k*(x*y+w*z),k*(x*z-w*y)),
                Vector3(k*(x*y-w*z),1f-k*(x*x+z*z),k*(y*z+w*x)),
                Vector3(-k*(x*z+w*y),-k*(y*z-w*x),k*(x*x+y*y)-1f))
        }
    }
    fun visible(points:Array<Vector3>):Boolean {
        var left=0f;var top=0f;var width=0f;var topSlope=0f
        for(i in points.indices){
            val v=points[i]
            val x=v.x-eye.x;val y=v.y-eye.y;val z=v.z-eye.z
            val depth=x*forward.x+y*forward.y+z*forward.z
            if(depth !in .42f..5f)return false
            val u=(x*right.x+y*right.y+z*right.z)/depth
            val h=(x*up.x+y*up.y+z*up.z)/depth
            // A slightly clipped border or a glance toward the entrance
            // button does not relocate a physical player. Reject implausible
            // planes, not normal seated pitch or a genuinely off-axis album.
            if(abs(u)>1.65f || abs(h)>1.35f)return false
            when(i){
                0 -> {left=u;top=h}
                1 -> {width=u-left;topSlope=h-top}
                2 -> {
                    val area=width*(top-h)+topSlope*(u-left)
                    if(area !in .006f..1.55f)return false
                }
                // The position itself stays in metres, common to both eyes.
                // Allow 36 mm on either side when validating its centre.
                4 -> if(abs(u)+.036f/depth>1.08f || abs(h)>.69f)return false
            }
        }
        return true
    }
    fun inFront(source:Array<Vector3>?,windowX:Float,windowY:Float):Array<Vector3> {
        val half=if(source!=null) {
            val a=source[0];val b=source[1]
            .5f*hypot(hypot(a.x-b.x,a.y-b.y),a.z-b.z).coerceIn(.40f,.62f)
        }else .25f
        // Keep the original cover's extent when possible. Lock once,
        // never head-follow after release. The same cells return here.
        fun point(u:Float,v:Float):Vector3 {
            // Last resort when the shell did not publish any stage pose.
            // Preserve the jacket's measured offset inside the real window.
            val dx=u*half+(windowX*2f*half).coerceIn(-.89f,.89f)
            val dy=v*half+(windowY*2f*half).coerceIn(-.54f,.54f)
            val d=1.58f
            return Vector3(eye.x+forward.x*d+right.x*dx+up.x*dy,
                eye.y+forward.y*d+right.y*dx+up.y*dy,
                eye.z+forward.z*d+right.z*dx+up.z*dy)
        }
        return arrayOf(point(-1f,1f),point(1f,1f),point(-1f,-1f),point(1f,-1f),point(0f,0f))
    }
}
