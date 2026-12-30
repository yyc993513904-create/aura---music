
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <array>
#include <new>
#ifndef HOST_CHECK
#include <jni.h>
#endif
using namespace std;
constexpr int N=16384,H=1536, DUST=384, STARS=DUST+12*32, BASE_VEIL=STARS*4+12*40*7,
   SKY=65*7*2, OPAL=121*15, FACETS=34*5*6, EXTRA=SKY+OPAL+FACETS, W=BASE_VEIL+EXTRA, BASE_TOTAL=N*3+H*4+W, FINE=2912,
   BAND_START=BASE_TOTAL+3*FINE, SKY_BANDS=8*65*7, HELD_BANDS=4*49*7,
   DEEP_START=BAND_START+SKY_BANDS+HELD_BANDS, FLOW_START=DEEP_START+2*97*9,RETURN_START=FLOW_START+10*33*5,HAND_START=RETURN_START+2*49*5,TOTAL=HAND_START+640*3;
inline float easeBloom(float t) { float u=clamp(t,0.f,1.f); return u*u*(3.f-2.f*u); }
struct Tide { float sea; float coil; float drift; float hush; float rise; float after; float wind; float phase; float sweep; float arc; float front; };
struct Music { float attack; float bass; float rhodes; float lead; float bell; float voice; float density; float drums; float openness; float intensity; float breath; float impulse; float phase; float stroke; float kickLight; float tickLight; float undertone; float fill; float lowResidue; float highResidue; float middleNote; float strike; float strikeTime; float accent; float contour; float turn; float arch; float pigment; float recall; float singing; float crest0; float crest1; float crest2; };
struct Rip { float open; float cross; float remnant; float heat; float air; float hinge; float falling; float memory; };
struct Film {const float *path,*source,*current;const int *colors;float pressure;bool returning=false;};

struct Follow {
    using Vec=float __attribute__((vector_size(16)));
    static constexpr int count=N+12*40*7+384;
    Vec last[count],relaxed[count];
    float drag;
    float gain,angular,linear;
    bool cloud=false,veil=false;
    inline void tick(float dt,float ramp) {
        gain=1.f-exp(-dt*31.f);
        // Ease in the second pole only after leaving the artwork.
        // Releasing it before landing keeps the registered cover exact.
        drag=easeBloom((ramp-.60f)*3.55f)*exp(-dt*12.4f);
        angular=dt*2.62f;linear=dt*11.5f;
        if(ramp<=.49f)cloud=false;
        if(ramp<=.54f)veil=false;
    }
    inline void approach(int i,float &x,float &y,float &z) {
        Vec point={x,y,z,0.f};
        if(i<N?cloud:veil){
            const Vec prior=last[i],delta=(point-prior)*gain;
            const Vec d2=delta*delta, q=prior*prior;
            const float len2=d2[0]+d2[1]+d2[2];
            const float cap2=min(linear*linear,angular*angular*max(.11f,q[0]+q[1]+q[2]));
            // Avoid introducing a hard acceleration edge at the limiter knee.
            float t=len2/max(1.e-10f,cap2);
            point=prior+delta*(1.f/sqrt(.5f*(1.f+t+sqrt((1.f-t)*(1.f-t)+.054f))));
            last[i]=point;
            point+=(relaxed[i]-point)*drag;
            x=point[0];y=point[1];z=point[2];
        }else{
            last[i]=point;
        }
        relaxed[i]=point;
    }
};

struct Horizon {
    float phi=0,air=0,height=0,color=0,flare=0;
    float note=0,back=0,tilt=0,bend=0,breath=0,rest=0,activity=0;
    // A second integration of the spectral colour, balance and turns.
    // There is no beat-to-position path. Trills can affect the local
    // illumination but never yank either horizon.
    float hueBalance=0,pressure=0,bow=0,torque=0,hang=0,span=0,glide=0,call=0,reprise=0,stress=0;
    // Additional inertia applies to the alternate meshes only. Local
    // radiance and the original particle gestures still use fresh input.
    struct Fabric {
        float air=0;
        float height=0;
        float color=0;
        float note=0;
        float back=0;
        float tilt=0;
        float bend=0;
        float breath=0;
        float rest=0;
        float activity=0;
        float bow=0;
        float torque=0;
        float hang=0;
        float span=0;
        float call=0;
        float reprise=0;
        float stress=0;
        float glide=0;
    } fold;
    Horizon surface() const {
        Horizon h=*this;
        h.air=h.fold.air;
        h.height=h.fold.height;
        h.color=h.fold.color;
        h.note=h.fold.note;
        h.back=h.fold.back;
        h.tilt=h.fold.tilt;
        h.bend=h.fold.bend;
        h.breath=h.fold.breath;
        h.rest=h.fold.rest;
        h.activity=h.fold.activity;
        h.bow=h.fold.bow;
        h.torque=h.fold.torque;
        h.hang=h.fold.hang;
        h.span=h.fold.span;
        h.call=h.fold.call;
        h.reprise=h.fold.reprise;
        h.stress=h.fold.stress;
        h.glide=h.fold.glide;
        return h;
    }
    void push(const Music& m,const Tide& t,const Rip& w,float dt){
        auto trail=[dt](float &x,float v,float rate){x+=(v-x)*(1.f-exp(-rate*dt));};
        trail(air,clamp(.24f*m.intensity+.34f*t.arc+.44f*w.hinge+.41f*t.drift,0.f,1.f),.39f);
        trail(height,.46f*t.sea+.65f*w.open+.61f*t.coil,.32f);
        trail(flare,clamp(.37f*m.bass+.46f*m.kickLight+.29f*t.sea,0.f,1.f),1.4f);
        trail(color,.56f*m.pigment+.44f*t.drift-.52f*t.sea,.51f);
        trail(note,m.crest0,2.7f);trail(back,m.crest2,2.25f);
        trail(tilt,m.turn,2.3f);trail(bend,m.arch,2.1f);
        trail(breath,.67f*m.singing+.33f*m.middleNote,1.6f);
        trail(rest,.54f*t.sea+.45f*t.coil+.32f*w.open,1.07f);
        trail(activity,clamp(.35f*m.intensity+.60f*m.singing+.36f*m.bass,0.f,1.f),1.2f);
        trail(hueBalance,m.pigment,.59f);
        trail(pressure,clamp(1.77f*(m.voice-m.bass)+.66f*m.bell+.57f*m.lead,-1.f,1.f),.87f);
        trail(bow,tanh(2.2f*hueBalance+.61f*pressure+.39f*note),.68f);
        trail(torque,tanh(3.1f*(note-.53f*back)+1.48f*tilt-.53f*bend),.93f);
        trail(hang,tanh(2.8f*height+1.45f*rest+.72f*air-.85f),.62f);
        trail(span,clamp(.63f*bend+.45f*back+.31f*tilt+.36f*color,-1.f,1.f),1.01f);
        trail(call,m.middleNote,.93f);
        trail(reprise,m.recall,1.06f);
        trail(stress,clamp(.46f*m.voice+.52f*m.singing+.24f*m.intensity+.72f*m.drums,0.f,1.f),.59f);
        // Integrated spectral motion persists through timbral changes.
        glide+=dt*(.031f*activity+.17f*bow+.131f*hang+.27f*torque+.091f*pressure);
        auto advance=[dt](float &x,float y,float limit){
            float d=y-x;
            // Continuous dead zone with no snap when crossing the threshold.
            float travel=d*(d*d/(d*d+.000081f));
            x+=dt*limit*tanhf(1.76f*travel/limit);
        };
        advance(fold.air,air,0.56f);
        advance(fold.height,height,0.42f);
        advance(fold.color,color,0.53f);
        advance(fold.note,note,0.35f);
        advance(fold.back,back,0.38f);
        advance(fold.tilt,tilt,0.32f);
        advance(fold.bend,bend,0.28f);
        advance(fold.breath,breath,0.51f);
        advance(fold.rest,rest,0.69f);
        advance(fold.activity,activity,0.65f);
        advance(fold.bow,bow,0.37f);
        advance(fold.torque,torque,0.42f);
        advance(fold.hang,hang,0.38f);
        advance(fold.span,span,0.31f);
        advance(fold.call,call,0.54f);
        advance(fold.reprise,reprise,0.62f);
        advance(fold.stress,stress,0.46f);
        advance(fold.glide,glide,0.31f);
        phi+=dt*(.018f+.13f*air+.11f*height+.089f*activity);
    }
};
#include "Orbit.h"
#include "MusicLight.h"
#include "FiveLight.h"
#include "AlbumInk.h"
#include "PluckCurrent.h"
struct Ensemble;
struct DriftBuffer;
struct Frame {const FiveLight* five=nullptr;const PluckCurrent* handFlow=nullptr;const DriftBuffer* drift=nullptr;Horizon sky;float filmWeight,ridgeWeight;Follow* follow;float* xyz; float source[3];float ramp,kernel;Tide undertow;Music music;Rip wave;Film* bloom;float inertia[5];Frame* pigment;const Orbit* orbit=nullptr;const Ensemble* interaction=nullptr;const AlbumInk* entry=nullptr;const MusicLight* lighting=nullptr;};
struct Vertex {float x,y,z; __fp16 u,v,r,g,b,a;};
#include "Ensemble.h"
static_assert(sizeof(Vertex)==24 && BASE_TOTAL==65473 && FLOW_START==80967 && HAND_START==83107 && TOTAL==85027);
inline void put(Vertex& q,float x,float y,float z,float u,float v,float r,float g,float b) {
    q.x=x;q.y=y;q.z=z;q.u=u;q.v=v;q.r=r;q.g=g;q.b=b;q.a=1.f;
}
// Soft local contrast, evaluated only for distant unplayed light. The
// four lobes follow the centres of the retained matter. Touch, its dust
// and the open album are never filtered. No screen-space postprocess.
struct Contrast {
    using P=Reach::P;
    P rays[10]{};float strength[10]{};int n=0;
    void prepare(const Ensemble* e){
        if(!e || !e->enabled || !e->near.initialized)return;
        const auto& r=e->near;
        // Before a pull only the palm's background recedes. Lost tracking
        // decays through the same contact gain as the dust displacement.
        const float idle=1.f-easeBloom(r.strength*1.66f);
        if(idle>.01f)for(const auto& arm:r.hand){
            const auto& contact=arm.surface;
            P target=contact.centre-r.eye;
            if(contact.gain>.01f && target.sq()>.03f){
                rays[n]=target*(1.f/target.len());
                strength[n++]=.93f*contact.gain*idle;
            }
        }
        for(int group=0;group<2;group++){
            float energy=easeBloom((group==r.second?r.strength:r.other.strength)*1.58f);
            if(energy<.005f)continue;
            P sum[4]{};int counts[4]{};
            const int start=Reach::startOf(group);
            for(int i=start;i<start+Reach::countOf(group);i++){
                const auto& a=r.node[i];
                if(!a.retained)continue;
                int k=std::clamp(int((a.material+.5f)*4.f),0,3);
                sum[k]=sum[k]+(a.p-r.eye);counts[k]++;
            }
            for(int k=0;k<4;k++)if(counts[k]>1 && sum[k].sq()>.01f){
                rays[n]=sum[k]*(1.f/sum[k].len());
                strength[n++]=energy*easeBloom(counts[k]*.125f);
            }
        }
    }
    inline float shadow(P ray)const{
        float z=0;
        for(int i=0;i<n;i++)z=max(z,(ray.dot(rays[i])-.89f)*9.091f*strength[i]);
        return easeBloom(z);
    }
};
struct Output {Vertex *v; float gate,glow; int glints;float fineGate=0.f,flow=0.f;Contrast contrast{};};
inline void emit(Output& out,int i,float x,float h,float z,float radius,float u,float v,float pr,float pg,float pb,int hue,int energy,float gain,float mix,float cr,float cg,float cb,float veil=0){
    const float d2=x*x+h*h+z*z;
    const float dist=sqrt(max(.000001f,d2)), flat=sqrt(max(.0000001f,x*x+z*z));
    // Bound screen cost even for lofts that graze the listener.
    // Tighten the largest stellar cores without thinning the small points.
    // Continuous at the end of album flight. Hand grains use another path.
    const float bulk=clamp((radius-.0032f*dist)*178.f/dist,0.f,1.f);
    const float r=min(radius,.0095f*dist)*(1.f-(.114f+.090f*bulk)*out.fineGate);
    // Soften unplayed points only after the cover has dissolved. Leave
    // fingertips and independent touchable grains on their original path.
    const float pin=(1.f-out.fineGate*(.257f+.324f*Orbit::hash(i+6267)))*
       (1.f-.66f*out.fineGate*out.contrast.shadow({x/dist,h/dist,z/dist}));
    pr*=pin;pg*=pin;pb*=pin;
    const float dx=-z/flat,dz=x/flat,ax=dx*r,az=dz*r,by=r/dist;
    const float ux=-dz*h*by,uy=flat*by,uz=dx*h*by,y=h+1.65f;
    Vertex* a=out.v+3*i;
    put(a[0],x-ax-.60f*ux,y-.60f*uy,z-az-.60f*uz,u-.0065f,v-.0156f,pr,pg,pb);
    put(a[1],x+ax-.60f*ux,y-.60f*uy,z+az-.60f*uz,u+.0065f,v-.0156f,pr,pg,pb);
    put(a[2],x+1.18f*ux,y+1.18f*uy,z+1.18f*uz,u,v+.03068f,pr,pg,pb);
    // Distant filaments inherit the moving field and its album colour.
    // Jitter in three axes avoids pairs of identical, screen-locked stars.
    // When a free slot enters the hands, Reach draws its own fine sample
    // instead. The two paths are exclusive, including fade and loss of pose.
    const auto& layout=Reach::map();
    const int slot=int(layout.fine[i])-1;
    if(slot>=0){
        Vertex* t=out.v+BASE_TOTAL+3*slot;
        if(out.fineGate<=0 || r<=0){
            memset(t,0,3*sizeof(Vertex));
        }else{
            const auto& f=layout.lace[slot];
            const float tilt=.48f+.18f*out.flow;
            const float reach=dist*(.015f+.022f*f.lum);
            const float offset=reach*f.delta.x;
            const float lift=reach*(tilt*f.delta.x+.54f*f.delta.y);
            const float tuck=1.f+.023f*f.delta.z;
            const float X=x*tuck+dx*offset-dz*(h/dist)*lift;
            const float Y=h*tuck+(flat/dist)*lift;
            const float Z=z*tuck+dz*offset+dx*(h/dist)*lift;
            const float size=min(.0033f*dist,r*(.64f+70.f*f.width));
            const float value=out.fineGate*(.41f+.56f*f.lum);
            const float glow=value/(1.f+.13f*max({0.f,pr,pg,pb}));
            const float R=pr*glow*(.83f+.13f*f.lum),G=pg*glow*1.02f,B=pb*glow*1.09f;
            const float side=size/flat,top=side/dist;
            const float crossX=-z*side,crossZ=x*side;
            const float bandX=-x*h*top,bandY=flat*size/dist,bandZ=-z*h*top;
            put(t[0],X-crossX-.60f*bandX,Y+1.65f-.60f*bandY,Z-crossZ-.60f*bandZ,u-.0061f,v-.01464f,R,G,B);
            put(t[1],X+crossX-.60f*bandX,Y+1.65f-.60f*bandY,Z+crossZ-.60f*bandZ,u+.0061f,v-.01464f,R,G,B);
            put(t[2],X+1.18f*bandX,Y+1.65f+1.18f*bandY,Z+1.18f*bandZ,u,v+.0288f,R,G,B);
        }
    }
    // Stable mixed sample of the original light-bearing subset (3 of 8).
    if((i&3)!=2 || ((i>>2)*5&7)>=3 || out.gate<=.001f)return;
    const int j=out.glints++;
    const unsigned hash=uint32_t(i)*2654435761u;
    const float seed=float(hash>>16)*.000015259f;
    const bool wide=(hash&0x3800)==0;
    const int tile=((hash>>9)&3)+(wide?4:0);
    // Crop only the faint outer padding of this halo atlas. Keep the texel
    // footprint, centre and brightness of the core unchanged in both eyes.
    constexpr float crop=.84f;
    // Differentiate the pinprick and translucent haze without adding a pass.
    const float depth=clamp((dist-1.8f)*.137f,0.f,1.f);
    const float lens=1.f-out.fineGate*(wide?.044f:.157f-.071f*depth);
    const float w=dist*crop*lens*(1.f+1.55f*veil)*(wide?.038f+.011f*seed:.009f+.009f*seed)*(hue<4?.72f:1.f);
    const float tx=dx*w,tz=dz*w;
    const float f=w*.84f/dist, bx=-dz*h*f,byy=flat*f,bz=dx*h*f;
    const float l=out.gate*(1.f-.56f*out.fineGate*out.contrast.shadow({x/dist,h/dist,z/dist}))*(1.f-.28f*out.fineGate)*easeBloom((dist-.61f)*.68f)*out.glow*gain*gain*(.62f+.047f*energy)*(wide?.22f:.63f);
    const float red=(mix*cr+(1.f-mix)*pr+.045f)*l;
    const float green=(mix*cg+(1.f-mix)*pg+.043f)*l;
    const float blue=(mix*cb+(1.f-mix)*pb+.05f)*l;
    const float u0=(tile&3)*.25f+.125f,v0=.875f-(tile>>2)*.25f;
    Vertex* b=out.v+N*3+4*j;
    put(b[0],x-tx-bx,y-byy,z-tz-bz,u0-(.124f*crop),v0-(.124f*crop),red,green,blue);
    put(b[1],x+tx-bx,y-byy,z+tz-bz,u0+(.124f*crop),v0-(.124f*crop),red,green,blue);
    put(b[2],x-tx+bx,y+byy,z-tz+bz,u0-(.124f*crop),v0+(.124f*crop),red,green,blue);
    put(b[3],x+tx+bx,y+byy,z+tz+bz,u0+(.124f*crop),v0+(.124f*crop),red,green,blue);
}

struct Voice {
    float x,y,z,drift,tilt,power,r,g,b;
    inline float lightAt(float X,float Y,float Z) const {
        const float q=1.f/max(3.6f,1.65f-Z);
        const float u=(X*q-x)*3.6f, v=(Y*q-y)*5.2f-tilt*u;
        return easeBloom(1.f-.73f*u*u-1.04f*v*v);
    }
};
struct Voices {
    Voice line[3];
    float axis,lean,arch,spine,trace,wake,body,recall;
    float bloom,spread,colour,focusX,focusY;
    explicit Voices(const Frame &s) {
        const auto &m=s.music;const auto &t=s.undertow;
        // A slow drift from the same integrals as the main cloud. The centers
        // never follow the head, rotate between players, or move on an onset.
        const float wind=sin(.24f*t.wind), tide=cos(.134f*t.phase);
        const float bass=min(1.08f,max(.66f*m.kickLight+.12f*m.lowResidue,1.15f*m.accent));
        bloom=m.accent;
        spread=easeBloom(m.strikeTime*7.6f);
        colour=m.pigment;axis=m.contour;lean=m.turn;arch=m.arch;
        spine=m.crest0;trace=m.crest1;wake=m.crest2;
        body=m.singing;
        recall=m.recall*body;
        const float edge=min(1.f,1.23f*m.tickLight+.46f*m.highResidue);
        line[0]={-.288f+.059f*wind+.034f*s.sky.rest,-.132f+.038f*tide-.052f*s.sky.height,5.88f,.38f*wind,.32f+.18f*tide,bass,1.f,.461f,.151f};
        const float tether=1.f-.73f*body;
        // A line can breathe across its own register. Preserve a little
        // local gas motion while the fold returns to its phrase anchor.
        const auto &h=s.sky;
        const float roam=.089f*h.note+.061f*h.tilt-.074f*h.bend;
        const float swell=.064f*h.bend-.036f*h.tilt+.025f*h.rest;
        line[1]={-.037f-.044f*tide*tether+.044f*m.pigment+0.74f*roam,.206f+0.74f*swell+.030f*wind*tether+.067f*trace,
                 5.26f-.43f*h.note-.18f*h.tilt,.43f*tide*tether+.51f*h.tilt,-.37f-.26f*wind*tether+.35f*arch+0.518f*h.bend,m.middleNote,
                 .694f+.236f*m.pigment,.412f+.149f*arch,1.f};
        line[2]={ .294f-.047f*wind,.035f-.049f*tide,5.55f,-.31f*wind,.76f-.24f*tide,edge,.22f,.88f,1.f};
        const float at=clamp(.88f*trace+.33f*arch,-.82f,.82f);
        focusX=line[1].x+.18f*at-.017f*colour;
        focusY=line[1].y+.046f*trace+.036f*arch+.025f*at*lean;
    }
    inline float shade(float X,float Y,float Z) const {
        const float q=1.f/max(3.6f,1.65f-Z);
        const float u=(X*q-focusX)*4.6f,v=(Y*q-focusY)*7.2f-(.35f*arch-.32f)*u;
        return easeBloom(1.f-.78f*u*u-.67f*v*v);
    }
    static inline float identity(int i,int role) {
        if(role==3)return 0.f;
        unsigned j=(unsigned(i)+11891u)*0x7feb352du;
        j=(j^(j>>15))*0x846ca68bu;
        const float u=float(j>>16)*(1.f/65535.f);
        return easeBloom(((role==1?.377f:.414f)-u)*8.1f);
    }
    // Use the evolving physical positions to form filaments, preserving
    // local neighbours. The softer margins can fold back into the main cloud.
    inline float project(int role,const float* p,float share,int id,float& x,float& y,float& z) const {
        const auto &v=line[role];
        const float u=.68f*p[0]+.27f*p[1]+.18f*(p[2]-4.7f);
        const float q=.62f*p[1]-.18f*p[0]-.41f*(p[2]-4.7f);
        const float a=u/sqrt(1.24f+u*u),b=q/sqrt(1.45f+q*q);
        float wx=.205f*a+.054f*b*v.drift;
        float wy=.091f*b+(.77f*v.tilt)*wx+(.064f*a*a-.022f)*(role==2?-1.f:1.f)+.052f*v.drift*(a-b);
        float thread=1.f;
        if(role==1){
            // Stable grains keep their place in the phrase. Only a fraction
            // is drawn to its spine so eddies can continue to come and go.
            unsigned r=(unsigned(id)+0x293cu)*0x9e3779b9u;
            const float seed=float(r>>16)*(2.f/65535.f)-1.f;
            r=(r^(r>>15))*0x85ebca6bu;
            const float bank=float(r>>16)*(2.f/65535.f)-1.f;
            // The grain's bank is stable. The local gas keeps its own eddies.
            const float heart=easeBloom((.86f-abs(bank)) * 1.70f);
            const float tie=(.39f+heart*(.54f+.043f*recall))*body;
            const float ca=a+tie*(.39f*seed-a);
            const float cb=b+tie*(.55f*bank-b);
            const float strand=.54f*ca+.57f*seed-.12f*cb;
            const float mist=.50f*cb+.29f*bank;
            const float home=.75f*seed+.14f*bank+.11f*ca;
            // The current note and its two receding crests pull on the
            // same row of grains. The bend is carried by the note sequence.
            const float wing=.5f+.5f*home;
            const float old=wake+wing*(trace-wake);
            const float now=trace+wing*(spine-trace);
            const float arc=old+wing*(now-old);
            const float local=1.f/(1.f+7.4f*(home-arc)*(home-arc));
            // A few folds share the same current, each with a different
            // depth. Neither an elapsed-time oscillator nor an outline.
            const float bow=1.f-home*home;
            const float reach=.46f*trace+.54f*arc+.72f*home*(spine-wake);
            const float offset=.102f*spine+.040f*lean;
            const float swing=.085f*arch+.055f*(spine-wake);
            const float gather=body*(.84f+.113f*heart+.04f*recall);
            const float vein=sin(3.65f*home+1.63f*mist+1.02f*reach+.97f*ca+.64f*colour);
            const float fan=cos(2.14f*home+.58f*bank+1.18f*arch-.77f*cb-.81f*colour);
            const float plume=.052f+.009f*v.drift+.022f*lean;
            const float shoal=.57f*strand+.43f*home;
            const float kx=(.295f+.056f*arch-.037f*lean)*shoal+.068f*fan*mist+.049f*vein+.019f*bank-.053f*colour*bow+.043f*arc;
            const float ky=.063f*mist+(.09f*v.tilt+offset)*home+plume*vein+(.073f+.053f*arch)*fan
                      +swing*(bow-.6f)+.071f*reach+.028f*(ca-cb)*bow+.046f*local*lean;
            wx+=gather*(kx-wx);
            wy+=gather*(ky-wy);
            const float ray=home-clamp(1.07f*axis+.47f*lean,-.89f,.89f);
            const float tail=home-clamp(.92f*trace+.46f*arch,-.82f,.82f);
            const float glint=1.f/(1.f+30.f*ray*ray);
            const float returnLight=1.f/(1.f+19.f*tail*tail);
            // The leading fold and its slower echo overlap for a moment, then
            // fall away independently. A return changes only their balance.
            thread+=body*(-.74f+(2.21f+1.60f*heart)*glint+(.74f+.18f*recall+.52f*heart)*returnLight+.16f*heart+.16f*local);
        }else if(role==0){
            const float d2=(.76f*a*a+.55f*b*b);
            const float ridge=d2-(.18f+.76f*spread);
            thread= .54f+1.17f/(1.f+13.f*ridge*ridge);
        }
        const float d=v.z+.78f*b+.51f*a;
        x+=share*((v.x+wx)*(d+1.65f)-x);
        y+=share*((v.y+wy)*(d+1.65f)-y);
        z+=share*(-d-z);
        return thread;
    }
};


/* Round 30's geometry and Iridescence equations. Indices address the original
   128x128 cover in slot order. The listener origin remains local to the stage.
   Coordinates are in metres and the caller supplies the interpolated XYZ samples. */
namespace TideCore {
using Quad = float __attribute__((vector_size(16)));

// One aligned vector per voxel keeps the four simultaneous trilinear queries
// on the same cache line. Hold this scratch area only once per rendering thread.
struct Tint {
    static constexpr int size=26, plane=size*size, cells=plane*size;
    static constexpr float contribution[4]={1.f,-.42f,-.92f,.59f};
    static constexpr float bloom[4]={-.78f,.43f,-.79f,1.f};
    Quad *fieldData;
    float fullGate,blend,wave,swell,ember,floatAway,stress,dx,dy,dz,centre,color;
    float ratio=.5f,warm=0.f,violet=0.f,red=0.f,green=0.f,blue=0.f;

    template<bool add>
    inline void sample(float x,float y,float z,unsigned role,float strength) {
        const float u=clamp(12.5f+.413f*x,.01f,24.99f);
        const float v=clamp(12.5f+.413f*y,.01f,24.99f);
        const float w=clamp(14.5f+.37f*z,.01f,24.99f);
        const int i=int(u),j=int(v),k=int(w);
        const float a=u-i,b=v-j,c=w-k;
        Quad *p=fieldData+k*plane+j*size+i;
        const Quad source={1.f,float(role==0),contribution[role],bloom[role]};
        Quad total={};
        #pragma clang loop unroll(full)
        for(int t=0;t<4;++t){
            Quad *q=p+(t>>1)*plane+(t&1)*size;
            const float f=(t>=2?c:1.f-c)*((t&1)?b:1.f-b);
            const float l=f*(1.f-a), h=f*a;
            if constexpr (add) {
                q[0]+=source*(l*strength);
                q[1]+=source*(h*strength);
            } else {
                total+=q[0]*l+q[1]*h;
            }
        }
        if constexpr (!add) {
            ratio=(total[1]+.18f)/(total[0]+.34f);
            const float inv=1.f/(total[0]+.68f);
            warm=total[2]*inv;
            violet=total[3]*inv;
        }
    }
    void begin(const Frame& s, float full) {
        const auto& a=s.undertow;
        fullGate=full;
        blend=.47f+.19f*a.rise+.165f*a.arc;
        wave=a.rise;
        swell=a.sea;
        ember=a.coil;
        floatAway=a.drift;
        stress=a.phase*.37f;
        const auto w=a.wind;
        dx=cos(w*.36f)*.33f;
        dy=sin(w*.36f)*.37f;
        dz=.084f+.063f*cos(w*.45f);
        centre=.16f*cos(w*.61f)+.11f*s.music.intensity;
        color=.18f*sin(w*.48f)+.24f*a.arc;

        if(full<=.0001f)return;
        alignas(64) static thread_local Quad grid[cells];
        fieldData=grid;
        memset(grid,0,sizeof(grid));
        for(int j=0;j<16384;j+=4){
            const float *p=s.xyz+4*j;
            const auto code=unsigned(int(p[3]));
            sample<true>(p[0],p[1],-p[2],(code&15)>>2,.62f+.026f*((code>>8)&15));
        }
    }
    inline void read(float x,float y,float z,int role,float energy,float variation){
        if(fullGate<=.0001f){ratio=.5f;red=1.f;green=.56f;blue=.21f;return;}
        sample<false>(x,y,z,role,0.f);
        const auto pos=x*dx+y*dy+z*dz;
        const auto wind=sin(pos+.87f*sin(.61f*y-.48f*x+.17f*z));
        const auto cross=sin(.69f*x-.64f*y+.49f*z+2.08f*wind);
        const auto field=.46f+.33f*wave;
        const auto h=warm*(1.0f-field)+field*(1.07f*wind+centre+.265f*wave)+.21f*wave*ratio*(1.0f-ratio)*4.0f;
        const auto v=violet*(1.0f-field)+field*(1.08f*cross+color);
        const auto u=clamp(((1.0f-blend)*contribution[role]+blend*h+.19f*variation),-1.0f,1.0f);
        const auto a=clamp(((1.0f-blend)*bloom[role]+blend*v-.13f*variation),-1.0f,1.0f);
        const auto gold=easeBloom((u-.08f)*1.83f)*easeBloom((.39f-a)*1.37f);
        const auto rose=easeBloom((u+.19f)*1.84f)*easeBloom((a+.44f)*1.08f);
        const auto sea=easeBloom((-a+.13f)*1.78f)*easeBloom((.26f-u)*1.5f);
        const auto sky=easeBloom((-u+.13f)*1.63f);
        const auto glow=.050f*energy;
        red=clamp((.24f-.206f*sky+.94f*gold+.854f*rose-.174f*sea+glow),.045f,1.0f);
        green=clamp((.146f+.256f*gold+.661f*sea+.060f*sky-.064f*rose+.15f*gold*rose+glow),.046f,1.0f);
        blue=clamp((.84f-.804f*gold-.44f*rose+.20f*sky+glow),.09f,1.0f);

        // Glints exchange colour with their neighbours along a common
        // wavefront. Preserve unlit pockets and the magenta edge of the cloud.
        const auto cyan=swell*easeBloom(.51f-.45f*u-.37f*a+.24f*wind+.13f*energy);
        const auto pearl=floatAway*easeBloom(.58f-.24f*u+.21f*cross);
        const auto coral=ember*easeBloom(.82f+.21f*wind+.09f*cross);
        const auto light=.5f+.5f*sin(pos*1.46f+stress+.5f*cross);
        red=red*(1.0f-.96f*cyan);
        green+=cyan*(.84f+.14f*light-green);
        blue+=cyan*(1.0f-blue);
        red+=coral*(.98f-red);
        green+=coral*(.071f+.235f*light-green);
        blue+=coral*(.31f-.19f*light-blue);
        red+=pearl*(.12f+.28f*light-red);
        green+=pearl*(.35f+.53f*light-green);
        blue+=pearl*(1.0f-blue);
    }
};
} // namespace TideCore

// Artist weights depend only on permanent particle IDs. Keep immutable
// tables shared by all four render lanes, never cache pose or music.
struct DustMask {
    struct Sample { float main,near; };
    Sample alpha[N+FINE];
    unsigned char peripheral[N],omit[N];
    DustMask(){
        for(int i=0;i<N+FINE;i++){
            // Fine slots are assigned only to non-peripheral Reach donors.
            const bool side=i<N && Orbit::hash(i+191)<.196f;
            const auto key=Orbit::hash(unsigned((i<N?i:i-N)+36397)+(i<N?0u:5347u));
            alpha[i]={easeBloom(((side?.46f:.51f)+.042f-key)*12.f),
                      easeBloom((.18f+.042f-key)*12.f)};
            if(i>=N)continue;
            peripheral[i]=side;
            omit[i]=(i&3)!=2 && i%37!=5 && !Reach::map().fine[i] && key>.553f;
        }
    }
    static const DustMask& get(){static const DustMask data{};return data;}
};
inline void buildCore(Frame& s, Output& out, int from=0, int until=16384) {
    if (from<0 || until>16384 || from>=until) return;
    constexpr int n=16384;
    const Voices voices(s);
    const auto& tide=s.undertow;
    const auto& wave=s.wave;
    const float full=easeBloom((s.ramp-.66f)*2.95f);
    TideCore::Tint dye;
    auto& ink=*s.pigment;
    dye.begin(ink,full);
    const auto opening=full*wave.open;
    const auto coming=full*wave.cross;
    const auto spanLife=wave.falling;
    const auto afloat=full*easeBloom(wave.memory*.54f);
    const auto liftPhase=cos(1.56f*spanLife);
    const auto fallPhase=sin(1.56f*spanLife);
    const auto ocean=full*tide.sea;
    const auto vortex=full*tide.coil;
    const auto drift=full*tide.drift;
    const auto hush=full*tide.hush*(1.0f-.64f*vortex-.92f*drift);
    const auto sway=sin(tide.phase*.50f);
    const auto turn=cos(tide.phase*.46f);
    const auto flow=sin(tide.wind*.52f);
    const auto flight=full*tide.rise;
    const auto liftOff=full*tide.sweep;
    const auto shine=tide.arc*full;
    const auto w=tide.wind;
    const auto sx=cos(w*.71f);
    const auto sy=sin(w*.71f);
    const auto g0=sin(tide.phase*.44f);
    const auto fr=tide.front;
    const auto flare=full*easeBloom(fr*4.8f)*easeBloom((2.4f-fr)*1.17f);
    const float ox=s.source[0],oy=s.source[1],oz=s.source[2];
    const auto kernel=s.kernel;
    const auto ramp=s.ramp;
    const auto film=kernel>0.0f && ramp<1.0f ? s.bloom : nullptr;
    const auto& music=s.music;
    const auto cs=cos(music.phase);const auto sn=sin(music.phase);
    const auto mass=music.intensity;
    const auto hit=music.drums;
    const auto breath=music.breath;
    const auto reach=(film==nullptr)?0.0f : .64f*film->pressure+.36f*music.openness;
    const auto swell=.92f+.24f*mass+.123f*hit;
    const auto keys=.33f+.67f*music.rhodes;
    const auto peal=.21f*music.bell+.14f*music.lead;
    const auto p=s.xyz;
    // Use only the current shape. The closer the music brings the mass,
    // the less intervention. No camera motion or gaze tracking.
    auto ax=0.0f;auto ay=0.0f;auto az=0.0f;auto second=0.0f;auto num=0.0f;
    for(int k=0;k<n;k+=43){
        const auto j=4*k;
        const auto px=p[j];const auto py=p[j+1];
        ax+=px;ay+=py;az+=p[j+2];
        second+=px*px+py*py;
        num+=1.0f;
    }
    ax/=num;ay/=num;az/=num;
    const auto spread=sqrt(max(.01f,second/num-ax*ax-ay*ay));
    const auto thin=full*easeBloom((.49f-spread/max(1.1f,az))*3.4f);
    const auto anchor=thin*(1.0f-.83f*ocean)*(1.0f-.71f*vortex);
    // A parcel keeps its frequency family for its entire lifetime.
    const float groups[4]={sx,sy,-sx,-sy};
    const auto* act=s.interaction;
    const auto* hueEntry=s.entry;
    out.fineGate=easeBloom((ramp-.72f)*3.58f);
    out.flow=breath;

    const auto& masks=DustMask::get();
    for(int i=from;i<until;++i){
        if(act && act->enabled && act->near.draw(i,out.v+3*i,act->seat,hueEntry,s.drift,out.v+BASE_TOTAL))continue;
        // Reject fully transparent non-halo samples before shading. This is
        // the same stable per-ID falloff as the last pass. Keep all album
        // samples, centre estimators, auxiliary filaments and halo donors.
        if(ramp>=1.f && masks.omit[i]){
            memset(out.v+3*i,0,3*sizeof(Vertex));
            continue;
        }
        const auto a=i*4;
        auto x=p[a];
        auto h=p[a+1];
        auto z=-p[a+2];
        const auto colour=int(p[a+3]);
        auto hue=colour & 15;
        auto energy=(colour >> 8) & 15;
        const auto parcel=Orbit::hash(i+191);
        const bool sideParticle=parcel<.196f && s.orbit!=nullptr;
        if(sideParticle&&ramp>=.80f){
            const Orbit& o=*s.orbit;
            float a=Orbit::hash(i+619),b=Orbit::hash(i+19123),c=Orbit::hash(i+7141),d=Orbit::hash(i+101017),f=Orbit::hash(i+9588);
            int k=parcel<.098f?(d>.5f?1:0):(d>.5f?2:3);
            float u=.01f+.99f*(.328f*a+.672f*a*a*a*a*a);
            float taper=sin(u*9.3f+(k>>1)+.4f*o.travel);
            float q=(b-.5f)*(.18f+2.64f*c*c)+.33f*taper+.07f*sin(42.f*u+.24f*o.travel+(k>>1))+(f-.5f)*.21f;
            auto l=o.sample(k,u,q);
            float rad=.96f+.07f*c+.048f*taper;
            float mask=easeBloom((ramp-.80f)*5.3f)*l.mask;
            float light=min(5.6f,(.69f+3.37f*f*f)*(.75f+2.8f*l.wave)*(.47f+.53f*cosf(q*1.84f)))*mask*l.cr;
            float size=(.00215f+.00238f*c*c+.00025f*f)*kernel;
            float blue=.81f+.19f*c,red=.59f+.31f*f;
            // Preserve the native atlas, palette and halo ordering.
            float radius=sqrt(l.x*l.x+l.y*l.y+l.z*l.z)*rad*size;
            // The main cloud's audio atlas and halo gain must not leak into
            // the ambient folds. This Output belongs to one rendering slice.
            hue=4+int(12*Orbit::hash(i+277));
            energy=7+int(8*Orbit::hash(i+859));
            const float saved=out.glow;out.glow=1.08f;
            float white=1.f;
            if(hueEntry)hueEntry->blend(i,red,blue,white,.52f);
            // The four distant folds are the visible targets behind the listener.
            // Use exactly the same seated model space as the central cloud.
            float sx=l.x*rad,sy=l.y*rad,sz=l.z*rad;
            const float gain=act && act->shaping?act->sculpt(i,sx,sy,sz):1.f;
            emit(out,i,sx,sy,sz,radius,(52.5f+(hue&3))*.015625f,1.f-(energy+.5f)*.0625f,
                red*light*gain,blue*light*gain,white*light*gain,hue,energy,min(1.05f,.33f*light),1.f,red,blue,white);
            out.glow=saved;
            continue;
        }
        const auto baseRadius=.00502f+.000190f*energy;
        auto aperture=baseRadius;
        float transfer=0.f,exposure=0.f,haloGain=1.f;
        if(film!=nullptr){
            const auto w=film->path;
            const auto f=film->source;
            const auto k=i*12;
            const auto j=i*3;
            const auto lag=w[k];
            const auto q=clamp(((ramp-lag)/(1.0f-lag)),0.0f,1.0f);
            // Two overlapping sweeps plus a moving destination. At q=1
            // this is identically the current simulation XYZ and radius.
            const auto flow=film->current;
            const auto lift=easeBloom(q*(2.05f+.45f*reach));
            const auto fold=easeBloom((q-.205f+w[k+10])*(1.86f+.30f*reach));
            const auto land=easeBloom((q-.505f+w[k+10])*2.16f);
            const auto start=(1.0f-lift)*(1.0f-fold)*(1.0f-land);
            const auto curl=lift*(1.0f-fold)*(1.0f-land);
            const auto side=fold*(1.0f-land);
            const auto wave=flow[k+4]*cs+flow[k+5]*sn;
            const auto strand=flow[k+9];
            const auto light=flow[k+10];
            // The keys sweep the reflected surface, the vocal stem
            // pulls the bright filaments independently from the water.
            const auto ribbonX=.006f+flow[k+2]*(.91f+.40f*mass)+.08f*wave*keys;
            const auto ribbonY=flow[k+3]*(.43f+.48f*keys)+.124f*breath*(light*2.0f+strand)+.053f*wave;
            const auto flareX=flow[k+6]*(swell+peal)+.105f*music.lead*flow[k+8];
            const auto flareY=flow[k+7]*(swell*.87f+peal)+.159f*music.bell*strand+.087f*breath;
            const auto startX=ribbonX+(flareX-ribbonX)*reach;
            const auto startY=ribbonY+(flareY-ribbonY)*reach;
            const auto startZ=-1.67f+reach*.19f+flow[k+8]*(.16f+reach*.09f)+hit*.036f;
            const auto wing=.79f+.26f*reach+.16f*mass;
            const float filament=.5f+.5f*flow[k+9];
            const float thread=(.24f+.76f*filament)*(.84f+.16f*wave);
            const float sideY=w[k+8]*(.49f+.48f*reach)+.126f*breath*strand+wave*.075f*keys;
            const auto sideZ=w[k+9]+(.16f*mass+.11f*reach)*flow[k+8]-.24f*(1.0f-reach)-.20f;
            const float inner=thread*(1.f-easeBloom(flow[k+11]*1.54f))*.70f;
            // A portion of the same fluid continues flowing through the centre.
            x=f[j]*start+startX*curl+((w[k+7]*wing+music.lead*strand*.090f)*(1.f-inner)+inner*startX)*side+x*land;
            h=f[j+1]*start+startY*curl+(sideY*(1.f-inner)+inner*startY)*side+h*land;
            z=f[j+2]*start+startZ*curl+sideZ*side+z*land;
            const auto flash=.9f+music.impulse*(.09f+.14f*reach)+light*peal*.4f;
            const auto radiance=w[k+1]*(.96f+lift*.12f);
            const auto rising=easeBloom((ramp-lag+.055f)*11.2f);
            const auto opacity=film->returning?max(rising,easeBloom((lag-ramp+.024f)*18.f)*easeBloom((ramp-.028f)*32.f)):rising;
            aperture=radiance*opacity*(w[k+2]+(1.0f-w[k+2])*lift)*(1.0f-land)+baseRadius*land;
            // The same neutral sprite is used throughout. No atlas jump:
            // RGB moves from sampled album colours to the moving live dye.
            transfer=1.f-easeBloom((q-w[k+3])*3.33f);
            static constexpr float inverse[16]={4.366812f,4.198526f,3.887821f,3.528385f,3.167351f,2.828968f,2.523592f,2.253737f,2.017921f,1.812915f,1.634953f,1.480333f,1.345683f,1.228052f,1.124913f,1.034126f};
            exposure=inverse[energy]*w[k+11]*(.83f+.46f*lift+.22f*thread)*flash;
            haloGain=1.f+transfer*((.61f+.60f*thread)*opacity*w[k+2]-1.f);
        }
        // A small moving window of light protects the solo within the receding mass.
        const auto role=(hue >> 2) & 3;
        const float group=groups[role];
        const auto edge= x*sx+h*sy+z*.36f+2.2f+1.2f*group;
        const auto gleam= max(0.0f,1.0f-abs(edge+1.8f*g0)*1.57f);
        const auto leadLight=gleam*gleam*((role==0)? .36f : 1.0f);
        const auto hash=((i*1103515245u+12345u) >> 16 & 65535)*.000015259f;
        const auto individual=easeBloom((hash-.92f)*12.5f);
        const auto solo=(role==0?max(0.0f,-sy):role==1?max(0.0f,sx):role==2?max(0.0f,sy):max(0.0f,-sx));
        const auto soloBand=solo*solo*solo*solo*((role==0)? .45f : 1.0f);
        const auto closeUp=max(.93f*soloBand+leadLight*(1.0f-soloBand),individual*.68f);
        const auto still=hush*(1.0f-closeUp);
        const auto breadth=1.0f+full*(.073f+.19f*tide.rise+.14f*tide.after)+.097f*liftOff*group;
        const auto retreat=still*(.51f+.40f*hash)+hush*.12f;
        x=x*breadth+retreat*.12f*sx;
        h=h*breadth+retreat*.12f*sy;
        z=z-retreat;
        // Advect in stage space, before computing distance and billboards.
        // Small and large eddies share the same current at different depths.
        if(vortex>.001f){
            const auto depth=z+8.3f;
            const auto radius=x*x+h*h;
            const auto rim=(hash-.5f);
            const auto foil=sin(.76f*h+.34f*x+.84f*depth+.73f*turn);
            const auto angle=vortex*(1.84f+.57f*sway+.51f*depth-2.73f/(1.0f+.28f*radius)+.31f*foil+.16f*rim);
            const auto ca=cos(angle);const auto sa=sin(angle);
            const auto a0=ca*x-sa*h;
            const auto a1=sa*x+ca*h;
            x=a0*(1.0f+vortex*(.85f+.11f*turn+.10f*hit+.15f*foil));
            h=a1*(1.0f-.068f*vortex)+vortex*(.19f*a0+.24f*depth+.21f*rim+.34f*foil);
            z+=vortex*(1.29f+.89f*a1+.53f*foil-.28f*a0);
        }
        if(drift>.001f){
            // Stable parcel buoyancy, independent of the frame rate. A
            // receding bass lets suspended particles fan out, then climb.
            const auto seed=((i*1664525u+1013904223u) >> 9 & 65535)*.000015259f;
            const auto layer=(hash-.5f)*(seed-.5f)*4.0f;
            const auto vapor=easeBloom((seed-.23f)*2.67f);
            const auto haze=drift*(.22f+.56f*vapor);
            const auto lift=haze*(.56f+.44f*hash);
            const auto curl=sin(1.12f*x+.61f*z+flow+2.34f*layer);
            const auto ribbon=sin(.65f*z+.88f*h+1.25f*turn);
            x+=haze*(.87f*x+1.71f*layer+.81f*ribbon+.61f*curl);
            h+=lift*(2.68f+.93f*h+2.11f*layer+.65f*curl+.22f*x);
            const auto flank=(x*1.2f+layer*.61f+.58f*curl);
            const auto wing=flank/sqrt(.21f+flank*flank);
            const auto breathe=sin(.93f*flow+.61f*z+.92f*tide.phase+.29f*x);
            x+=drift*(.36f*x+wing*(.81f+lift*1.61f)+layer*.66f+1.07f*breathe);
            h+=drift*(.56f*abs(x)-1.18f+.60f*layer+.83f*breathe);
            h+=drift*(.24f*curl+.29f*hash);
            z+=lift*(-1.43f+1.1f*layer+.40f*ribbon)+drift*(abs(x)*.74f-1.84f);
        }
        // A fold of the same cloud reaches the near plane while its
        // opposite flank remains distant. Keep a common moving centre.
        const auto span=anchor*easeBloom((-z-1.5f)*.252f);
        if(span>.0001f){
            const auto rx=x-ax;const auto ry=h-ay;
            const auto side=(rx*sy-ry*sx);
            const auto root=sin(.72f*side+.49f*(z+az)+.5f*turn);
            const auto knuckle=easeBloom((root-.18f)*1.25f);
            const auto fwd=span*(.102f+.229f*knuckle+.045f*group);
            x+=span*(rx*(.57f+.19f*drift)+ry*.18f*turn+.33f*sx*root);
            h+=span*(ry*(.52f+.24f*drift)+.29f*sy*root-.19f*flow*rx);
            z+=(-z-1.32f)*fwd;
        }
        if(full>.0001f){
            const auto mid=h-.51f*x+.38f*flow;
            const auto side=mid/sqrt(.18f+mid*mid);
            const auto speed=(.35f+.64f*group+.32f*hash);
            const auto crest=ocean*(1.43f+.72f*speed+.35f*hit)/(1.0f+mid*mid*.22f);
            h+=side*crest;
            x-=side*crest*.39f;
            z+=crest*(.74f*speed-.62f+side*.56f);
            const auto carve=vortex*1.93f/(.55f+x*x+.78f*h*h);
            h+=carve*h;
            x+=carve*x;
            z-=carve*.51f;
        }
        if(opening>.0001f){
            const auto radius=sqrt(x*x+h*h+.036f);
            const auto amount=opening*(3.33f+.83f*group+.41f*hash)/(radius+.19f);
            x+=amount*x;h+=amount*h;
            z-=opening*(1.23f-.43f*group);
        }
        if(coming>.0001f){
            const auto flow=(.31f+.69f*group)*coming;
            const auto roll=flow*(.41f+.23f*turn);
            const auto old=x;
            x+=roll*h;
            h-=roll*old;
            z+=flow*(1.43f+1.21f*group+.39f*hash);
        }
        if(afloat>0.0f){
            // Outflow from the torn cloud drifts across and beyond the
            // listener instead of parking when the envelope saturates.
            const auto matter=afloat*(.32f+.68f*hash);
            const auto lean=hash-.5f;
            const auto dx=x;const auto dy=h;
            const auto outward=matter*(.72f+.28f*group);
            const auto tip=sin(spanLife*1.78f+1.23f*lean+.42f*dx);
            const auto curl=cos(1.2f*spanLife+.64f*dy-.39f*dx);
            x+=outward*(.53f*tip+.44f*fallPhase*dy+1.1f*lean*spanLife+1.21f*liftPhase);
            h+=outward*(1.26f*tip+.26f*dx*liftPhase+.78f*curl-.53f*lean);
            z+=outward*(1.76f*curl+.65f*dx+.46f*spanLife);
        }
        const float membership=full*Voices::identity(i,role);
        const float threadGain=membership>0.f?voices.project(role,p+a,membership,i,x,h,z):1.f;
        s.follow->approach(i,x,h,z);
        const auto dx0=x-ox;const auto dy0=h-oy;const auto dz0=z-oz;
        const auto waveDistance=(flare>0.0f)?sqrt(dx0*dx0+dy0*dy0+dz0*dz0) : 0.0f;
        const auto behind=fr*(5.4f+1.2f*shine)-waveDistance;
        const auto waveFront=flare*easeBloom(1.0f-abs(behind)*.49f);
        const auto wakeShadow=flare*easeBloom((behind-1.5f)*.54f);
        const auto surge=waveFront*((role==0)? .38f : .6f)-wakeShadow*.22f;
        const auto ember=hush*(.159f+.064f*closeUp+.06f*gleam+.043f*soloBand);
        const auto quietGold=(role==0)?full*tide.hush*(1.0f-.64f*individual-.23f*leadLight) : 0.0f;
        const auto ebb=(1.0f-.61f*quietGold)*(1.0f+span*((role==0)? .005f : .18f));
        // A moving pool of light clings to the inside of a turn;
        // under sustained treble a separate glint climbs on the current.
        const auto bend=(x*turn+h*sway)*.72f+z*.29f+2.13f;
        const auto rimGlow=vortex>.002f ? vortex/(1.0f+bend*bend*1.68f) : 0.0f;
        const auto crestY=h-.62f*x-.53f*turn+.47f*flow+.20f*(z+7.0f);
        const auto crest=drift>.002f ? drift/(1.0f+crestY*crestY*1.45f) : 0.0f;
        const auto glimmer=(role==0)?1.0f-.22f*drift-.08f*vortex :
            1.0f+.01f*drift+.08f*vortex+.054f*ocean+.22f*crest+(.24f+.19f*hit)*rimGlow;
        // In dense moments reserve a little negative space directly behind
        // the moving gesture. This affects radiance only, never the flow.
        const float shadeUnder=voices.line[1].lightAt(x,h,z);
        const float eclipse=voices.body>0.f&&full>0.f?min(1.f,.28f+.81f*shadeUnder)*voices.body*full*(1.f-membership):0.f;
        const auto visibility=(sideParticle?1.f-easeBloom((ramp-.71f)/.09f):1.f)*(1.0f-.10f*full)*ebb*glimmer*(ember+(1.0f+surge)*((1.0f-.704f*still)*(1.0f-.02f*full+.043f*flight)+.28f*hush*soloBand+.22f*full*leadLight+.15f*shine*individual));
        const auto fresh=full>0.0f && hue<16;
        if(fresh)dye.read(ink.xyz[a],ink.xyz[a+1],-ink.xyz[a+2],role,energy/15.0f,hash-.5f);
        const auto light=(fresh)?full : 0.0f;
        // Reflect the amber cloud at a meeting point. As its local fraction
        // falls, its outer flecks pick up the adjacent cloud's hue in return.
        const auto fraction=dye.ratio;
        const auto exchange=flight*easeBloom((.88f-fraction)*1.70f);
        const auto warmth=!fresh ? 0.0f : role==0 ?
            clamp((.825f-.061f*flight+.22f*(hash-.5f)-.42f*exchange),.18f,.91f)
            : .36f*flight*easeBloom(fraction*2.05f);
        const auto heat=warmth*(1.0f-.21f*ocean-.76f*drift)*(1.0f-.29f*hush);
        const auto warm=easeBloom(vortex*1.29f);
        const auto icy=easeBloom(drift*1.23f);
        const auto sea=easeBloom(ocean*1.23f);
        const auto shineEdge=easeBloom(.42f+.33f*group+.12f*x+.14f*h+.24f*gleam);
        auto cr=1.0f+light*((dye.red-1.0f)*(1.0f-heat));
        auto cg=1.0f+light*(dye.green*(1.0f-heat)+heat*.332f-1.0f);
        auto cb=1.0f+light*(dye.blue*(1.0f-heat)+heat*.040f-1.0f);
        cr+=sea*(.016f+.18f*shineEdge-cr);
        cg+=sea*(.43f+.51f*shineEdge-cg);
        cb+=sea*(.96f-.31f*shineEdge-cb);
        cr+=warm*(1.0f-cr);cg+=warm*(.08f+.53f*shineEdge-cg);cb+=warm*(.008f+.065f*shineEdge-cb);
        cr+=icy*(.20f+.70f*shineEdge-cr);cg+=icy*(.24f+.61f*shineEdge-cg);cb+=icy*(.99f-cb);
        const auto& voice=voices.line[min(2,role)];
        const auto porcelain=(1.f-.58f*membership*min(1.f,voice.power))*(.077f+.032f*(hue & 3)+.055f*energy/15.0f)*(1.0f-.78f*ocean-.49f*vortex-.29f*drift);
        // Light a moving subset of grains on the higher attack, without
        // changing their diameters. Preserve the unbroken mass between hits.

        float soloGain=membership*voice.power;
        if(role==0)soloGain+=membership*(1.56f*voices.bloom+.27f*music.lowResidue)*threadGain;
        if(role==1)soloGain=threadGain*(1.17f*soloGain+membership*(.086f*voices.body+.049f*voices.recall));
        // Soft shoulder for the bright core. Keep individual grains visible.
        if(role==1){
            // Reveal the faint grains between moving caustics, not the hot tips.
            // As notes release, opening a small middle register is safer than
            // lifting every bright point. Both factors go to zero at rest.
            const float letter=.16f+.14f*easeBloom(1.f-voice.power*2.75f);
            const float silk=letter*membership*voices.body*easeBloom(voice.power*8.1f);
            soloGain=soloGain/(1.f+.177f*soloGain)+silk/(1.f+soloGain*soloGain*2.9f);
        }
        const float scintilla=full*music.tickLight*individual*(.12f+.23f*leadLight);
        // The same fine points stay in sight between notes. Their brightness
        // and chroma carry the accent without making the sprites larger.
        const float tintGain=min(.96f,(role==1?.394f:.13f)*membership+(role==1?.88f:.60f)*soloGain);
        cr+=tintGain*(voice.r-cr);cg+=tintGain*(voice.g-cg);cb+=tintGain*(voice.b-cb);
        const float inside=(role==1?membership:0.f)*voices.body;
        float cloudPass=1.f-(.981f+.018f*inside)*s.filmWeight-.936f*s.ridgeWeight;
        if(inside>0.f&&s.ridgeWeight>.0001f) {
            // The same moving notes illuminate the gorge. Preserve each
            // grain's original coordinates through every blend and return.
            const float depth=max(1.f,-z);
            const float ds=x-(voices.focusX+.026f*s.sky.torque)*depth;
            const float dh=h-voices.focusY*depth;
            const float rim=depth*depth;
            const float pool=rim/(rim+86.f*ds*ds+37.f*dh*dh);
            const float shoulder=threadGain*threadGain;
            const float shine=s.ridgeWeight*inside*(.36f+.74f*min(1.f,shoulder));
            // Dim only the bright, detached tips of the reflected dust.
            const float lift=easeBloom((h/depth-.072f)*3.35f);
            const float luminous=easeBloom(.81f*soloGain);
            const float exposureRoll=1.f-0.180f*lift*(.28f+.72f*luminous);
            cloudPass+=shine*(.052f+(.63f+.81f*voices.line[1].power)*pool)*exposureRoll;
            const float tint=shine*(.58f+.36f*pool);
            cr+=(1.19f-cr)*tint;
            cg+=(.74f-cg)*tint;
            cb+=(.48f-cb)*tint;
        }
        const float reply=act?act->sculpt(i,x,h,z)*(1.f-.18f*act->near.strength):1.f;
        const auto boost=reply*cloudPass*(1.f-.73f*eclipse)*(1.f+.94f*scintilla+soloGain*(1.42f+.51f*hash))*(1.0f-.26f*opening+.021f*coming+.49f*afloat*hash)*(1.0f+full*(hash*hash*.72f-.27f))*(1.0f+full*(.037f+.063f*hush+.077f*((role==0)?1.0f : 0.0f)));
        // At the atlas handoff match the old hue before the neighbourhood takes over.
        const auto carry=(fresh)?1.0f-light : 0.0f;
        float pr=boost*(porcelain+(1.0f-porcelain)*(cr-carry*(role==0?0.0f:role==1? .9f:role==2? .96f:.13f)));
        float pg=boost*(1.0f+.107f*ocean)*(porcelain+(1.0f-porcelain)*(cg-carry*(role==0? .64f:role==1? .79f:role==2? .19f:.88f)));
        float pb=boost*(porcelain+(1.0f-porcelain)*(cb-carry*(role==0? .87f:role==1?0.0f:role==2? .06f:.48f)));
        if(hueEntry){
            hueEntry->blend(i,pr,pg,pb);
            hueEntry->blend(i,cr,cg,cb);
        }
        const auto tile=48+(role==0?0:4)+(hue & 3);
        const auto u=(tile+.5f)*.015625f;
        const auto v=1.0f-(energy+.5f)*.0625f;
        const auto distance=sqrt(x*x+h*h+z*z);
        const auto buffer=(film==nullptr)?0.0f : (1.0f-easeBloom((ramp-.83f)*6.0f))*.24f;
        const auto near=clamp(((distance-.12f-buffer)*3.5f),0.0f,1.0f);
        const auto sizeCue=1.0f+full*(clamp(sqrt((6.3f/max(distance,.04f))),.58f,1.092f)-1.0f);
        const auto r=(1.0f+full*(.32f*hash-.20f))*aperture*distance*sizeCue*near*kernel*visibility*((role==0)?1.0f-full*(.105f-.076f*hash) : 1.0f);
        if(transfer>0.f){
            const float *rgb=film->path+i*12+4;
            auto tint=[&](float to,int k){return to+(rgb[k]*exposure-to)*transfer;};
            emit(out,i,x,h,z,r,u,v,tint(pr,0),tint(pg,1),tint(pb,2),hue,energy,visibility*haloGain*cloudPass,light,cr,cg,cb);
        }else emit(out,i,x,h,z,r,u,v,pr,pg,pb,hue,energy,visibility*cloudPass*(1.f-.54f*eclipse)*(1.f+(role==1?1.32f:.67f)*min(1.13f,soloGain)),light,cr,cg,cb,s.five ? .158f*s.five->blend : 0.f);
    }
}


inline void veilLayers(Frame& s, Vertex* dest, float gate, bool background,const Contrast& local) {
    constexpr int leaves=12, cols=40, rows=7, specks=STARS, dust=DUST;
    static_assert(specks==dust+32*leaves);
    const Voices voices(s);
    const auto& t=s.undertow;
    const auto& rip=s.wave;
    const float kick=s.music.kickLight,tick=s.music.tickLight,beatFlow=s.music.drums;
    const float trail=s.music.undertone,shimmer=s.music.fill;
    const auto seed=[](uint32_t i) {
        uint32_t k=i*1664525u+1013904223u;
        k=(k^(k>>16))*2246822507u;
        return float((k^(k>>13))&65535u)*(1.f/65535.f);
    };
    // Each four-vertex star is tangent to the viewing sphere. Radius scales
    // with depth, so nearby specks can't fill an eye with a glowing quad.
    const auto star=[&](int i,float x,float y,float z,float scale,float lum,
                        float red,float green,float blue) {
        const float h2=x*x+z*z, d=sqrt(h2+y*y);
        const float inv=1.f/sqrt(max(.00001f,h2));
        const float r=scale*d;
        const float tx=-z*inv, tz=x*inv;
        const float rx=tx*r, rz=tz*r;
        const float ux=-tz*y*scale, uy=scale*h2*inv, uz=tx*y*scale;
        const float u=seed(i+3757)>.93f?.0005f:.1255f;
        const float v=.8755f;
        const float above=y+1.65f;
        red*=lum;green*=lum;blue*=lum;
        put(dest[i*4  ],x-rx-ux,above-uy,z-rz-uz,u,v,red,green,blue);
        put(dest[i*4+1],x+rx-ux,above-uy,z+rz-uz,u+.124f,v,red,green,blue);
        put(dest[i*4+2],x-rx+ux,above+uy,z-rz+uz,u,v+.124f,red,green,blue);
        put(dest[i*4+3],x+rx+ux,above+uy,z+rz+uz,u+.124f,v+.124f,red,green,blue);
    };
    // World-locked seeds keep their identity on re-entry and after a seek.
    if(!background)for(int i=0;i<dust;++i) {
        const float e=seed(i), m=seed(i+3757), b=seed(i+2966), w=seed(i+832);
        // Concentrate a fraction of existing motes across the listener's
        // lower periphery. At rest they drift, never pulse to the track.
        if(s.orbit && i<144){
            float drift=s.orbit->travel;
            float side=(i&1)?1.f:-1.f;
            float distance=1.16f+2.32f*w;
            float pulse=0.f;
            float angle=side*(.24f+1.08f*b+.038f*sinf(drift+8.f*e));
            float slope=-.29f+.106f*sinf(4.3f*angle+drift)+.24f*(e-.5f);
            slope+=.008f*pulse;
            float bright=gate*(.095f+.22f*m*m+pulse*(.31f+.43f*e));
            star(i,distance*sinf(angle),distance*slope,-distance*cosf(angle),
                (.00134f+.0015f*m*m)*(1.f+.10f*pulse),bright,.62f+.26f*w,.83f+.1f*b,1.f);
            continue;
        }
        const float v=2.f*seed(i+7986)-1.f;
        const float d=3.7f*b*b+1.34f+18.1f*e*e, h=d*sqrt(max(0.f,1.f-v*v));
        const float theta=6.2831853f*e+t.wind*.043f;
        const float lens=clamp(sqrt(4.7f/d),.59f,1.33f);
        // A single direct contraction in the near field, travelling outward.
        const float wave=0.f;
        const float lum=.84f*gate*(.19f+m*m*.66f)*(.67f+.29f*w+.34f*t.arc+.054f*tick+.88f*wave);
        star(i,h*cos(theta),d*v*(1.f-.014f*wave),h*sin(theta),(.00171f+.00229f*m*m)*lens*(1.f+.10f*wave),lum,
             (.49f+.48f*m)*(1.f-.65f*t.sea)+.53f*t.coil,
             .61f+.23f*w+.18f*(t.drift+.36f*t.sea),.98f*(1.f-.83f*t.coil));
    }

    gate*=1.f-.954f*s.filmWeight-.866f*s.ridgeWeight;
    // Mostly transparent wings used to cover the near plane several times.
    // Trim their span, but keep the full UV range and all twelve R30 layers.
    // Three cached columns retain local facing and stretch without rereading
    // write-combined GPU buffers. All scratch storage is on the stack.
    struct VSample { float x,y,z,u,v,r,g,b; };
    VSample strip[3][rows];
    const float extent=s.inertia[3];
    const float fall=easeBloom((extent-.67f)*.43f);
    const float withdrawal=rip.falling;
    const float ghosts=easeBloom(rip.memory*.53f);
    const float lift=s.inertia[1];
    const float clock=s.inertia[4];
    float ax=0.0f;float ay=0.0f;
    float xx=0.0f;float yy=0.0f;float xy=0.0f;
    const float* p=s.xyz;
    if(!background)for(int i=0;i<16384;i+=64){
        int j=4*i; const float x=p[j];const float y=p[j+1];
        ax+=x;ay+=y;
        xx+=x*x;yy+=y*y;xy+=x*y;
    }
    ax/=256;ay/=256;
    const float varx=max(.04f,xx/256-ax*ax);const float vary=max(.04f,yy/256-ay*ay);
    const float shear=(xy/256-ax*ay)/(.3f+sqrt(varx*vary));
    const float flex=(varx-vary)/(.6f+varx+vary);
    const float centerX=.47f*ax;const float centerH=.36f*ay;
    const float soft=.45f+.55f*t.rise;
    const float mass=easeBloom((.68f*t.coil+.32f*s.inertia[2])*1.28f);
    const float cut=.36f*t.drift+.64f*lift;
    const float ocean=.34f*t.sea+.66f*s.inertia[0];
    const float omega=t.wind*.61f;
    const float travel=t.phase*.28f;
    const float mood=.5f+.5f*sin(.57f*omega);
    const float phi=.92f*rip.heat-.69f*rip.remnant-.55f*rip.air+.37f*withdrawal*ghosts+.37f*shear+.32f*sin(.75f*omega)+.43f*ocean-.14f*mass;
    const float cs=cos(phi);const float sn=sin(phi);
    for(int l=background?8:0;l<(background?leaves:8);++l){
        const float sign=(l%2==0)?1.0f:-1.0f;
        const int band=l/2;
        const float a=band*.34f;
        const float alpha=.85f*omega+.37f*l+.57f*extent*cut;
        const bool outer=l>=8;
        const int root=l*cols*rows+specks*4;
        const float offset=sin(alpha+cut*.37f*extent);
        const float dial=cos(1.405f*alpha);
        const float base=outer?.87f:(1.23f-.18f*band);
        for(int j=0;j<cols;++j){
            const float u=float(j)/(cols-1);
            const float x=u*2.0f-1.0f;
            const float baseAngle=sign*(.44f+1.57f*u+.57f*a)+.38f*omega;
            const float curl=sin(x*3.19f+offset+.16f*travel+band);
            const float bend=sin(2.72f*x-.47f*omega+.75f*a);
            const float neck=sin(x*5.13f-2.0f*a+alpha);
            const float crease=sin(8.2f*x+1.35f*neck+travel*.32f+.46f*l+.88f*cut*extent);
            const float rush=cos(x*3.77f+.62f*omega+.57f*a);
            const float down=cos(.47f*omega-.32f*l+1.6f*x);
            const float strength=easeBloom(1.0f-abs(1.65f*x+sign*.52f+.36f*sin(alpha)));
            const float shadow=.54f+.46f*easeBloom(.42f+.50f*neck+.20f*crease);
            const float twist=.65f*curl+.75f*offset+.87f*x+.50f*down+mass*sign*.86f+cut*1.14f*neck;
            const float sinTilt=sin(twist);const float cosTilt=cos(twist);
            const float fold=.76f+.68f*soft+.51f*strength;
            const float sway=.26f*curl+.22f*neck+.084f*crease+.15f*flex;
            const float rim=sign*(.21f+.34f*a+.34f*bend+sway+.055f*beatFlow);
            float px=6.8f*x+sign*(.35f+.52f*curl+.32f*neck);
            float py=1.35f*rim+.92f*rush-.42f*offset+.7f*shear*x;
            float pz=-6.25f+.73f*band+.89f*sign*neck+1.29f*curl+1.40f*sign*x;
            // Pressure torques the luminous cross-section and exposes its underside.
            const float theta=baseAngle+sign*(2.03f*x+1.63f*u*u-.11f*neck)+a+.12f*beatFlow+.72f*mass;
            const float half=sin(theta);const float side=cos(theta);
            const float r=1.32f+2.33f*u+.43f*a+.23f*bend+.23f*beatFlow+.18f*crease;
            px+=mass*(side*r*1.18f-px);
            py+=mass*(half*r*(.44f-.28f*sign)+.36f*side*sign+.27f*curl-py);
            pz+=mass*(-5.46f+half*r*1.17f-.91f*curl+.62f*side-pz);
            // A deep surge drives the two edges either side of the body.
            px+=ocean*(1.41f*x+sign*(.85f+.42f*neck)+1.85f*rim);
            py+=ocean*(2.84f*x-1.42f*rim-.43f*neck);
            pz+=ocean*(2.77f+2.62f*sign*x+.83f*curl);
            // As low pressure falls away light travels out along the thin crests.
            const float opening=.11f+.87f*u;
            const float sail=sin(2.32f*x+1.93f*extent+1.09f*a+.36f*sign);
            const float breeze=sin(extent*1.14f-2.79f*x-.63f*a+.83f*down);
            const float expansion=1.27f*fall+.77f*breeze;
            px+=cut*(sign*(.11f+3.83f*opening*opening+.27f*neck+.83f*sail+expansion)+.84f*curl-px);
            py+=cut*(-.87f+.67f*bend+.88f*breeze+.67f*offset+1.92f*opening+.33f*sign*curl+1.40f*fall+1.16f*sail-py);
            pz+=cut*(-5.28f+2.47f*u+1.29f*breeze+.67f*neck-2.38f*fall-pz);
            if(!outer){
                const float gap=.27f+.62f*offset+.59f*shear;
                const float radius=sqrt((px-gap)*(px-gap)+.061f);
                const float scale=1.0f/(1.0f+.23f*(px-gap)*(px-gap));
                const float arch=1.46f+.63f*beatFlow+.83f*strength+.38f*curl-.61f*flex;
                const float lurch=easeBloom(ocean*1.12f);
                py+=lurch*(sign*arch*(.65f+1.64f*scale)+.5f*bend+.4f*crease);
                px+=lurch*(.79f*curl+.32f*gap+sign*1.08f*down);
                pz+=lurch*(.71f*radius-1.22f+sign*.89f*down);
                const float shearOff=sin(2.31f*travel+.8f*bend+.63f*band+.43f*extent);
                const float flake=cut*(1.23f+.45f*opening);
                px+=flake*(.83f*shearOff+1.06f*sign*opening+.35f*band);
                py+=flake*(2.18f*opening-1.04f+.44f*shearOff);
                pz-=flake*(1.85f*band-.38f*curl);
            }
            if(outer){
                const float azimuth=sign*(.73f+2.73f*u+.43f*offset-.51f*rip.open+.88f*rip.cross);
                const float d=(l<10?4.78f:11.5f)*(1.0f+.23f*rush);
                px=d*sin(azimuth);pz=-d*cos(azimuth);
                py=d*(.37f*curl+.18f*neck-.27f*sign+.18f*bend+cut*.27f);
            }
            const float dim=outer?.64f:1.0f;
            const float surface=base*gate*dim*(1.0f-.46f*cut*fall)*(.52f+.44f*strength+.78f*soft+.22f*mass+.35f*cut);
            const float white=.61f*strength*shadow+.14f*easeBloom(.51f+.5f*rush);
            const float w=outer?2.79f:(2.02f+.38f*cos(alpha+x*2))*(1.0f-.26f*mass+.18f*cut);
            const float amber=easeBloom(.33f+.37f*sign+.16f*bend+.21f*offset+.13f*mood);
            const float blood=easeBloom(.61f-.28f*sign+.4f*curl);
            const float sky=easeBloom(.53f+.39f*rush+.27f*neck);
            const float ink=outer?.26f:1.0f;
            float red=.038f+.83f*amber*ink;
            float green=.18f+.52f*sky-.11f*amber;
            float blue=.98f-.46f*amber*ink;
            red+=ocean*(.008f-red);green+=ocean*(.24f+.75f*sky-green);blue+=ocean*(1.07f-.48f*sky-blue);
            red+=mass*(1.0f-red);green+=mass*(.036f+.41f*blood-green);blue+=mass*(.006f+.085f*sky-blue);
            const float outline=easeBloom(.51f+.31f*sign+.39f*crease+.35f*cos(1.21f*withdrawal+.37f*band));
            red+=cut*(.29f+.69f*outline-red);green+=cut*(.17f+.54f*sky+.11f*outline-green);blue+=cut*(1.0f-.24f*outline-blue);
            for(int k=0;k<rows;++k){
                const float v=float(k)/(rows-1);const float t0=v*2.0f-1.0f;
                const float t1=t0*w*(outer?.68f:.60f-.20f*ocean);
                const float ripple=t1*t1*(.64f*crease+.57f*bend-.37f*curl);
                const float lens=t1*(.82f+strength*.35f);
                const float lobe=t1*(1.02f+.73f*sinTilt+.63f*ocean+.44f*cut)+.53f*ripple;
                float xx=px+cosTilt*lens*(.31f*sign+.23f*curl)+half*mass*lobe*.43f;
                float yy=py+cosTilt*lobe+sinTilt*ripple-.27f*mass*side*t1;
                float zz=pz+sinTilt*lobe+(.43f*neck+.51f*sign)*lens;
                // Unequal tides. Opposing banks peel away into the near field
                // as simultaneous bands rise. Remnants cool in place.
                if(!outer){
                    const float curlup=easeBloom(1.1f*ocean);
                    const float rise=sin(.7f*clock+band*.73f+.52f*sign);
                    const float crest=sign*(1.69f+.71f*rise+.56f*neck+.32f*dial);
                    const float bow=sin(3.83f*x+.78f*rise+.72f*sign);
                    const float hole=easeBloom(1.08f-abs(x-.17f*shear)*1.51f);
                    const float windward=(sign>0.0f?1.0f:-.74f);
                    xx+=curlup*(x*7.61f+windward*.69f*curl+.62f*t1+.55f*bend-xx);
                    yy+=curlup*(crest*(1.0f+hole*.63f)+1.07f*x+.68f*curl+1.84f*t1+.53f*lobe-yy);
                    zz+=curlup*(-4.39f+4.7f*sign*x+1.68f*bow+1.23f*sign*rise+.69f*lobe-zz);
                    const float sail=sin(2.71f*x+extent*.69f+0.83f*band+.21f*sign);
                    const float arch=easeBloom(u*1.6f);
                    const float spread=sign*(.56f+.69f*band+2.84f*arch+fall*1.48f);
                    xx+=cut*(spread+.36f*curl+.77f*sail+.22f*lobe-xx);
                    yy+=cut*(6.18f*x+1.07f*sign*arch+.44f*offset+.69f*fall+1.18f*bend-.64f*t1-yy);
                    zz+=cut*(-4.69f-.82f*band+2.52f*sail+1.61f*x+1.79f*t1+.73f*lobe-zz);
                }
                if(!outer){
                    const float f=rip.open*4.61f/sqrt(.57f+xx*xx+yy*yy);
                    xx+=f*xx;yy+=f*yy;
                    const float slip=rip.cross*(.48f+.39f*strength);
                    const float burst=easeBloom((u+.36f*band-.41f)*1.36f);
                    const float dz=slip*(3.41f*burst+.72f*rush+1.21f*sign);
                    xx+=slip*(.88f*sign-.24f*xx+.42f*neck);
                    yy+=slip*(.63f*offset-.19f*yy+.46f*curl);
                    zz+=dz-1.66f*rip.remnant;
                    const float past=rip.heat*(1.0f-mass);
                    yy+=past*(1.09f*neck+1.34f*strength+.73f*sign);
                    zz+=past*side;
                    // A high-register release is a flux, not a destination.
                    // Delayed filaments cross successive depth bands and
                    // drift out through the aperture of the outgoing tide.
                    const float spin=withdrawal*(1.03f+.37f*sign+.14f*a);
                    const float slow=sin(spin+2.36f*u+.47f*sign);
                    const float coda=cos(spin+1.9f*strength+.93f*sign);
                    const float leave=ghosts*(.39f+.61f*strength);
                    xx+=leave*(1.27f*slow-2.36f*sign+1.41f*coda+.38f*yy);
                    yy+=leave*(1.46f*coda-1.15f*slow-.78f*yy+.57f*curl);
                    zz+=leave*(.96f*slow+1.53f*coda+1.18f*strength);
                }
                float X=xx*cs-yy*sn+centerX;float Y=yy*cs+xx*sn+centerH;
                if(!outer && s.handFlow)s.handFlow->roll(X,Y,zz,a,sign);
                const float d2=X*X+Y*Y+zz*zz;
                // Soft depth limit avoids clipping a sheet through the player.
                // Keep the original brightness guard from the unbounded position.
                if(!outer && zz>-3.25f) zz=-2.25f-1.f/(zz+4.25f);
                const float guard=easeBloom((d2-2.9f)*.118f)*easeBloom(u*6.6f)*easeBloom((1.0f-u)*6.6f)*easeBloom(v*5.0f)*easeBloom((1.0f-v)*5.0f);
                const float width=easeBloom(1.0f-abs(t0+.11f*crease)*1.32f);
                const float ray=cos(6.47f*x+sign*2.7f*t.wind-.29f*band+.96f*bend+.91f*t0);
                const float spark=easeBloom((ray-.75f)*4.0f);
                const float filament=easeBloom(1.0f-abs(t0+.12f*crease+.18f*neck)*3.4f);
                // Use apparent distance including the stable far layers. No camera kick.
                const float far=easeBloom((d2-20.f)*.039f);
                const float bassPool=(.16f+.84f*far)*(.84f+.26f*crease+.17f*sign*neck);
                const float treblePool=filament*(.12f+.88f*spark)*(.36f+.64f*far);
                const float lowPlace=voices.line[0].lightAt(X,Y,zz);
                const float highPlace=voices.line[2].lightAt(X,Y,zz);
                const float midPlace=voices.line[1].lightAt(X,Y,zz);
                const float lowStroke=voices.line[0].power*lowPlace;
                const float highStroke=voices.line[2].power*highPlace;
                const float midStroke=voices.line[1].power*midPlace;
                const float floorLight=bassPool*(.26f*kick+.15f*trail+2.09f*lowStroke);
                const float pointLight=treblePool*(.37f*tick+.13f*shimmer+1.82f*highStroke);
                const float sun=spark*filament*(.29f+.55f*floorLight+.71f*t.arc+.29f*mass)+.92f*pointLight;
                const float gleam=min(.96f,white*.35f*width+.64f*sun);
                const float trough=(Y-.55f*X+.51f*curl+.55f*sign*offset);
                const float spine=easeBloom((abs(trough)-.43f)*1.7f);
                const float tears=easeBloom(.56f+.44f*crease+.37f*dial+.31f*sin(17.0f*x+2.4f*crease+2.0f*t0));
                const float fracture=1.0f-.87f*cut*(1.0f-tears);
                const float occlude=1.0f-ocean*.90f*(1.0f-spine);
                const float depth=clamp(35.0f/(d2+7.0f),.48f,1.23f);
                const float scatter=(.53f+.37f*strength+.52f*sky+.16f*floorLight);
                const float contour=1.0f-.42f*rip.open-.26f*rip.remnant-.22f*rip.cross+.22f*ghosts;
                // Let the filaments under the singer go a little darker. Colour
                // contrast survives a pale foreground without lighting all fog.
                // Transmission at the singer comes from a wider, soft penumbra.
                // Keep the periphery open and only darken while a line is active.
                const float pitchShade=voices.shade(X,Y,zz);
                const float cradle=voices.body*(.52f*midPlace+.34f*pitchShade);
                // Preserve the wider volume. Only ease the bright creases
                // that cross the active melody in world space.
                const float crown=easeBloom(1.5f*width+.85f*sun-.37f);
                const float cover=min(1.f,1.58f*midPlace+.92f*pitchShade);
                const float mist=1.f-voices.body*(.34f+.36f*crown)*cover;
                const float localGlow=(.35f+.65f*width)*(.56f*lowStroke+.89f*highStroke+.125f*midStroke)-cradle;
                const float lum=mist*(1.f+localGlow)*(1.24f-.26f*voices.body)*scatter*surface*shadow*guard*depth*fracture*contour*(.62f+.38f*occlude)*(.32f+1.07f*width+.49f*floorLight+1.21f*sun)*(.75f+.46f*fold)*
                  (.89f+.38f*rush+.22f*sign*offset+.30f*mass+.19f*ocean+.35f*cut);
                const float advect=sin(.87f*clock+1.64f*x+.67f*band+cut*extent);
                const float sampleU=u+.48f*u*(1.0f-u)*advect;
                const float tu=l%3==1?1.0f-sampleU:sampleU;
                const float yv=v+.33f*v*(1.0f-v)*crease; const float tv=l%4<2?1.0f-yv:yv;

                s.follow->approach(N+(l*cols+j)*rows+k,X,Y,zz);
                strip[j%3][k]={X,Y,zz,.001f+.998f*tu,.002f+.496f*tv,
                              lum*(red+(1.f-red)*gleam),lum*(green+(1.f-green)*gleam),
                              lum*(blue+(1.f-blue)*gleam)};
            }
            if(j==0) continue;
            const int last=j==cols-1?j:j-1;
            for(int col=j-1;col<=last;++col) {
                const auto* cur=strip[col%3];
                const auto* left=strip[max(0,col-1)%3];
                const auto* right=strip[min(cols-1,col+1)%3];
                for(int k=0;k<rows;++k) {
                    const auto& n=cur[max(0,k-1)];
                    const auto& h=cur[min(rows-1,k+1)];
                    const auto& a0=cur[k];
                    const float vx=right[k].x-left[k].x,vy=right[k].y-left[k].y,vz=right[k].z-left[k].z;
                    const float ux=h.x-n.x,uy=h.y-n.y,uz=h.z-n.z;
                    const float nx=vy*uz-vz*uy,ny=vz*ux-vx*uz,nz=vx*uy-vy*ux;
                    const float sq=a0.x*a0.x+a0.y*a0.y+a0.z*a0.z;
                    const float dir=abs(nx*a0.x+ny*a0.y+nz*a0.z)/sqrt(max(.000005f,sq*(nx*nx+ny*ny+nz*nz)));
                    // Express the new finite differences in 128x20 reference units.
                    const float spatial=max(.83f*(vx*vx+vy*vy+vz*vz),.10f*(ux*ux+uy*uy+uz*uz))/max(.1f,sq);
                    const float light=(.22f+.86f*easeBloom(dir*3.8f))*(1.f-.88f*easeBloom((spatial-.054f)*4.72f))*(1.f-.12f*rip.cross);
                    const float peak=max(a0.r,max(a0.g,a0.b));
                    const float attenuation=local.n ? local.shadow(Reach::P{a0.x,a0.y,a0.z}*(1.f/sqrtf(max(.001f,sq)))):0.f;
                    // Central differences can hide a sharp fold. Check
                    // one-sided projected areas around this point. Attenuate
                    // opposing faces continuously without clipping triangles.
                    auto ray=[](const VSample& v){return Reach::P{v.x,v.y,v.z};};
                    const auto p=ray(a0);
                    const auto fw=ray(right[k])-p,bw=p-ray(left[k]);
                    const auto up=ray(h)-p,dn=p-ray(n);
                    auto side=[&](Reach::P a,Reach::P b){
                        return p.x*(a.y*b.z-a.z*b.y)+p.y*(a.z*b.x-a.x*b.z)+p.z*(a.x*b.y-a.y*b.x);
                    };
                    const float f1=side(fw,up),f2=side(bw,up),f3=side(bw,dn),f4=side(fw,dn);
                    const float pos=max(max(f1,f2),max(f3,f4));
                    const float neg=-min(min(f1,f2),min(f3,f4));
                    const float opposing=min(pos,neg)/(max(pos,neg)+.0003f*sq+.00001f);
                    const float seam=easeBloom((opposing+.09f)*2.20f);
                    const float body=(1.f-.68f*attenuation)*(1.f-.78f*seam);
                    const float gain=body*1.22f*light/(1.f+.12f*max(0.f,peak*light-1.41f));
                    put(dest[root+col*rows+k],a0.x,a0.y+1.65f,a0.z,a0.u,a0.v,a0.r*gain,a0.g*gain,a0.b*gain);
                }
                if(col>=4 && col<36) {
                    // One starlight per interior column follows the moving crest.
                    // Preserve parallax without adding a large translucent sprite.
                    const int i=dust+32*l+col-4;
                    const float m=seed(i+3757), b=seed(i+2966), f=seed(i+7986);
                    const int row=1+min(4,int(b*5.f));
                    const auto& center=cur[row]; const auto& next=right[row];
                    const float w=seed(i+832), outward=rip.cross*easeBloom((m-.18f)*2.1f);
                    float x=(center.x+(next.x-center.x)*w)*(1.f-.42f*outward);
                    float y=(center.y+(next.y-center.y)*w)*(1.f-.42f*outward)+.16f*(f-.5f);
                    float z=center.z+(next.z-center.z)*w+.52f*(b-.5f)+outward*(2.8f+3.42f*b);
                    s.follow->approach(N+leaves*cols*rows+i-dust,x,y,z);
                    const float d=sqrt(x*x+y*y+z*z);
                    const float pulse=.60f+.49f*cos(t.phase*.94f+col*.24f+l);
                    const float lum=(.42f+2.2f*m*m+.16f*tick)*pulse*easeBloom((d-.65f)*1.35f);
                    const float white=(.15f+.73f*m*m*m+.42f*outward)*gate;
                    star(i,x,y,z,min(.0064f,(.00107f+.00477f*f*f*f)*sqrt(6.6f/max(.1f,d))),lum,
                         min(2.8f,center.r+white),min(2.8f,center.g+white),min(2.8f,center.b+white));
                }
            }
        }
    }
}


inline void buildVeil(Frame& s, Vertex* dest, float gate,const Contrast& local) {
    veilLayers(s,dest,gate,false,local);
    // The four background ribbons retain their geometry and texture. They
    // drift in world time, isolated from all audio and musical inertia.
    Frame far{};
    far.orbit=s.orbit;far.follow=s.follow;
    const float t=s.orbit?s.orbit->travel:0;
    far.undertow.wind=.68f*t;far.undertow.phase=t;
    far.undertow.rise=.32f;far.undertow.drift=.15f;
    far.inertia[3]=.27f;far.inertia[4]=t;
    veilLayers(far,dest,gate,true,local);
}

inline void skyLayers(const Frame& s,Vertex* dest,float gate){
    const auto &e=s.sky;
    const float p=e.phi;
    // Two very distant tilted planes wrapped around the listener. Fast
    // transients never translate either shell or a camera. The second
    // layer is reversed in longitude to avoid a paired texture seam.
    for(int k=0;k<2;k++){
        const float sign=k?-1.f:1.f;
        const float phase=sign*p*(k?.39f:.55f);
        const float turn=sign*(k?.86f:.02f)+.10f*sin(.65f*phase+.4f);
        for(int x=0;x<65;++x){
            const float u=x*(1.f/64.f);
            const float theta=(u-.5f)*6.283185307f+turn;
            const float st=sin(theta),ct=cos(theta);
            const float drift=.14f*sin(2.f*theta+phase)+.042f*cos(5.f*theta-.81f*phase);
            const float fold=sin(theta+.87f+phase*.4f);
            const float width=.512f+.208f*fold+.042f*e.height+.086f*cos(3.f*theta-phase);
            // Opposed breathing, so the outer layers never read as rigid bars.
            const float lift=.093f*cos(phase+.88f*theta)+.049f*e.color;
            const float base=sign*(.53f+lift+.101f*e.height+.20f*st+.21f*drift+.15f*sin(theta*2.f+.94f*phase));
            const float radius=(k?15.2f:22.4f)+1.32f*fold+.39f*e.air;
            const float gap=1.f-.55f*easeBloom(1.35f*ct-.26f)*easeBloom(.92f-1.8f*st*st);
            const float veil=gate*gap*(.075f+.037f*e.air+.055f*e.height+.024f*e.flare)
                *(k?.68f:1.f)*(1.f-.68f*s.filmWeight-.29f*s.ridgeWeight);
            const float twist=sin(2.f*theta+phase+.28f*e.color);
            for(int y=0;y<7;++y){
                const float v=y*(1.f/6.f),t=2.f*v-1.f;
                const float scale=radius+sign*t*(.94f+.56f*twist);
                const float a=base+sign*width*t;
                const float lat=clamp(a,-1.43f,1.43f);
                const float rho=scale*cos(lat);
                const float dy=sin(lat)*scale;
                const float tu=u+.285f*u*(1.f-u)*(twist+.42f*t+.15f*e.color);
                const float tv=v+.32f*v*(1.f-v)*sin(phase+theta*3.f+.5f*t);
                const float behind=easeBloom(1.55f*ct-.37f)*easeBloom(1.05f-2.3f*st*st)*easeBloom(1.16f-3.35f*(lat-.17f)*(lat-.17f));
                const float lowField=.36f+.52f*easeBloom(.46f+.44f*cos(phase*1.2f-2.f*theta+.54f*t)+.17f*e.color);
                const float shadow=1.f-.42f*easeBloom((.22f-st)*1.15f)*e.breath*easeBloom(-lat*1.04f);
                const float light=veil*(1.f-.954f*behind)*(.88f+.15f*t+.115f*e.color*sign+.18f*drift)*shadow*
                         (lowField+.27f*easeBloom(.46f+.65f*cos(theta*3.f+phase-.6f*t)));
                put(dest[(k*65+x)*7+y],rho*st,1.65f+dy,-rho*ct,.002f+.996f*(k?1.f-tu:tu),.5645f+.433f*tv,
                    light*(.50f+.12f*sign-.09f*twist),light*(.69f-.12f*sign+.19f*twist),light*(.96f-.19f*e.height));
            }
        }
    }
}

inline float lens(float a,float sharpness){
    return 1.f/(1.f+a*a*sharpness);
}
inline void membrane(const Frame& s,Vertex* dest,float gate) {
    if(gate<.0005f){memset(dest,0,OPAL*sizeof(Vertex));return;}
    const auto e=s.sky.surface();
    const auto& m=s.music;
    const float k=e.phi,slow=sin(k*.77f);
    // A phrase gives each shoulder a different height, curvature and
    // recession. Changing timbre changes the reflected colour, not its bank.

    // A much slower register redistributes tension. Two folds can pass
    // through each other, split or flatten. Fast drums cannot move them.
    const float voice=.91f*e.bow+.536f*e.torque;
    const float drift=sin(e.glide+voice-.37f*e.hang+.26f*slow);
    const float tension=cos(.63f*e.glide+1.41f*e.hang+voice+.22f*slow);
    const float a=.026f+.081f*e.note+.057f*e.tilt+.304f*drift;
    const float b=a+.029f+.285f*tension+.148f*e.span+.077f*(e.back-e.note);
    const float c=-.20f+.145f*e.back-.064f*e.tilt-.32f*drift;
    const float power=easeBloom(.43f+.79f*tension+.43f*e.span+.19f*e.torque);
    const float knot=.01f+.086f*e.call+.176f*power+.098f*e.bend+.06f*e.bow;
    const float depth=5.8f+.29f*e.back-.51f*e.rest;
    const float focus=clamp(.51f*m.crest0+.215f*m.turn+.074f+.13f*drift,-.70f,.7f);
    const float till=.42f*m.crest2-.22f*m.turn;
    for(int i=0;i<121;i++){
        const float u=i/120.f;
        const float x=(2.f*u-1.f)*1.226f;
        const float center=sin(x*2.8f+.52f*slow);
        const float body=lens(x-a,42.f-11.f*e.bend);
        const float echo=lens(x-b,84.f+29.f*e.tilt);
        const float pull=lens(x-c,14.f);
        const float bank=(.05f+.27f*tension+.112f*e.torque)*x+(.071f+.21f*drift)*x*x-.041f+.032f*center;
        const float crest=bank+knot*body+(.037f+.106f*(1.f-power)+.087f*e.back)*echo-(.089f+.112f*drift+.063f*e.tilt)*pull;
        const float tide=.063f*sin(x*4.6f+.41f*k+.63f*e.glide)+.087f*e.height+.065f*e.note+.06f*e.hang;
        const float fold=cos(3.5f*x-.49f*slow+1.37f*e.bend);
        const float wrinkle=sin(x*8.2f+.33f*k+e.tilt);
        const float edge=lens(x-focus,41.f),reflection=lens(x-till,29.f);
        const float bass=lens(x+.52f,45.f),ice=lens(x-.59f,61.f);
        const float light=(.41f+.52f*m.middleNote)*edge+(.27f+.27f*m.recall)*reflection;
        const float pulse=bass*(m.accent+.65f*m.lowResidue);
        const float frost=ice*(m.tickLight+.48f*m.highResidue);
        const float a0=u+.102f*u*(1.f-u)*sin(2.1f*x+.74f*k);
        const float curve=.014f*sin(k*.62f+x*3.2f)+.038f*e.back;
        for(int j=0;j<15;++j){
            const float v=j/14.f;
            const float q=2.f*v-1.f,wing=q*q;
            const float theta=x+.113f*q*(fold+.28f*e.bend)+wing*curve;
            const float thickness=(.438f+.152f*fold-.125f*body+.088f*e.rest+.083f*e.air);
            const float radius=depth+q*(1.34f+.55f*wrinkle)+.83f*body*(.78f-wing)
                                +.79f*cos(theta*3.18f+q+e.tilt);
            // A second, receding hanging edge is attached to the same material.
            // Separate its tension from the crest to avoid parallel ribbons.
            const float stalk=crest+tide;
            const float slack=easeBloom((-q-.038f)*1.67f);
            const float apron=easeBloom((q-.041f)*1.43f);
            const float span=stalk-q*thickness;
            // At a held note the rear foil passes through the focus,
            // then opens in the opposite direction to the falling apron.
            const float far=.173f-(.046f+.286f*drift-.13f*tension)*theta+(.27f+.289f*power)*theta*theta
                           +.058f*e.back+.095f*tension+.063f*e.bow
                           +.08f*cos(4.7f*theta+.47f*k)+.016f*fold-.45f*(q+.644f);
            const float low=-.315f+(.143f+.27f*power-.19f*drift)*theta+.088f*wrinkle+.12f*e.rest-.67f*(q-.65f);
            const float rise=span+.79f*slack*(far-span)+.83f*apron*(low-span)+.047f*q*fold;
            const float height=rise*radius;
            // Angle between the reflected field and this moving section.
            const float fresnel=easeBloom((.49f+.32f*body+.16f*e.bend+.185f*fold-.32f*q)*1.04f);
            const float scale=gate*(.369f+.14f*e.breath+.13f*e.activity+.125f*e.rest+.14f*fresnel);
            const float inner=lens(q,20.f);
            const float foldLight=.78f+.23f*easeBloom(.43f+.39f*wrinkle+.46f*fold)+.24f*edge;
            const float contact=(.84f+.16f*fold)+(.57f*edge+.33f*reflection-.62f)*inner;
            // The caustic is broken by a soft shadow of the second fold.
            // Let its leading edge take light from the current melodic crest.
            const float aperture=easeBloom(.44f+.51f*wrinkle+.63f*edge+.32f*reflection-.18f*tension);
            const float skim=lens(q,.92e2f);
            const float bevel=1.f-skim*(1.f-0.68f+.18f*(1.f-aperture));
            const float coat=lens(q-.33f*fold,16.f);
            const float ghost=0.28f*(.21f+reflection+.32f*edge)*coat;
            const float shadow=1.f-0.29f*inner*(1.f-aperture);
            // Separate the caustic on the active side from a slower
            // reflection on the far side. Geometry never jumps with attack.
            const float arriving=lens(x-focus,87.f)*lens(q+.22f*fold,14.f);
            const float leaving=lens(x-till,49.f)*lens(q-.37f*fold,18.f);
            const float centerLight=easeBloom((m.middleNote-.19f)*1.61f);
            const float suspended=easeBloom(.35f+.42f*e.bow-.6f*e.torque+.19f*fold);
            const float pulseFold=(.19f+.94f*centerLight)*arriving;
            const float answerFold=(.15f+.89f*suspended)*(.37f+.67f*e.call)*leaving;
            const float beam=1.f+0.49f*(.71f*pulseFold+.79f*answerFold-.29f*inner-.17f*(1.f-suspended));
            const float fire=scale*beam*(bevel*shadow+ghost)*foldLight*contact*(.60f+(.62f+.24f*inner)*light+.71f*pulse+.45f*frost+.093f*wrinkle+.074f*body);
            const float opalescence=.58f*e.bow+.67f*e.torque+.24f*fold;
            const float gold=inner*(.19f+.27f*edge+.12f*m.recall)+.31f*pulse;
            const float cyan=easeBloom(-1.9f*q+.61f*fold-.32f+.51f*e.color);
            const float thermal=.74f*drift+.66f*e.bow+.32f*tension;
            const float r=fire*(1.f-.39f*cyan+.36f*gold+.22f*opalescence+.19f*thermal+.21f*answerFold-.11f*pulseFold);
            const float g=fire*(.955f+.21f*cyan+.153f*gold+.015f*inner-.14f*opalescence-.182f*thermal);
            const float blue=fire*(1.013f+.03f*cyan-.22f*gold+.108f*q-.122f*pulse-.19f*opalescence-.139f*thermal+.15f*pulseFold-.21f*answerFold);
            const float tv=v+.152f*v*(1.f-v)*q*wrinkle;
            put(dest[i*15+j],sin(theta)*radius,1.65f+height,-cos(theta)*radius,
                .002f+.996f*a0,.56f-.432f*tv,r,g,blue);
        }
    }
}


inline void prism(const Frame& s,Vertex* dest,float gate) {
    if(gate<.0005f){memset(dest,0,FACETS*sizeof(Vertex));return;}
    const auto &m=s.music;const auto e=s.sky.surface();
    const Voices voice(s);
    struct Bank {
        float left,right,slope,height,depth,width,hinge,tip,polarity,note;
    };
    constexpr Bank banks[6]={
        {-1.26f, .117f,.071f,-.065f,5.32f,-.84f, .61f, .279f, 1.f,-.28f},
        {-.104f,1.27f,.153f,-.097f,8.63f,-.98f, .37f, .247f,-1.f,.36f},
        {-1.25f, .53f,.11f,.145f,12.7f,-.53f, .48f,.173f,-1.f,-.48f},
        {-.39f,1.42f,.37f,-.56f,4.98f,-.52f, .32f,.13f,1.f,.34f},
        {.87f,5.21f,.16f,-.28f,14.50f,-.66f,.12f,.137f, 1.f,.82f},
        {1.07f,5.34f,.30f,.32f,10.35f,.54f,.50f,.068f,-1.f,-.05f}
    };
    const float angle=m.crest0+.43f*m.turn;
    const float later=m.crest2-.3f*m.arch;
    // Place a sheet of scattered light between the melodic grains
    // and the facing ledges. Its lower end rests on the moving valley.
    const float gap=clamp(.294f*e.bow+.218f*e.torque+.29f*sin(e.glide),-.49f,.49f);
    for(int k=0;k<6;k++){
        if(k==2){
            const float rest=.32f+.68f*e.call;
            const float light=gate*voice.body*(.13f+.38f*m.middleNote+.119f*m.recall+.136f*rest);
            for(int j=0;j<5;j++){
                const float v=j*.25f;
                const float focus=(.72f*voice.line[1].x+.28f*voice.focusX)*(1.f-.79f*v)+v*.72f*gap+.046f*e.torque;
                const float spread=(.217f+.19f*e.call)+(.37f+.127f*e.hang)*v;
                const float depth=5.92f+2.36f*v+.19f*e.hang;
                const float low=(.77f*voice.line[1].y+.23f*voice.focusY)*(1.f-v)+.124f-v*.307f;
                const float angle=.133f*v*e.span;
                const float hot=1.52f*light*(.68f+.52f*v+.19f*e.back);
                for(int i=0;i<34;i++){
                    const float u=i/33.f;
                    const float turn=2.f*u-1.f;
                    const float theta=focus+turn*spread+angle*turn*turn;
                    const float bend=(.063f*e.bow+.071f*e.torque)*turn;
                    const float lat=low+bend-.043f*turn*turn+.066f*v*sin(8.4f*u+e.glide);
                    put(dest[(k*34+i)*5+j],sin(theta)*depth,1.65f+lat*depth,-cos(theta)*depth,
                        .8765f+.122f*u,.1246f-.124f*v,hot,hot*(.68f+.12f*v),hot*(.63f+.25f*v));
                }
            }
            continue;
        }
        const auto &b=banks[k];
        const float sign=b.polarity;
        const bool rear=k>=4;
        const float match=lens(b.note-angle,18.f);
        const float echo=lens(b.note-later,21.f);
        const float bass=(k==0||k==4)?m.accent+.75f*m.lowResidue:0.f;
        const float high=(k==2||k==5)?m.tickLight+.34f*m.highResidue:0.f;
        const float solo=match*(.19f+.92f*m.middleNote)+(.18f+.35f*m.recall)*echo;
        const float leadBeam=easeBloom(.17f+.98f*m.middleNote+.27f*m.recall);
        const float glimmer=easeBloom(.15f+.49f*e.call+.37f*e.hang+.41f*m.singing);
        const float sweep=clamp(.41f*m.turn+.24f*m.crest0+.31f*e.bow,-1.f,1.f);
        const float answer=.43f+.57f*easeBloom(.52f+.89f*sweep*sign);
        const float snow=m.tickLight+.41f*m.highResidue;
        // Let each ledge answer in a different register. Both crests in front
        // receive the same short-lived reflection as the grains.
        const float wind=sin(.61f*e.glide+.89f*e.bow+.81f*k);
        const float periphery=cos(e.glide+.75f*e.hang+.98f*k);
        const float lead=clamp(.46f+.39f*wind+.32f*sign*e.torque,0.f,1.f);
        const float within=k<2?.71f+.58f*lead:.26f+.76f*lead;
        const float awake=within*(.16f+.233f*e.activity+.24f*e.rest+.94f*solo+.62f*bass+.34f*high)*(.44f+.71f*glimmer);
        const float step=sign*(.069f*e.note+.065f*e.tilt+.045f*e.bend)+.12f*wind;
        const float point=b.hinge+.26f*m.crest0+.134f*m.turn-.127f*b.note;
        const float shift=.238f*periphery+.135f*e.span;
        const float tilt=sign*(.142f*e.torque+.114f*wind+.121f*e.span);
        const float bank=b.hinge+.112f*periphery+.043f*e.torque;

        const float offset=rear?0.f:k<2?.093f*periphery+.071f*e.torque:.14f*periphery;
        const float section=k==3?.071f+.077f*max(0.f,e.hang):1.f;
        for(int i=0;i<34;++i){
            // Concentrate samples where curvature is greatest, with
            // no new vertices, screen-space offsets or dynamic tessellation.
            const float p=i/33.f;
            const float u=rear?p:p+.052f*sin(6.2831853f*p);
            const float t=sign>0?u:1.f-u;
            const float arc=4.f*u*(1.f-u);
            const float face=easeBloom(t*4.f)*easeBloom((1.f-t)*8.f);
            const float line=b.left+u*(b.right-b.left)+offset*arc+gap*(k==0?u:k==1?1.f-u:.19f*arc);
            // Broken crests with two joined planes and a receding bevel.
            const float dp=u-bank;
            const float apex=1.f-sqrtf(dp*dp+.0027f)*(3.04f+.54f*periphery);
            const float corner=.5f*(apex+sqrtf(apex*apex+.041f));
            const float edgeTurn=dp-.184f*sign;
            const float relief=lens(edgeTurn,163.f);
            const float throat=lens(dp+.18f*sign,92.f);
            const float profile=rear?.123f*sin(4.f*line+.49f*periphery):
                      b.tip*(corner*(.63f+.82f*lead+.63f*e.hang)+.58f*relief*(1.f-lead)-.214f*throat*(1.f-.5f*lead));
            const float slope=(rear?sin(2.f*line):line)*(b.slope+tilt);
            const float plane=b.height+slope+step*arc+profile+.051f*e.hang+.032f*arc*sin(11.f*u+periphery*2.f+3.f*e.span);
            const float tip=lens(u-point,41.f);
            const float fill=lens(u-.56f-.19f*m.crest2,26.f);
            const float shoulder=abs(1.f-2.f*u);
            const float area=b.width*(1.f-t*.75f)*(.71f+.19f*arc+.14f*lead+.26f*e.rest);
            // Restrict the layer's response to the illuminated part of its
            // length. Reflection links the dust and the nearest adjacent faces.
            // Feather the meeting of the two faces. Keep the open seam
            // translucent and only illuminate the side closest to the note.
            const float join=k>=2?1.f:easeBloom((.985f-t)*(k==0?3.15f:2.87f));
            const float scale=gate*(rear?.42f:1.18f)*(.063f+.937f*face)*section*join;
            const float pulse=scale*(awake*(.055f+1.14f*tip+.27f*fill)+.54f*bass*fill+.41f*high*tip);
            for(int j=0;j<5;j++){
                // More samples at grazing angles. The budget is unchanged.
                constexpr float distance[5]={0.f,.082f,.29f,.61f,1.f};
                const float v=distance[j];
                const float shear=v*(.18f+.069f*e.bend)*sign;
                const float theta=line-(rear?.04f:shear)*(.28f+.74f*arc)+.033f*v*e.torque;
                const float radius=b.depth+v*(1.63f+.52f*periphery)+.71f*arc+sign*.52f*t;
                const float lat=plane+v*area+v*(.045f*e.note-.029f*e.tilt);
                // One pool of light catches a held tone. The tip on the
                // other bank receives only its decaying reflection.
                const float xx=voice.focusX+.118f*m.turn+.045f*e.torque;
                const float spec=lens(theta-xx,29.f)*lens(lat-voice.focusY,21.f);
                const float reflected=lens(theta-.28f*m.crest2,11.f)*lens(lat+.03f,7.f);
                const float shine=scale*answer*(
                    spec*(.25f+1.98f*leadBeam+.72f*glimmer)
                    +reflected*(.26f+.46f*e.reprise+.24f*e.rest));
                const float surface=lens(v-.066f,92.f);
                const float innerEdge=1.f-join;
                const float falloff=(1.f-.62f*surface*innerEdge)*(k==1?.74f+.23f*surface:1.f);
                const float ripple=.64f+.36f*cos(17.f*u+.57f*e.glide+1.36f*e.bow);
                const float flash=(.29f+1.03f*surface*ripple)*shine;
                const float glow=shine*(.31f+.28f*surface);
                // A broad indirect response holds at the shore when the
                // specular filament falls back into shadow.
                const float shore=scale*(.21f+.51f*awake)*(.49f+.76f*tip)*lens(v-.24f,9.f);
                const float iris=easeBloom(.33f-.46f*e.bow+.52f*wind+.25f*sign);
                const float light=.50f*shore+pulse*(.16f+.297f*leadBeam+.268f*surface*ripple);
                const float shoulderLight=scale*(.61f*high+.41f*bass+.39f*snow*glimmer)*tip*surface;
                const float r=light*(.29f+.39f*iris)+(1.34f+1.12f*iris)*flash+glow*.98f+shoulderLight*1.14f;
                const float g=light*(.81f-.19f*iris)+(.83f-.38f*iris)*flash+glow*.82f+.76f*shoulderLight;
                const float blue=light*(1.14f-.35f*iris)+(.31f-.21f*iris)*flash+.72f*glow+.44f*shoulderLight;
                const float tu=u+.33f*u*(1.f-u)*(shift+sign*(.23f*e.bend+.24f*v));
                // Narrow to a fine spine at the lit tip. Shear dark faces in
                // the opposite direction. No change to the anchored silhouette.
                const float tv=v+v*(1.f-v)*(.48f*periphery+.31f*shoulder);
                put(dest[(k*34+i)*5+j],sin(theta)*radius,1.65f+lat*radius,-cos(theta)*radius,
                   .003f+.869f*((k==0||k==5||k==3)?tu:1.f-tu),.1242f-.123f*tv,r*falloff,g*falloff,blue*falloff);
            }
        }
    }
}

// The boundary rows cover a large fraction of the retina even where the
// atlas is dark. Trim just the outer spans, keeping every interior sample
// fixed in texture and eye space, with extinction at both new edges.
static inline void trimFringe(Vertex* v,int cols,float fraction) {
    auto edge=[fraction](Vertex& p,const Vertex& q){
        p.x+=(q.x-p.x)*fraction;p.y+=(q.y-p.y)*fraction;p.z+=(q.z-p.z)*fraction;
        p.u+=(q.u-p.u)*fraction;p.v+=(q.v-p.v)*fraction;
        p.r=p.g=p.b=0;
    };
    for(int c=0;c<cols;c++,v+=7){edge(v[0],v[1]);edge(v[6],v[5]);}
}
inline void buildSky(const Frame& s,Vertex* dest,float gate) {
    skyLayers(s,dest,gate);
    membrane(s,dest+SKY,gate*s.filmWeight);
    prism(s,dest+SKY+OPAL,gate*s.ridgeWeight);
}


#include <pthread.h>
#include "LightBands.h"
#include "LyraHand.h"
#include "NearSilk.h"
#include "TransitSpace.h"
#include "Resonance.h"
#include "LyraField.h"
struct SplitPool {
    static constexpr int lanes=4;
    struct Lane {SplitPool* pool;int id;pthread_t handle;bool created;};
    Lane workers[lanes-1]{};
    pthread_mutex_t lock=PTHREAD_MUTEX_INITIALIZER;
    pthread_cond_t start=PTHREAD_COND_INITIALIZER;
    pthread_cond_t end=PTHREAD_COND_INITIALIZER;
    Frame* input=nullptr;
    Output* sink=nullptr;
    unsigned round=0;
    int pending=0,active=0;bool finish=false;
    static void draw(Frame &s, Output o, int k) {
        // Lane zero also shades all background surfaces. Preserve three
        // glints per aligned block and a disjoint output range per lane.
        constexpr int bounds[]={0,2176,6912,11648,N};
        static_assert(bounds[1]%32==0&&bounds[2]%32==0&&bounds[3]%32==0);
        o.glints=bounds[k]/32*3;
        buildCore(s,o,bounds[k],bounds[k+1]);
    }
    static void* run(void *arg) {
        auto b=static_cast<Lane*>(arg);
        auto& p=*b->pool;
        unsigned prev=0;
        pthread_mutex_lock(&p.lock);
        while(true){
            while(prev==p.round && !p.finish)pthread_cond_wait(&p.start,&p.lock);
            if(p.finish)break;
            prev=p.round;
            auto& frame=*p.input;
            Output local=*p.sink;
            pthread_mutex_unlock(&p.lock);
            draw(frame,local,b->id);
            pthread_mutex_lock(&p.lock);
            if(--p.pending==0)pthread_cond_signal(&p.end);
        }
        pthread_mutex_unlock(&p.lock);
        return nullptr;
    }
    SplitPool(){
        for(int i=1;i<lanes;i++){
            Lane& w=workers[i-1];w.pool=this;w.id=i;
            w.created=(pthread_create(&w.handle,nullptr,run,&w)==0);
            if(w.created)active++;
        }
    }
    ~SplitPool(){
        pthread_mutex_lock(&lock);finish=true;pthread_cond_broadcast(&start);pthread_mutex_unlock(&lock);
        for(auto& b:workers)if(b.created)pthread_join(b.handle,nullptr);
        pthread_cond_destroy(&start);pthread_cond_destroy(&end);pthread_mutex_destroy(&lock);
    }
    void renderAll(Frame& s,Output& out){
        // Freeze a single common contrast field before dispatch. All lanes
        // now use precisely the same lobes, including the older dust veil.
        out.contrast={};out.contrast.prepare(s.interaction);
        pthread_mutex_lock(&lock);input=&s;sink=&out;pending=active;round++;
        pthread_cond_broadcast(&start);pthread_mutex_unlock(&lock);
        draw(s,out,0);
        for(auto& w:workers)if(!w.created)draw(s,out,w.id);
        if(out.gate<=.001f)memset(out.v+N*3,0,H*4*sizeof(Vertex));
        float wake=easeBloom((s.ramp-.53f)*2.14f)*s.kernel;
        if(wake>.001f){
            auto lights=out.v+N*3+H*4;
            buildVeil(s,lights,wake,out.contrast);
            buildSky(s,lights+BASE_VEIL,wake);
            trimFringe(lights+4*STARS,12*40,.56f);
            trimFringe(lights+BASE_VEIL,65*2,.42f);
        }
        else memset(out.v+N*3+H*4,0,W*sizeof(Vertex));
        LightBands::render(s,out.v+BAND_START,wake,out.contrast);
        pthread_mutex_lock(&lock);
        while(pending)pthread_cond_wait(&end,&lock);
        input=nullptr;sink=nullptr;
        pthread_mutex_unlock(&lock);
    }
};


// A reduced-order version of AuraSeaLife (6.0). The simulated state is the
// positions and momenta of parcels, the group forces, and causal audio memory.
struct LivingField {
    using V = float __attribute__((vector_size(16)));
    static constexpr int count=2048, voices=16, displayed=16384;
    static constexpr int side=32, plane=side*side;
    static constexpr float cell=.48f;
    struct Parcel { V p,v; };
    struct Moment { V p,v; float mass; };
    struct Binding { uint16_t a,b,c,tint; float u,v; };
    struct Family { V p,push,spin; float band,accent; };
    PluckCurrent handFlow{};
    Parcel body[count];
    V past[count], interpolated[count];
    Binding binding[displayed];
    V axis[voices];
    Family group[voices];
    int keys[count];
    uint16_t index[side*plane];
    Moment pool[count+1];
    float band[32], memory[32], peak[voices];
    float bass,air,openness,charge,drive,kick,snap,swirl,load,approach,velocity;
    V shift;
    bool asleep;

    static inline float unit(float x){return clamp(x,0.f,1.f);}
    static inline float sq(V v){return v[0]*v[0]+v[1]*v[1]+v[2]*v[2];}
    static inline V cross(V a,V b){
        return V{a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0],0.f};
    }
    static inline V limit(V v,float r){
        const float d=sq(v);
        return d>r*r ? v*(r/sqrt(d)) : v;
    }
    void reset() {
        handFlow={};
        uint32_t state=87081;
        auto next=[&]() { state^=state<<13;state^=state>>17;state^=state<<5;return state; };
        auto rnd=[&]() {return float(next()>>8)*(1.f/16777216.f);};
        auto direction=[&]() {
            V x;
            do { x=V{rnd()-.5f,rnd()-.5f,rnd()-.5f,0.f}; } while(sq(x)>.25f||sq(x)<.00001f);
            return x*(1.f/sqrt(sq(x)));
        };
        auto normal=[&]() {return (rnd()+rnd()+rnd()-1.5f)*2.f;};
        for(auto &a:axis)a=direction();
        for(int i=0;i<count;++i) {
            V p={1.10f*normal(),.80f*normal(),4.7f+.90f*normal(),.07f};
            past[i]=p;
            body[i]={p,.10f*direction()};
        }
        // Stable, independent material coordinates in the moving basis of
        // three same-band parcels. Signed weights sum to 1 and have expected
        // squared norm near 1. This avoids both clumping into eight duplicates
        // and artificially shrinking the cloud towards its centre. Every
        // fourth sample spans all 16 hues, including the glint and dye subsets.
        for(int i=0;i<displayed;++i) {
            int h=((i>>2)+5*(i&3)+((i>>6)*7))&15;
            auto pick=[&]() {return uint16_t((next()&2032u)|unsigned(h));};
            uint16_t a=pick(),b,c;
            do {b=pick();} while(b==a);
            do {c=pick();} while(c==a||c==b);
            float u=.43f+.40f*rnd(), v=1.30f-u+.16f*(rnd()-.5f);
            binding[i]={a,b,c,uint16_t(h|((next()&255u)<<4)),u,v};
        }
        memset(band,0,sizeof(band));memset(memory,0,sizeof(memory));
        memset(peak,0,sizeof(peak));
        bass=air=openness=charge=drive=kick=snap=swirl=load=approach=velocity=0.f;
        shift=V{};asleep=true;
    }
    static inline int coord(float p,float shift){
        // Only spatial lookup is bounded. Positions never wrap, snap or
        // collide with the lookup grid's faces.
        return clamp(int(16.f+p*(1.f/cell)+shift),1,side-2);
    }
    void step(const float* bins,float dt) {
        const float lo=bins[32], mid=bins[33], hi=bins[34], volume=bins[37];
        const float fast=1.f-exp(-dt*11.f), slow=1.f-exp(-dt/(.23f+1.92f*load));
        float flux=0.f, average=0.f;
        for(int i=0;i<32;++i) {
            float x=bins[i],delta=x-band[i];
            flux+=max(0.f,delta);
            average+=x;
            band[i]+=fast*delta;
            memory[i]+=slow*(x-memory[i]);
        }
        bool active=lo+mid+volume+average>.0001f;
        // A cold start stays exactly stationary. Waiting for a system
        // permission must not perturb a track's initial conditions. A silent
        // tail dissipates, then preserves the last shape instead of reseeding.
        handFlow.evolve(dt,clamp(lo,0.f,1.f),clamp(hi,0.f,1.f),
            clamp(max(bins[35],bins[36]),0.f,1.f),clamp(.53f*mid+.47f*bins[38],0.f,1.f));
        if(!active && asleep)return;
        if(!active && drive<1.e-9f) {
            for(int i=0;i<count;++i) {
                past[i]=body[i].p;body[i].v=V{};
            }
            asleep=true;
            return;
        }
        asleep=false;
        float target=max(volume,unit(average*.035f));
        load=unit(load+dt*(active ? .15f+.56f*target : -.45f));
        bass+=slow*(lo/max(.01f,lo+mid)-bass);
        air+=slow*(hi-air);
        openness+=slow*(bins[38]-openness);
        charge+=(1.f-exp(-dt*(active?5.f:2.f)))*(target-charge);
        drive+=(1.f-exp(-dt*(active?11.f:3.2f)))*((active?1.f:0.f)-drive);
        kick=max(bins[35],kick*exp(-dt*8.25f));
        snap=max(bins[36],snap*exp(-dt*11.1f));
        swirl=max(swirl*exp(-dt*5.2f),unit((hi-air)*3.7f+flux*.13f));
        const float cohesion=unit((bass-.29f)*3.8f), mobile=unit((openness-.338f)*9.f);
        // The centre of mass can approach the listener under sustained
        // attacks. Only this translation is shared; local motion stays free.
        float reach=charge*(.45f+1.32f*mobile+1.45f*swirl+1.12f*kick);
        velocity+=dt*(3.9f*(reach-approach)-2.7f*velocity);
        approach+=dt*velocity;
        shift+=V{.7548777f,.5698403f,.619742f,0.f};
        for(int j=0;j<3;++j) shift[j]-=int(shift[j]);
        memset(index,0,sizeof(index));
        memset(group,0,sizeof(group));
        int used=0;
        V centre={};
        for(int i=0;i<count;++i) {
            V p=body[i].p;
            past[i]=p;
            p[3]=0.f;
            centre+=p;
            group[i&15].p+=p;
            int k=coord(p[0],shift[0])+side*coord(p[1],shift[1])+plane*coord(p[2]-4.7f,shift[2]);
            keys[i]=k;
            if(!index[k]) {
                index[k]=uint16_t(++used);
                pool[used]={p,body[i].v,1.f};
            } else {
                auto &m=pool[index[k]];
                m.p+=p;m.v+=body[i].v;m.mass+=1.f;
            }
        }
        centre*=1.f/count;
        for(int i=1;i<=used;++i) {
            auto &m=pool[i];
            const float inv=1.f/m.mass;
            m.p*=inv;m.v*=inv;
        }
        for(int j=0;j<voices;++j) {
            Family &g=group[j];
            g.p*=float(voices)/count;
            int b=j*2;
            g.band=.5f*(band[b]+band[b+1]);
            float attack=unit(4.4f*(g.band-.5f*(memory[b]+memory[b+1])));
            float transient=j<4 ? kick : j<8 ? attack : j<12 ? snap : swirl;
            peak[j]=max(peak[j]*(1.f-6.f*dt),.64f*transient+.36f*attack);
            g.accent=peak[j];
            g.spin=axis[j]+(.23f*mobile+.31f*attack)*axis[(j+3)&15];
        }
        // Factored pair forces between 16 moving centres. Changing spectral
        // balance continuously changes polarisation and rotational coupling.
        for(int j=0;j<voices;++j) {
            Family &g=group[j];
            V force={};
            for(int k=0;k<voices;++k) {
                if(j==k)continue;
                V d=group[k].p-g.p;
                float affinity=g.band*group[k].band;
                float f=.54f+.24f*cohesion+.35f*affinity
                    -(3.36f-.50f*cohesion+.40f*mobile+1.83f*g.accent)/(.018f+sq(d));
                force+=f*d+(.38f+.48f*affinity)*cross(d,axis[(j+k)&15]);
            }
            g.push=force*(1.f/voices)+g.spin*((g.band-.4f)*.68f+.97f*g.accent);
            g.push[2]-=g.accent*(j<4 ? 2.4f : .82f);
        }
        const float damping=exp(-dt*(.76f-.05f*cohesion+3.35f*(1.f-drive)));
        V correction={};
        for(int i=0;i<count;++i) {
            V p=past[i], v=body[i].v;
            p[3]=0.f;
            V flow={},pull={},pressure={};
            float mass=0.f;
            int key=keys[i];
            for(int z=-plane;z<=plane;z+=plane)
            for(int y=-side;y<=side;y+=side)
            for(int x=-1;x<=1;++x){
                int n=index[key+z+y+x];
                if(!n)continue;
                const Moment &m=pool[n];
                V d=m.p-p;
                float r2=sq(d), k=max(0.f,1.f-r2/(cell*cell*2.04f));
                float a=k*k*m.mass;
                mass+=a;flow+=(m.v-v)*a;pull+=d*a;
                pressure-=d*(a/(.008f+r2));
            }
            float inv=1.f/(1.2f+mass);
            pull*=inv;flow*=inv;pressure*=inv;
            const Family &g=group[i&15];
            const Family &other=group[(i+((i&16)?1:15))&15];
            float mix=.33f*float((i*151u)&255u)/255.f;
            V pole=g.spin+mix*(other.spin-g.spin);
            V d=g.p+mix*(other.p-g.p)-p;
            V r=centre-p;
            float crowd=unit((mass-1.3f)*.105f);
            float affinity=.62f+.55f*float((i*77u)&255u)/255.f;
            float push=g.accent, tone=g.band;
            V local=pull*(10.7f+7.4f*cohesion+4.1f*tone)+pressure*(.21f+crowd*(.93f+.48f*swirl)+.70f*push);
            local+=flow*(1.7f+.75f*cohesion)+cross(pole,pull)*(5.1f+10.f*air+12.f*push);
            V acc=local+affinity*(g.push+mix*(other.push-g.push)
                    +(1.04f+.07f*cohesion-.51f*push)*d
                    +(.56f+.32f*mobile+.58f*swirl)*cross(d,pole)
                    +(.17f+.30f*tone+.29f*push)*cross(r,pole));
            // Smooth spring hardening, independent per axis. No radius test,
            // target shape or boundary, even at the listener's location.
            acc+=r*(V{.065f,.14f,.032f,0.f}+V{.026f,.042f,.017f,0.f}*r*r);
            acc+=(.13f+charge*(.16f+.20f*tone))*cross(pole,v);
            acc-=d*((.12f+.27f*tone+.38f*push)/(.24f+sq(d)));
            if(handFlow.activity>.00035f){
                float fx=0,fy=0,fz=0;
                handFlow.spinForce(-r[0],-r[1],-r[2],tone,push,fx,fy,fz);
                acc+=V{fx,fy,fz,0.f};
            }
            V moving=limit((v+limit(acc,10.5f)*(dt*drive))*damping,3.85f);
            correction+=moving;
            body[i].v=moving;
            float light=unit(.07f+drive*(.10f*crowd+.059f*sqrt(sq(moving))
                    +3.4f*sqrt(sq(moving-v))+.30f*sqrt(sq(flow))+.35f*push+.113f*tone));
            body[i].p[3]+=(light-past[i][3])*(light>past[i][3]?.27f:.09f);
        }
        correction*=1.f/count;
        V displacement=V{0.f,0.f,4.7f-approach,0.f}-centre;
        displacement*=dt*2.15f;
        for(auto &b:body) {
            b.v-=correction;
            b.p+=dt*b.v+displacement;
        }
    }
    void sample(float *xyz,float alpha) {
        for(int i=0;i<count;++i)
            interpolated[i]=past[i]+(body[i].p-past[i])*alpha;
        for(int i=0;i<displayed;++i){
            const Binding &s=binding[i];
            V x=interpolated[s.c];
            V p=x+(interpolated[s.a]-x)*s.u+(interpolated[s.b]-x)*s.v;
            int energy=int(clamp(p[3]*15.f+float(s.tint>>4)*.006f-.26f,0.f,15.f));
            p[3]=float((energy<<8)|(s.tint&15));
            memcpy(xyz+4*i,&p,16);
        }
    }
};


struct LightMemory {
    float body=0, history=0, trail=0, call=0, response=0, low=0, attacks=0, high=0;
    float strength=0, air=0, spring=0, ring=0, afterglow=0, past=0, crest=0, distant=0, swell=0;
    float bed=0, colourBed=0, warmth=0, lift=0, held=0;
    float midShort=0,midBed=0;
    bool armed=true;
    static void slide(float &v,float target,float up,float down,float dt) {
        v+=(target-v)*(1.f-exp(-dt*(v<target?up:down)));
    }
    void push(Frame& s, const float* b, float dt, const float* notes=nullptr) {
        auto &m=s.music;auto &a=s.undertow;auto &w=s.wave;auto j=s.inertia;
        auto band=[&](int from,int to){float v=0;for(int i=from;i<to;++i)v+=b[i];return v/(to-from);};
        const float bass=b[32],mid=b[33],top=b[34],level=b[37];
        const float bright=easeBloom((band(19,26)-.08f)*3.2f);
        const float singing=easeBloom((band(12,20)-.3f)*2.18f);
        const float bell=easeBloom((top-.065f)*4.35f);
        const float pressure=easeBloom((.62f*level+.17f*mid+.21f*bass-.35f)*2.38f);
        // A bass onset ignites depth immediately. A higher onset lights
        // only the filaments. Beat density takes the long route to motion.
        m.kickLight=max(b[35],m.kickLight*exp(-dt*10.2f));
        m.tickLight=max(b[36],m.tickLight*exp(-dt*16.4f));
        // Local radiance tails survive a frame drop but do not displace
        // anything. A middle register note has a broad attack and release.
        slide(m.lowResidue,m.kickLight,16.f,5.4f,dt);
        slide(m.highResidue,m.tickLight,22.f,7.7f,dt);
        const float midEnergy=.55f*band(9,15)+.45f*band(15,19);
        slide(midShort,midEnergy,14.f,7.f,dt);
        slide(midBed,midShort,1.5f,1.3f,dt);
        const float sustain=easeBloom((midShort-.18f)*2.13f);
        const float inflection=easeBloom((midShort-midBed-.018f)*5.1f);
        // A second attack starts a new short internal flare. Never move the
        // camera, the entire group, or the global material on receipt.
        const float localHit=s.five?s.five->hit:b[35];
        if(localHit>.15f) {
            m.strikeTime=0.f;
            m.strike=.35f+.65f*localHit;
        } else m.strikeTime+=dt;
        const float tail=m.strike*exp(-max(0.f,m.strikeTime-.044f)*27.f);
        m.accent=tail*(1.f-.23f*easeBloom((m.strikeTime-.095f)*14.f));
        const float oldNote=sustain*(.22f+.78f*inflection);
        if(notes) {
            // Includes only present and past spectral features. No timeline.
            // The three lagged crests move a lit area along the filaments.
            const float amount=easeBloom((notes[0]-.24f)*2.25f);
            const float phrase=amount*(.80f+.18f*abs(notes[2]))+.28f*notes[7];
            slide(m.middleNote,.14f*oldNote+.86f*phrase,14.f,6.6f,dt);
            slide(m.singing,easeBloom((notes[0]-.09f)*3.4f),3.f,1.9f,dt);
            slide(m.contour,notes[1],7.1f,7.1f,dt);
            slide(m.turn,notes[2],4.8f,4.8f,dt);
            slide(m.arch,notes[3],4.5f,4.5f,dt);
            slide(m.pigment,notes[4],4.2f,4.2f,dt);
            slide(m.recall,notes[5],3.4f,3.6f,dt);
            slide(m.crest0,m.contour,4.7f,4.7f,dt);
            slide(m.crest1,m.crest0,3.25f,3.25f,dt);
            slide(m.crest2,m.crest1,2.8f,2.8f,dt);
        } else slide(m.middleNote,oldNote,8.3f,3.8f,dt);
        m.attack=max(m.kickLight,.77f*m.tickLight);
        m.impulse=max(m.attack,m.impulse*exp(-dt*7.2f));
        slide(m.density,m.impulse,4.4f,2.45f,dt);
        slide(m.drums,m.density,4.3f,3.2f,dt);
        slide(m.undertone,m.kickLight,11.f,5.6f,dt);
        slide(m.fill,m.tickLight,9.f,6.8f,dt);
        slide(m.bass,bass,16,6,dt);slide(m.rhodes,band(6,13),10,7,dt);
        slide(m.lead,singing,11,5,dt);slide(m.bell,bell,14,5,dt);slide(m.voice,mid,7,5,dt);
        slide(m.intensity,pressure,5,3,dt);slide(m.breath,level,2,1.7f,dt);
        slide(m.openness,.55f*bright+.45f*m.lead,6,3,dt);
        m.phase+=dt*(.52f*level+m.bass+2.16f*bright+1.78f*m.density);
        slide(body,pressure,5.7f,5.7f,dt);
        slide(history,body,.52f,.52f,dt);
        const float up=easeBloom((body-.28f)*1.83f+.21f*m.lead+.12f*m.bell);
        const float gap=easeBloom((.306f-.63f*m.lead-.37f*bright-.35f*m.bell)*4.2f+max(0.f,history-body)*1.9f);
        slide(a.hush,max(easeBloom((.337f-body)*6.9f),gap*(1.f-easeBloom((body-.344f)*6.3f))),2.7f,4.8f,dt);
        slide(a.rise,up,2.92f,2.31f,dt);
        trail=max(a.rise,trail*exp(-dt*.48f));
        a.after=max(0.f,trail-a.rise);
        slide(a.sweep,easeBloom((body-history)*3.6f)*easeBloom((body-.41f)*4.6f),3.8f,2.4f,dt);
        a.wind+=dt*(.4f*level+.47f*m.bass+1.2f*m.lead+.74f*m.bell);
        a.phase+=dt*(1.31f*level+2.46f*m.voice+2.3f*m.lead+1.74f*m.density);
        slide(call,m.bell+.61f*m.lead+.25f*bright,4.2f,4.2f,dt);
        slide(response,call,.66f,.66f,dt);
        slide(a.arc,easeBloom((call-response)*3.3f+.28f*up+.24f*m.lead),4.6f,4.3f,dt);
        if(a.arc<.16f && a.front>2.4f)armed=true;
        if(armed && a.arc>.42f && body>history+.048f){
            a.front=0;armed=false;
            float weight=1.e-6f,x=0,y=0,z=0;
            for(int i=0;i<N;i+=61){
                const float* p=s.xyz+i*4;const int tone=int(p[3]);if((tone&15)<8)continue;
                float l=1+((tone>>8)&15);x+=l*p[0];y+=l*p[1];z-=l*p[2];weight+=l;
            }
            s.source[0]=x/weight;s.source[1]=y/weight;s.source[2]=z/weight;
        }
        a.front=min(99.f,a.front+dt);
        slide(low,m.bass,4.5f,4.5f,dt);slide(attacks,m.attack,4.f,4.f,dt);
        slide(high,bright+.55f*m.lead+.41f*m.bell,4.1f,4.1f,dt);
        slide(strength,body,4.4f,4.4f,dt);
        slide(air,easeBloom((high-.29f)*2.32f)*easeBloom((.58f-low)*2.52f)*easeBloom((.36f-attacks)*4.87f),3.4f,.91f,dt);
        slide(a.drift,air,4.6f,1.45f,dt);
        // Two slow references keep headroom in loud masters. The same
        // absolute pressure can signal an arrival or a sustained plateau.
        slide(bed,strength,.19f,.31f,dt);
        slide(warmth,.48f*m.voice+.29f*m.lead+.23f*bright,2.5f,2.5f,dt);
        slide(colourBed,warmth,.26f,.36f,dt);
        float load=easeBloom((strength-.23f)*1.56f+.28f*(strength-bed));
        float rush=a.rise*easeBloom((low-.21f)*2.28f)*load*(.46f+.54f*easeBloom(.52f*a.arc+.91f*high));
        slide(a.sea,rush,1.85f,1.21f,dt);
        ring=max(easeBloom((a.arc-.14f)*2.1f)*easeBloom((low-.39f)*3.54f),ring*exp(-dt*.45f));
        slide(spring,ring*easeBloom((low-.33f)*2.9f)*easeBloom((attacks-.055f)*4.86f)*(1.f-.94f*load)*(1.f-a.drift),5.1f,1.5f,dt);
        slide(a.coil,spring,3.5f,1.9f,dt);
        slide(past,a.sea,2.8f,2.8f,dt);slide(crest,a.sea,.63f,.63f,dt);
        slide(distant,crest,.48f,.48f,dt);
        w.hinge=easeBloom((crest-.022f)*1.24f);
        // A phrase can open again over a held bass when the upper
        // registers return. Let the last bloom recede under steady input.
        const float contrast=3.38f*(strength-bed)+1.93f*(warmth-colourBed)+.42f*(a.sea-past);
        const float intent=easeBloom(contrast-.072f)*easeBloom((strength-.30f)*2.92f);
        slide(lift,intent,2.34f,1.43f,dt);
        slide(held,lift,.61f,.55f,dt);
        slide(w.open,.82f*lift*(1.f-.85f*held),2.6f,1.72f,dt);
        slide(w.cross,w.hinge*(.28f+.72f*easeBloom((a.arc+a.sea-.48f)*1.15f)),2.6f,1.8f,dt);
        w.remnant=easeBloom(distant*1.53f)*(1.f-w.cross)*(1.f-a.sea);
        slide(afterglow,a.coil,.32f,.32f,dt);
        w.heat=easeBloom((afterglow-.21f)*2.18f);
        slide(w.falling,6.f*a.drift*(.65f+.35f*a.arc),.35f,.35f,dt);
        slide(w.memory,6.f*a.drift,.35f,.35f,dt);w.air=easeBloom(w.memory*.27f);
        slide(j[0],a.sea,2.76f,2.3f,dt);slide(j[1],a.drift,2.95f,2.95f,dt);
        slide(j[2],a.coil,5.2f,.73f,dt);slide(swell,a.arc,3.84f,3.84f,dt);
        j[3]=j[3]*exp(-dt*.24f)+dt*j[1];
        j[4]+=dt*(.65f*level+.83f*j[0]+.23f*j[2]+.48f*j[1]+.56f*swell);
    }
};

inline void render(Frame& s, Vertex* dest){
    const float release=easeBloom((s.ramp-.13f)*4.2f)*(1.f-easeBloom((s.ramp-.47f)*2.75f));
    const float gate=(.49f*release+easeBloom((s.ramp-.30f)*1.63f))*s.kernel;
    const Frame& ink=*s.pigment;
    Output out{dest,gate,(.86f+.24f*ink.music.intensity+.06f*ink.music.impulse)*(1.f+.44f*ink.undertow.coil),0};
    static thread_local SplitPool threads;
    threads.renderAll(s,out);
}

struct PhrasePose {
    Frame state{};
    float centre=0;
    bool started=false;
    alignas(64) float xyz[4*N];
    Frame prepare(Frame& src,float dt,float softness){
        Frame f=src;
        if(!started)state=src;
        const float blend=clamp(softness,0.f,1.f);
        auto settle=[dt,blend](float& dst,float& last,float rate){
            last+=(dst-last)*(1.f-exp(-rate*dt));
            if(blend==1.f)dst=last;
            else if(blend>0.f)dst+=blend*(last-dst);
        };
        auto& a=f.undertow;auto& h=state.undertow;
        settle(a.sea,h.sea,2.9f);settle(a.coil,h.coil,2.5f);
        settle(a.drift,h.drift,3.4f);settle(a.rise,h.rise,2.7f);
        settle(a.after,h.after,3.f);settle(a.sweep,h.sweep,2.3f);
        settle(a.hush,h.hush,3.4f);settle(a.arc,h.arc,3.4f);
        settle(f.wave.open,state.wave.open,3.4f);
        settle(f.wave.cross,state.wave.cross,3.1f);
        settle(f.wave.remnant,state.wave.remnant,3.4f);
        settle(f.wave.hinge,state.wave.hinge,3.6f);
        settle(f.music.drums,state.music.drums,1.75f);
        settle(f.music.intensity,state.music.intensity,2.9f);
        for(int i=0;i<3;i++)settle(f.inertia[i],state.inertia[i],3.1f);
        float z=0;
        for(int i=0;i<N;i+=16)z+=src.xyz[i*4+2];
        z/=N/16;
        if(!started)centre=z;
        centre+=(z-centre)*(1.f-exp(-dt*1.3f));
        // Track the quiet envelope even while the original projection is active.
        // At the C endpoint reference raw positions directly, without re-centering.
        if(blend>0.f){
            memcpy(xyz,src.xyz,sizeof xyz);
            const float correction=(centre-z)*blend;
            for(int i=0;i<N;i++)xyz[4*i+2]+=correction;
            f.xyz=xyz;
        }
        f.pigment=&src; started=true;
        return f;
    }
};
// Final presentation only. No feedback to the motion filter or simulation.
// Apply a rigid shift to every vertex of each affected sprite or sheet.
inline void seat(Vertex* v,float depth,float ramp,bool comfort){
    float m=(comfort?2.92f:2.12f)*clamp(depth,0.f,1.f)*easeBloom((ramp-.54f)/.46f);
    if(m<=0.f)return;
    constexpr int stars=3*N+4*H, sheets=stars+4*STARS;
    static_assert(BASE_TOTAL==sheets+12*40*7+EXTRA);
    for(int i=0;i<stars;i++)v[i].z-=m;
    for(int i=BASE_TOTAL;i<BAND_START;i++)v[i].z-=m;
    for(int i=stars+DUST*4;i<stars+(DUST+32*8)*4;i++)v[i].z-=m;
    for(int i=sheets;i<sheets+8*40*7;i++)v[i].z-=m;
}

struct LiveWorld {
    Orbit orbit;
    Ensemble play;
    LyraField concert{};
    GrainStep history[Reach::cloud+FINE]{};
    FiveLight parts{};
    MusicLight illumination{};
    DriftBuffer drift{};
    AlbumInk opening;
    PhrasePose pose;
    LivingField field;
    LightMemory memory;
    Follow filter;
    Frame s{};
    alignas(64) float xyz[4*N];
    float carried=0,lowEdge=0,highEdge=0;
    void reset() {
        parts=FiveLight{};illumination=MusicLight{};drift.frame+=2;play=Ensemble{};concert=LyraField{};orbit=Orbit{};s={};s.xyz=xyz;s.follow=&filter;filter.cloud=filter.veil=false;s.undertow.front=99.f;
        (void)Reach::map();(void)DustMask::get();opening.reset();memory={};carried=lowEdge=highEdge=0;
        pose.started=false;field.reset();
        field.sample(xyz,0);
    }
    void tick(const float* bins,float dt,Vertex* dest,float ramp=1.f,float kernel=1.f,Film* bloom=nullptr,float depth=0.f,float softness=1.f,const float* notes=nullptr,float membrane=0.f,float ridge=0.f,const float* extra=nullptr,const float* tracks=nullptr) {
        // Integrate the field at 60 Hz. Preserve impulses across display frames
        // with no physics update, and consume them at most once across catchup.
        constexpr float h=1.f/60.f;
        dt=clamp(dt,0.f,4*h);
        orbit.prepare(dt,!extra||extra[8]>.5f,ramp);
        s.orbit=&orbit;
        // 30=2: keep material, time, pose and song live. Do not forward a
        // pinch, gaze or a queued hand sample from the transport surface.
        float passive[192];
        if(extra && extra[30]==2.f && ramp>=.999f){
            std::fill_n(passive,192,0.f);
            std::copy_n(extra+8,15,passive+8);
            std::copy_n(extra+23,9,passive+23);
            passive[11]=passive[29]=1.f;
            extra=passive;
            if(play.near.pulling || play.near.armed)play.near.suspend();
            if(play.duo[0].hand.valid || play.duo[1].hand.valid){
                for(auto& arm:play.duo)arm=Ensemble::Part{};
            }
        }
        play.step(dt,extra,bins,notes,ramp,(orbit.comfort?2.92f:2.12f)*clamp(depth,0.f,1.f));
        s.interaction=&play;
        opening.advance(dt,ramp,bloom,!extra||extra[31]>=0.f,extra?int(extra[9]):0);
        s.entry=opening.strength>0?&opening:nullptr;
        s.five=parts.step(tracks,extra?int(extra[9]):0,dt,bins)?&parts:nullptr;
        illumination.push(bins,dt,!extra || extra[10]>.5f);
        s.lighting=&illumination;
        float live[40];memcpy(live,bins,sizeof live);
        live[35]*=(orbit.comfort?.06f:.21f);
        live[36]*=(orbit.comfort?.24f:.46f);
        bins=live;
        carried=min(.085f,carried+dt);
        lowEdge=max(lowEdge,bins[35]); highEdge=max(highEdge,bins[36]);
        float held[40];memcpy(held,bins,sizeof held);
        while(carried>=h) {
            held[35]=lowEdge;held[36]=highEdge;
            field.step(held,h);
            lowEdge=highEdge=0;
            carried-=h;
        }
        field.sample(xyz,carried/h);
        memory.push(s,bins,dt,notes);
        s.sky.push(s.music,s.undertow,s.wave,dt); // sky and musical cues stay on wall time
        const float mix=easeBloom((ramp-.40f)*1.92f);
        const float norm=mix/max(1.f,membrane+ridge);
        s.filmWeight=norm*membrane;s.ridgeWeight=norm*ridge;
        if(!dest)return;
        s.bloom=bloom;s.ramp=ramp;s.kernel=kernel;
        filter.tick(dt,ramp);
        if(play.enabled && extra[11]>.5f)play.near.advance(dt,extra,{play.headX,play.headY,play.headZ},play.duo[0].hand,play.duo[1].hand,bins,xyz,false);
        else if(!extra || extra[30]<.5f || ramp<.999f)play.near.reset();
        else play.near.suspend();
        // Keep the limiter through the last free wake on release. Break
        // history between visits and never extrapolate the hand itself.
        const auto& near=play.near;
        const bool moving=play.enabled && near.initialized &&
            (near.live || near.hand[0].active || near.hand[1].active || near.sounding);
        drift.previous=history;
        drift.frame+=moving ? 1u : 2u;
        drift.step=clamp(dt*90.f,.25f,1.f);
        s.drift=moving?&drift:nullptr;
        concert.step(dt,extra,play,ramp,s.music);
        // Exactly once after a real accepted pluck. Retain immediate light
        // on the live mesh. The impulse feeds the next fixed integration step,
        // including when display rate is higher than physics rate.
        if(ramp<.01f)field.handFlow={};
        for(int j=0;j<2;j++)if(concert.sound.hits&(1u<<j)){
            const auto& silk=concert.silk;
            const auto dir=silk.touch[j].direction;
            field.handFlow.push(j,silk.attack[j],silk.site[j],dir.dot(silk.axis),-dir.dot(silk.up));
        }
        s.handFlow=&field.handFlow;
        auto view=pose.prepare(s,dt,orbit.comfort?.80f:.40f);
        render(view,dest);
        seat(dest,depth,ramp,orbit.comfort);
        concert.transform(dest,dt,play,s.five);
        concert.finish(dest,play,illumination);
        // Clear the local ink glows even on frames without a lyric upload.
        memset(dest+BASE_TOTAL-OPAL-FACETS,0,(OPAL+FACETS)*sizeof(Vertex));
        if(play.enabled)Reach::detail(dest,extra,(play.near.hand[0].live?1u:0u)|(play.near.hand[1].live?2u:0u));
        filter.cloud=ramp>.49f;
        filter.veil=ramp>.54f;
        s.bloom=nullptr;
    }
};
#include "LyricField.h"
#include "InkShelter.h"
#ifndef HOST_CHECK
extern "C" JNIEXPORT jint JNICALL Java_com_taka_auravinyl_content_TideKernel_ink(
    JNIEnv* env,jobject,jobject state,jobject world,jobject points,
    jfloat dt,jfloat motion,jfloat travel){
    if(env->GetDirectBufferCapacity(world)<int(TOTAL*sizeof(Vertex)) ||
       env->GetDirectBufferCapacity(points)<int(3*Lyric::stride*sizeof(float)) ||
       env->GetDirectBufferCapacity(state)<int(sizeof(Lyric::Field))+32)return -1;
    auto s=static_cast<Lyric::Field*>(env->GetDirectBufferAddress(state));
    auto w=static_cast<Vertex*>(env->GetDirectBufferAddress(world));
    auto mask=static_cast<const float*>(env->GetDirectBufferAddress(points));
    if(!s||!w||!mask)return -1;
    int count=Lyric::draw(*s,w,mask,dt,motion,travel);
    InkShelter::apply(*s,w);
    // Numeric ownership only. The lab can audit rotations without any text.
    const auto capacity=env->GetDirectBufferCapacity(state);
    uint32_t trace[4]={s->ring.count,s->ring.caught,s->ring.notes,s->ring.home};
    memcpy(reinterpret_cast<char*>(s)+capacity-48,trace,sizeof(trace));
    uint32_t audit[8]={uint32_t(s->owners[0]),uint32_t(s->owners[1]),uint32_t(s->owners[2]),
        uint32_t(s->departing),s->epoch,s->shared,s->departing&&!s->current?1u:0u,s->settled?1u:0u};
    memcpy(reinterpret_cast<char*>(s)+capacity-sizeof(audit),audit,sizeof(audit));
    return count;
}
extern "C" JNIEXPORT void JNICALL Java_com_taka_auravinyl_content_TideKernel_contact(
    JNIEnv* env,jobject,jobject dst,jobject latest,jint mask){
    if(mask<=0||mask>7||env->GetDirectBufferCapacity(dst)<int(TOTAL*sizeof(Vertex))||env->GetDirectBufferCapacity(latest)<256*4)return;
    auto v=static_cast<Vertex*>(env->GetDirectBufferAddress(dst));
    auto p=static_cast<const float*>(env->GetDirectBufferAddress(latest));
    if(!v||!p)return;
    // A short pose gap must not erase the still-valid completed contact.
    if(p[87]<.5f||p[87]>Ensemble::contactLimit)return;
    mask=(p[75]>.5f && p[93]>.5f) ? (mask&3) : 0;
    if(mask)Reach::refine(v,p+64,unsigned(mask));
    const auto& m=Reach::map();
    for(int j=0;j<2;j++)if(mask&(1<<j))for(int q=0;q<Reach::per;q++){
        int i=m.index[Reach::cloud+Reach::per*j+q];
        memset(v+3*i,0,3*sizeof(Vertex));
    }
    float glint[10]{};
    const unsigned bits=unsigned(clamp(p[11],0.f,1023.f));
    for(int k=0;k<10;k++)if(bits&(1u<<k))glint[k]=.42f;
    if(mask)NearSilk::late(v+BAND_START+SKY_BANDS,p+12,p+64,unsigned(mask),glint);
    LyraHand::draw(v+HAND_START,p+64,unsigned(mask),p[4],Reach::read(p+5),Reach::read(p+8),glint);
    // A queued frame can precede a recenter or carry a smaller age margin.
    // Recheck the free motes as well as the hands against this upload's
    // measured eye point. This never relocates a particle or a joint.
    const auto eye=Reach::read(p+88);
    const float radius=max(.222f,Reach::clearance(p[87]-1.f));
    // World light is independent of hand validity.
    LightBands::clearNear(v+BAND_START+SKY_BANDS,eye,radius);
    for(int n=0;n<Reach::total+FINE;n++){
        Vertex* tri=n<Reach::total?v+3*m.index[n]:v+BASE_TOTAL+3*(n-Reach::total);
        if(tri[0].a>0.f && (Reach::centre(tri)-eye).sq()<radius*radius)
            for(int k=0;k<3;k++)tri[k].r=tri[k].g=tri[k].b=0;
    }
}
extern "C" JNIEXPORT jlong JNICALL Java_com_taka_auravinyl_content_TideKernel_open(JNIEnv *,jobject){
    auto world=new (nothrow) LiveWorld();
    if(world)world->reset();
    return reinterpret_cast<jlong>(world);
}
extern "C" JNIEXPORT void JNICALL Java_com_taka_auravinyl_content_TideKernel_release(JNIEnv *,jobject,jlong handle){
    delete reinterpret_cast<LiveWorld*>(handle);
}
extern "C" JNIEXPORT void JNICALL Java_com_taka_auravinyl_content_TideKernel_lateLamp(
    JNIEnv* env,jobject,jobject stream,jobject state,jobject latest){
    if(env->GetDirectBufferCapacity(stream)<int((TOTAL+FiveLight::length)*sizeof(Vertex))||
       env->GetDirectBufferCapacity(state)<256*4||env->GetDirectBufferCapacity(latest)<8*4)return;
    auto v=static_cast<Vertex*>(env->GetDirectBufferAddress(stream));
    auto p=static_cast<float*>(env->GetDirectBufferAddress(state));
    auto m=static_cast<float*>(env->GetDirectBufferAddress(latest));
    if(v&&m&&p)FiveLight::touch(v+TOTAL,m,p+160);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_taka_auravinyl_content_TideKernel_write(
    JNIEnv *env,jobject,jlong handle,jobject stream,jobject work,jobject params,jboolean hasFilm) {
    if(!handle || env->GetDirectBufferCapacity(stream)<int((TOTAL+FiveLight::length)*sizeof(Vertex))||
       env->GetDirectBufferCapacity(work)<N*32*4||
       env->GetDirectBufferCapacity(params)<256*4) return JNI_FALSE;
    auto dest=static_cast<Vertex*>(env->GetDirectBufferAddress(stream));
    auto scratch=static_cast<float*>(env->GetDirectBufferAddress(work));
    auto p=static_cast<float*>(env->GetDirectBufferAddress(params));
    if(!scratch||!dest||!p)return JNI_FALSE;
    Film film{scratch+4*N,scratch+16*N,scratch+19*N,reinterpret_cast<int*>(scratch+31*N),p[2],p[95]<0.f};
    reinterpret_cast<LiveWorld*>(handle)->tick(p+4,p[3],dest,p[0],p[1],hasFilm?&film:nullptr,p[52],p[53],p+44,p[54],p[55],p+64,p+56);
    // This slot belongs to the worker until JNI returns. Emit counters only.
    auto& w=*reinterpret_cast<LiveWorld*>(handle);
    w.parts.writeSky(dest+TOTAL,p[0]);
    const auto& g=w.play;
    auto& c=w.concert;auto& silk=c.silk;
    std::fill_n(p+56,200,0.f);
    for(int i=0;i<5;i++)p[160+i]=w.parts.energy[i];
    p[165]=w.parts.blend;
    p[56]=silk.active;p[57]=silk.contacts;
    p[61]=p[88]=1000.f; // unit rate; all retired spatial commands are zero
    // The block clear keeps retired gesture slots 64..69 zero for existing clients.
    p[76]=silk.resonance*1000;p[81]=silk.stretching;
    p[82]=silk.ripple*1000;p[83]=silk.resonance*1000;
    p[86]=silk.interference*1000;
    p[89]=float(c.sound.hits);p[90]=c.sound.duet;
    p[91]=c.sound.light*1000;p[92]=c.sound.bend*1000;p[93]=c.sound.sky*1000;
    // Ephemeral same-frame contact information. No raw joints logged.
    p[96]=c.constellation;auto tint=c.paint.body;auto accent=c.paint.accent;
    p[97]=tint.x;p[98]=tint.y;p[99]=tint.z;
    p[100]=accent.x;p[101]=accent.y;p[102]=accent.z;p[103]=0.f;
    static_assert(NearSilk::refs==44);silk.sample(p+104); p[148]=c.sound.lane[0].spot;p[149]=c.sound.lane[1].spot;p[150]=c.song;p[151]=c.wind;
    // Internal scalar diagnostics for the simulator. No joint data.
    p[152]=w.field.handFlow.activity;
    p[153]=w.field.handFlow.side[0].spin;p[154]=w.field.handFlow.side[1].spin;
    // A released strand still needs the last-moment binocular clearance
    // check, even if neither hand is visible. Low bits denote live hands.
    const int liveHands=int(g.near.hand[0].live)+2*int(g.near.hand[1].live);
    p[95]=liveHands ? liveHands : (g.enabled && g.near.initialized ? 4 : 0);
    return JNI_TRUE;
}
extern "C" JNIEXPORT jint JNICALL Java_com_taka_auravinyl_content_TideKernel_exportBook(
    JNIEnv* env,jobject,jlong handle,jfloatArray dst){
    return 0;
}
extern "C" JNIEXPORT void JNICALL Java_com_taka_auravinyl_content_TideKernel_restore(
    JNIEnv* env,jobject,jlong handle,jfloatArray src,jint count){
    return;
}
#endif
