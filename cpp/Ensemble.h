#pragma once
#include "Reprise.h"
#include "PlayingHand.h"
#include "Reach.h"

// One real cloud, two locks. Observation runs on decimated, already-rendered
// particles. The four render workers only read the completed interaction state.
struct Ensemble {
    using Shape=Reprise::Shape;
    using P=Reach::P;
    // Immutable at acquisition. An already selected group never pivots or
    // slides if the listener turns, leans or looks at the other hand.
    struct View {
        Reach::Basis basis{};
        P eye{0,1.65f,0};
        P axes(P v)const{return {v.dot(basis.right),v.dot(basis.up),-v.dot(basis.back)};}
        P place(P p)const{return axes(p-eye);}
        P beam(float u,float v)const{
            P ray=basis.right*u+basis.up*v-basis.back;
            return ray*(1.f/ray.len());
        }
    } view,echoView;
    P sight{},attention{};
    bool shaping=false;
    static bool finiteInput(const float* v) {
        uint32_t bits;
        std::memcpy(&bits,v,sizeof(bits));
        return (bits & 0x7f800000u)!=0x7f800000u;
    }
    bool acquire(const float* e){
        for(int k=12;k<16;++k)if(!finiteInput(e+k))return false;
        if(!view.basis.load(e))return false;
        view.eye={headX,headY,headZ};
        return true;
    }
    struct Spot {
        float x=0,y=0,z=8,rx=.14f,ry=.12f,skew=0,shine=.5f;
        int members=0;
    };
    struct Point { float x,y,z,w; };
    struct Part {
        PlayingHand hand{};
        Spot spot{};View lock{};
        float hold=0,blend=0,ox=0,oy=0,oz=0,ax=0,ay=0,az=0;
        float dx=0,dy=0,turn=0,stretch=0,broad=0,force=0,light=0;
        float distance=0,life=0,still=0,touch=0,lastOpen=0;
        float taps[5]{},invX=1,invY=1;
        float conducting=0;
        bool bound=false,fromEye=false;
        int notes=0;
    };
    struct Impression {
        Shape form{};P direction{};
        float age=100,wait=0,awayTime=0,retry=0;
        bool left=false,tried=false,confirmed=false,played=false;
    };
    // All four sparse, far folds plus a stable eighth of the main cloud.
    // Keep their actual rendered coordinates between polls. Reprojecting
    // only at acquisition prevents a stale view after a sudden turn.
    static constexpr int stride=8, maxSamples=N/stride+N/4;
    Point field[maxSamples]{};
    static bool project(const View& frame,const Point& a,Point& q) {
        const auto v=frame.place({a.x,a.y,a.z});
        if(v.z<1.f || v.z>40 || std::abs(v.x)>1.55f*v.z || std::abs(v.y)>1.25f*v.z)return false;
        q={v.x/v.z,v.y/v.z,v.z,a.w};return true;
    }
    int samples=0;
    Part duo[2]{};
    Impression traces[4]{};
    Reprise book{};
    Reach near{};
    double clock=0;
    float headX=0,headY=1.65f,headZ=0,seat=0;
    float gazeX=0,gazeY=0,dwell=0,blink=0,lastPoll=0,lookTime=0;
    float takeover=0,echo=0,spread=0;
    int serial=-1;
    unsigned track=0;
    // Slot 87 carries 1 + seconds since the measured head callback. A
    // registered listener can finish a local gesture using current hands,
    // without extending the lifetime of a missing pose by another timeout.
    static constexpr float viewerLimit=1.110f, contactLimit=1.250f;
    float noHead=10.f;
    bool registered=false;
    bool gaze=false,stillWatching=false,held=false,enabled=false;
    int grabs[2]{},hits=0,eyeGrabs=0,offers=0;
    static float sq(float x){return x*x;}
    static float diff(float a,float b,float x,float y){return sq(a-x)+sq(b-y);}
    static float sat(float x){return std::clamp(x,0.f,1.f);}
    static float ease(float x){x=sat(x);return x*x*(3.f-2.f*x);}
    static float toward(float a,float b,float dt,float tau){return a+(b-a)*(-std::expm1(-dt/tau));}
    static float cap(float x,float limit){return std::clamp(x,-limit,limit);}
    bool looking()const{return gaze && dwell>.085f && blink<.085f;}

    // Find the luminous, coherent depth layer near a ray, not a baked region.
    Spot find(float x,float y,const View& frame)const{
        float bins[24]{};
        for(int j=0;j<samples;j++){
            Point a;if(!project(frame,field[j],a))continue;
            float q=1.f-diff(a.x,a.y,x,y)*19.f;
            if(q<=0)continue;
            bins[std::min(23,int(a.z*.58f))]+=q*q*a.w;
        }
        int best=0;
        for(int j=1;j<24;j++)if(bins[j]>bins[best])best=j;
        if(bins[best]<=0.f)return {};
        float depth=(best+.5f)/.58f;
        float total=0,X=0,Y=0,Z=0,XX=0,YY=0,XY=0,L=0;
        Spot out;out.x=x;out.y=y;
        for(int j=0;j<samples;j++){
            Point a;if(!project(frame,field[j],a))continue;
            float dx=a.x-x,dy=a.y-y;
            float q=1-(dx*dx+dy*dy)*9.f;
            if(q<=0)continue;
            float w=q*q*a.w/(1.f+.16f*sq(a.z-depth));
            if(w<.012f)continue;
            total+=w;X+=w*dx;Y+=w*dy;Z+=w*a.z;
            XX+=w*dx*dx;YY+=w*dy*dy;XY+=w*dx*dy;L+=w*a.w;
            out.members++;
        }
        if(total>.05f){
            X/=total;Y/=total;
            out.x+=X*.77f;out.y+=Y*.77f;out.z=Z/total;
            float vx=std::max(0.f,XX/total-X*X),vy=std::max(0.f,YY/total-Y*Y);
            out.rx=std::clamp(1.66f*std::sqrt(vx),.068f,.29f);
            out.ry=std::clamp(1.66f*std::sqrt(vy),.056f,.24f);
            out.skew=cap((XY/total-X*Y)/(.001f+std::sqrt(vx*vy)),.88f);
            out.shine=sat(L/total);
        }
        return out;
    }
    void observe(const Vertex* v,float dt){
        if(!enabled)return;
        // No eye and no active reach means there is no possible target.
        // Rebuild the world sample as soon as a new reach starts, well
        // before its existing 120 ms intentional-motion gate can pass.
        if(!gaze && !held && !near.live && duo[0].conducting==0 && duo[1].conducting==0){
            lastPoll=0;return;
        }
        lastPoll-=dt;
        if(lastPoll>0 && samples>0)return;
        lastPoll=.094f;samples=0;
        // Slots used by the near field are never sampled as distant material.
        for(int i=0;i<N && samples<maxSamples;i++){
            if(i%stride!=3 && Orbit::hash(i+191)>=.196f)continue;
            const Vertex* tri=v+i*3;
            const auto& m=tri[0];
            float w=std::max(float(m.r),std::max(float(m.g),float(m.b)));
            if(w<.015f)continue;
            auto p=Reach::centre(tri);
            field[samples++]={p.x,p.y,p.z,.08f+.92f*sat(w*.91f)};
        }
    }
    void attend(float dt,const float* e){
        // A blink cannot change a captured target. Wandering gaze alone
        // has no graphics path, so browsing the room creates no flashes.
        gaze=e && e[16]>.5f && finiteInput(e+20) && finiteInput(e+21) && finiteInput(e+22);
        P ray{};
        if(gaze){
            ray=Reach::read(e+20);
            const auto v=view.axes(ray);
            gaze=ray.sq()>.90f && ray.sq()<1.10f && v.z>.44f &&
                std::abs(v.x)<1.5f*v.z && std::abs(v.y)<1.2f*v.z;
        }
        if(!gaze){
            blink+=dt;
            if(blink>.135f){dwell=lookTime=0;stillWatching=false;}
            return;
        }
        blink=0;
        // Dwell follows a world ray. Turning with eyes straight ahead must
        // not lend the previous target's dwell credit to a different one.
        if(!dwell || (ray-sight).sq()>.009f){dwell=dt;sight=ray;}
        else{dwell+=dt;sight=sight+(ray-sight)*Reach::approach(dt,.036f);}
        auto v=view.axes(sight);
        gazeX=v.x/v.z;gazeY=v.y/v.z;
        if(!lookTime||(sight-attention).sq()>.0324f){
            attention=sight;lookTime=dt;stillWatching=false;
        }else lookTime+=dt;
    }
    static Shape describe(const Spot& s,float twist,float stretch,float dx,float dy){
        float a=std::clamp(s.rx*(1.f+.42f*stretch)+.24f*std::abs(dx),.06f,.36f);
        float b=std::clamp(s.ry*(1.f+.18f*stretch)+.22f*std::abs(dy),.05f,.31f);
        return {s.x+.69f*dx,s.y+.69f*dy,a,cap(s.skew+.75f*twist,1.f),b,
            cap(twist,1.f),cap(stretch,1.f),s.shine};
    }
    // Octant density is retained in cloud-local coordinates only. A change
    // in one filament does not regenerate the rest of the cloud.
    void profile(Shape& sh,const View& frame)const{
        float average=0;
        for(int i=0;i<samples;i++){
            Point pt;if(!project(frame,field[i],pt))continue;
            float x=(pt.x-sh.sx)/sh.xx,y=(pt.y-sh.sy)/sh.yy;
            float r2=x*x+y*y;
            if(r2>5.f||r2<.016f)continue;
            float phase=4.f+atan2f(y,x)*1.27323954474f;
            int k=int(phase);
            float t=phase-k,w=pt.w/(1+.55f*r2);
            sh.profile[k&7]+=(1-t)*w;
            sh.profile[(k+1)&7]+=t*w;
            average+=w;
        }
        average*=.125f;
        for(float& v:sh.profile)v=cap((v-average)/(average+.12f),1);
        // Store the group's broad location, never a gaze coordinate.
        sh.sx=roundf(16.f*sh.sx)*.0625f;sh.sy=roundf(16.f*sh.sy)*.0625f;
    }
    void imprint(Shape sh,bool played,const View& frame){
        if(book.playing||takeover>.01f)return;
        profile(sh,frame);
        P direction=frame.beam(sh.sx,sh.sy);
        Impression* old=traces;
        for(auto& t:traces){
            if(t.age>old->age)old=&t;
            if(t.age<35 && (t.direction-direction).sq()<.015f){
                if(!played)return;
                old=&t;break;
            }
        }
        *old=Impression{};old->age=0;old->form=sh;old->direction=direction;old->played=played;
    }
    void appreciate(float dt,bool music){
        if(!music||book.playing||takeover>.01f)return;
        if(!held && looking() && lookTime>1.6f && !stillWatching){
            auto p=find(gazeX,gazeY,view);
            if(p.members>=6){
                imprint(describe(p,0,0,0,0),false,view);
                stillWatching=true;
            }
        }
        for(auto& t:traces){
            t.age+=dt;
            if(t.age>80||t.confirmed)continue;
            bool close=looking() && (t.direction-sight).sq()<.043f;
            if(close){t.wait+=dt;t.awayTime=0;}
            else if(gaze){
                t.awayTime+=dt;
                if(t.awayTime>.48f){t.left=true;t.wait=0;}
            }
            // Keep the candidate close to the phrase the listener heard.
            // A short touch has no vote. Persist a return or sustained appreciation.
            t.retry-=dt;
            if(t.retry>0)continue;
            if(!t.tried && t.age<3.7f && (t.wait>.38f || (t.played&&!gaze&&t.age>.47f))){
                t.tried=book.offer(t.form,t.played?.42f:.24f);offers+=t.tried;t.retry=.11f;
            }
            if(t.age<34.f && ((t.left&&t.wait>.50f)||(t.played&&t.wait>1.42f))){
                t.confirmed=book.offer(t.form,t.left?.92f:.69f);offers+=t.confirmed;t.retry=.11f;
            }
        }
    }
    void step(float dt,const float* e,const float* bins,const float* notes,float ramp,float depth,float unused=0){
        clock+=dt;seat=depth;shaping=false;
        grabs[0]=grabs[1]=hits=eyeGrabs=offers=0;
        enabled=e&&ramp>=.999f&&e[29]>.5f;
        // Eye pose is never a fallback origin. Short gaps keep the last
        // registered head centre; tracking reacquisition clears false velocity.
        if(!enabled){ registered=false; noHead=10.f; }
        if(enabled && (!finiteInput(e+23) || !finiteInput(e+24) || !finiteInput(e+25) || !finiteInput(e+26))){
            enabled=registered=false;noHead=10.f;
        }
        if(enabled && e[23]>viewerLimit &&
           (!registered || e[23]>contactLimit || e[11]<.5f || (e[32]<.5f && e[112]<.5f))){
            enabled=registered=false;noHead=10.f;
        }
        if(enabled && e[23]>.5f){
            const bool recentered=registered && sq(headX-e[24])+sq(headY-e[25])+sq(headZ-e[26])>.125f*.125f;
            if(recentered) {
                for(auto& a:duo)a=Part{};
                near.reset();samples=0;dwell=lookTime=0;
            }
            registered=true;noHead=std::max(0.f,e[23]-1.f);
            headX=e[24];headY=e[25];headZ=e[26];
        }else if(enabled){
            noHead+=dt;
            if(!registered || noHead>.085f){enabled=false;registered=false;}
        }
        const bool validView=enabled && e[23]>.5f && e[23]<=viewerLimit && acquire(e);
        const bool localOnly=!validView;
        const int seq=e?int(e[9]):0;
        unsigned song=0;
        if(serial!=seq || song!=track){
            serial=seq;track=song;book.forgetUnknown();
            for(auto& t:traces)t=Impression{};
            stillWatching=false;lookTime=0;
        }
        const bool music=enabled&&e[10]>.5f;
        // Cadence trial. Do not learn, store or recall performances.
        if(!enabled){
            for(auto& a:duo)a=Part{};
            gaze=held=false;dwell=blink=echo=takeover=spread=lookTime=0;
            stillWatching=false;samples=0;
            for(auto& t:traces)t=Impression{};
            return;
        }
        gaze=held=false;
        for(int j=0;j<2;j++){
            auto& h=duo[j].hand;
            const bool paired=e[32+(1-j)*80]>.5f || near.armed || near.pulling;
            // Pose only. Local contact requires an explicitly opened galaxy.
            h.step(clock,dt,e[11]>.5f?e+32+j*80:nullptr,j,paired,true);
        }
    }

    // Applied after natural motion smoothing. Finger compressions are local
    // even when both hands share a cloud. A large gesture can bend a wider
    // area, but never the camera. This runs inside the existing split draw.
    float sculpt(int i,float& x,float& y,float& z) const {
        if(!shaping)return 1;
        const P at{x,y+1.65f,z-seat};
        P shift{};
        float bright=0;
        for(int j=0;j<2;j++){
            const auto& a=duo[j];if(a.blend<.004f || a.broad<.0001f)continue;
            const auto v3=a.lock.place(at);
            float d=v3.z;
            if(d<.93f)continue;
            float u=v3.x/d,v=v3.y/d;
            const auto& p=a.spot;
            float du=u-p.x,dv=v-p.y;
            float xx=du*a.invX,yy=(dv-.40f*p.skew*du)*a.invY;
            float depth=sq((d-p.z)*.112f);
            float q=1-.32f*(xx*xx+yy*yy)-.36f*depth;
            if(q<=0)continue;
            float w=a.blend*ease(q);
            float turn=a.turn*.87f;
            float flow=spread*.36f+a.stretch*.64f;
            // No row of fictional piano keys on a remote sheet. The gaze
            // target only responds to sustained, broad conducting movements.
            w*=.49f*a.broad;
            shift=shift+a.lock.basis.right*(d*w*(a.dx+du*flow-dv*turn))
                       +a.lock.basis.up*(d*w*(a.dy+dv*flow+du*turn));
            bright+=w*(.09f+.20f*a.force+.09f*std::abs(turn));
        }
        if(echo>.002f){
            const auto& a=book.recalled;
            const auto v3=echoView.place(at);
            if(v3.z>.93f) {
                float ax=v3.x/v3.z-a.sx,ay=v3.y/v3.z-a.sy;
                float X=ax/(.085f+a.xx),Y=(ay-ax*a.xy*.62f)/(.075f+a.yy);
                float r2=X*X+Y*Y;
                float q=1-.28f*r2;
                if(q>0){
                    float w=ease(q)*echo;
                    float curl=a.twist*(.98f-.25f*r2);
                    float phase=4.f+atan2f(Y,X)*1.27323954474f;
                    int k=int(phase);float f=phase-k;
                    float density=a.profile[k&7]*(1.f-f)+a.profile[(k+1)&7]*f;
                    float radial=(.84f*a.gap+.27f)/(1.f+3.9f*r2)-.27f+.31f*density;
                    shift=shift+echoView.basis.right*(v3.z*w*(ax*(radial+a.xx-.15f)-ay*curl))
                               +echoView.basis.up*(v3.z*w*(ay*(radial+a.yy-.15f)+ax*(curl+.55f*a.xy)));
                    bright+=w*(.21f+.36f*a.bright+.31f*density);
                }
            }
        }
        if(bright==0.f)return 1.f;
        const float range2=std::max(.86f,(at-view.eye).sq());
        const float limit=1.f/sqrtf(1.f+16.f*shift.sq()/range2);
        x+=shift.x*limit;y+=shift.y*limit;z+=shift.z*limit;
        return 1.f+std::min(1.08f,bright);
    }

};
