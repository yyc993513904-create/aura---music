#pragma once

// Worker output history for free material only. An ID occurs once in
// the slot map, so each parallel slice exclusively owns its records.
struct GrainStep {
    float x=0,y=0,z=0;
    unsigned frame=0;
};
struct DriftBuffer {
    GrainStep* previous=nullptr;
    unsigned frame=0;
    float step=0;
};

// World-space contact material. Donors never overlap a glow sprite, gaze
// sample or peripheral fold. The 6.0 simulation keeps evolving underneath.
struct Reach {
    struct P {
        float x=0,y=0,z=0;
        P operator+(P b)const{return {x+b.x,y+b.y,z+b.z};}
        P operator-(P b)const{return {x-b.x,y-b.y,z-b.z};}
        P operator*(float b)const{return {x*b,y*b,z*b};}
        float dot(P b)const{return x*b.x+y*b.y+z*b.z;}
        float sq()const{return dot(*this);}
        float len()const{return sqrtf(sq());}
        P bound(float r)const{return sq()>r*r?*this*(r/len()):*this;}
    };
    static P read(const float* p){return {p[0],p[1],p[2]};}
    static float saturate(float x){return std::clamp(x,0.f,1.f);}
    static float approach(float t,float tau){return -expm1f(-t/tau);}
    static float seed(int i){return Orbit::hash(i+477);}
    static float norm(int i){return seed(i)+seed(i+9271)+seed(i+43219)-1.5f;}
    static constexpr int cells=212,grain=32,cloud=cells*grain,per=160,total=cloud+per*2;
    // Keep the slot map and vertex budget. A subset of the outer dust
    // moves in smaller independent neighbourhoods, even while two
    // stretches coexist. No slot changes ownership after startup.
    static constexpr int endTouch=88+3*10, priorEnd=128;
    static constexpr int primary=88, reserve=56;
    static constexpr int small=4, share=12, fringe=endTouch+reserve;
    static constexpr int freeCount=((cells-fringe)*grain+reserve*share)/small;
    static constexpr int moving=fringe+freeCount;
    static_assert(small==4 && grain%small==0 && share%small==0 && share<=grain-8);
    static int parcel(int n){
        const int i=n/grain;
        if(i>=fringe)return fringe+(n-fringe*grain)/small;
        if(i>=endTouch && n%grain>=8 && n%grain<8+share){
            const int offset=(i-endTouch)*share+(n%grain-8);
            return fringe+((cells-fringe)*grain+offset)/small;
        }
        return i;
    }
    // A pair of interleaved, lightly warped samples per volume cell.
    // Only the smallest parcels use it. Larger billows remain unconstrained.
    static constexpr int weave=6*11*7;
    static_assert(weave<=freeCount);
    struct Dust {P delta;float lum,width;};
    // A fixed subset gets a second, finer sample. Never duplicate the
    // fixed palm, finger silhouettes or on-joint registration witnesses.
    static constexpr int freeGrains=cloud-(endTouch-primary)*grain;
    static constexpr int nearFine=freeGrains/2;
    static_assert(nearFine==2912 && nearFine==FINE);
    struct Map {
        short fine[N]{};
        Dust lace[FINE]{};
        short id[N]{},index[total]{};
        Dust dust[cloud]{};
        Map(){
            int n=0;
            for(int t=0;t<N && n<total;t++){
                int i=(t*4051+137)&(N-1);
                if(i%4==2||i%8==3||Orbit::hash(i+191)<.196f)continue;
                id[i]=short(n+1);index[n++]=short(i);
            }
            // Fail closed if a future change exhausts the eligible set.
            if(n!=total)__builtin_trap();
            for(int i=0;i<cloud;i++){
                const float l=seed(72390+i);
                dust[i]={{norm(i),norm(i+5043),norm(i+13827)},.32f+.68f*l*l,.00216f+.00120f*seed(i+109756)};
            }
            // A small jittered tetrahedron decorrelates neighbours in
            // each parcel. Rotating the local basis prevents aligned rows.
            for(int i=0;i<cloud;i++){
                const int k=parcel(i);
                if(k<fringe)continue;
                const int m=i&3;
                if(k<fringe+weave){
                    const float side=(m&1)?.25f:-.25f;
                    dust[i].delta=P{.5f*(m-1.5f),side,side}+dust[i].delta*.077f;
                    continue;
                }
                const float x=(m&1)?1.f:-1.f;
                const float y=(m&2)?1.f:-1.f;
                const float z=x*y;
                const float a=6.283185f*seed(k+814),b=6.283185f*seed(k+139);
                const float q=sinf(a)*x+cosf(a)*y;
                const P delta={cosf(a)*x-sinf(a)*y,cosf(b)*q-sinf(b)*z,sinf(b)*q+cosf(b)*z};
                dust[i].delta=dust[i].delta*.17f+delta*.37f;
            }
            // Keep half of the free dust. Reserve the rest of the
            // vertex stream for light from the same material.
            int copies=0;
            for(int i=0;i<N;i++){
                int j=id[i]-1;
                if(j<0 || j>=cloud || core(parcel(j)) || (j&1))continue;
                const int slot=copies++;
                fine[i]=short(slot+1);
                const int u=i+183327;
                float t=seed(u+50121);
                // Independent offsets, not a scaled copy of the parent point.
                // The long and short axes cut across the loose clouds.
                auto& g=lace[slot];
                g.delta={norm(u),norm(u+5934),norm(u+38147)};
                g.lum=.32f+.53f*t*t;
                g.width=.00183f+.00088f*seed(u+73592);
            }
            if(copies!=nearFine)__builtin_trap();
            // Cancel the luminance bias of the irregular scatter only in
            // the innermost witness. The other layers stay irregular.
            for(int digit=0;digit<10;digit++){
                const int base=(88+digit)*grain;
                P mean{};float totalWeight=0;
                for(int j=0;j<grain;j++){
                    const Dust& g=dust[base+j];
                    const float w=g.lum*((j==7 || j==21)?.1f:1.f);
                    mean=mean+g.delta*w;totalWeight+=w;
                }
                mean=mean*(1.f/totalWeight);
                for(int j=0;j<grain;j++)dust[base+j].delta=dust[base+j].delta-mean;
            }
        }
    };
    static const Map& map(){static const Map m;return m;}
    struct Parcel {
        P p,v,rest,drift;float stirred=0;float material=0,light=0,scale=0,turn=0,heat=0;
        int link=-1;
        float returning=1.f;
        // Rendering only. The current neighbours define a loose ridge.
        // No cached trajectory or new constraint on the underlying mass.
        P ridge{},axis{};
        float weaveGain=0,colour=0;
        bool retained=false;
    } node[moving]{};
    struct Contact {
        P palm,tip[5],velocity;
        bool live=false,good[5]{};
        float force=0,press[5]{},arrival=0;
        P inward;
        // Only the neighbouring dust has inertia. Contact and note onset
        // continue to use the latest registered fingertip, never this field.
        struct Attraction { P at{}; float gain=0; P origin{},drag{}; } attraction[5]{};
        // A gentle bend can move dust locally without being a keystroke.
        // Read depth in the measured palm frame so a rigid hand moving
        // through space creates no extra finger pressure.
        struct Touch {
            float base=0;
            P shift{};
            bool ready=false;
        } touch[5]{};
        void pressField(const float* q,float dt){
            const float drift=approach(dt,.340f),smooth=approach(dt,.024f);
            for(int k=0;k<5;k++){
                auto& f=touch[k];
                P target{};
                if(!live || !good[k]){ f.ready=false;f.shift=f.shift*(1-smooth);continue; }
                const P root=read(q+15*(k+1)-(k?9:6));
                const P end=read(q+15*(k+1)-3);
                if(inward.sq()>.8f && validPoint(root) &&
                   validPoint(end) && (root-palm).sq()<.0256f){
                    const float z=(tip[k]*.78f+end*.22f-root).dot(inward);
                    if(!f.ready || std::abs(f.base-z)>.11f){
                        f.base=z;f.shift={};
                    }
                    f.ready=true;
                    f.base+=(z-f.base)*drift;
                    const float d=std::max(0.f,z-f.base-.0021f);
                    target=inward*(std::min(.0055f,d*1.30f)*(1.f-0.85f*press[k]));
                }else f.ready=false;
                f.shift=f.shift+(target-f.shift)*smooth;
            }
        }
        // A palm-sized exclusion layer and two swept segments per digit.
        // Pose is sampled once per hand; it is never fed back to recognition,
        // the contact witnesses, or the trajectory of a released galaxy.
        struct Surface {
            struct Segment {
                P a{},axis{};
                float inv=0;
                bool set(P from,P to){
                    a=from;axis=to-from;
                    float d=axis.sq();
                    if(!(d>.000009f && d<.0064f))return false;
                    inv=1.f/d;return true;
                }
                P gap(P p)const{
                    P off=p-a;
                    return off-axis*saturate(off.dot(axis)*inv);
                }
            };
            struct Digit {Segment first{},last{}; float gain=0;};
            Digit digit[5]{};
            P centre{},normal{},slide{};
            float gain=0;
        } surface;
        void sampleSurface(const float* q,float dt){
            auto& s=surface;
            const float release=expf(-dt*22.f),engage=approach(dt,.029f);
            if(!live || !(inward.sq()>.8f)){
                s.gain*=release;
                if(s.gain<.008f)s.gain=0;
                return;
            }
            if(s.gain==0 || (s.centre-palm).sq()>.0256f || s.normal.dot(inward)<.25f)
                s=Surface{};
            s.centre=palm;s.normal=inward;
            s.gain+=(1.f-s.gain)*engage;
            const P tangential=velocity-inward*velocity.dot(inward);
            const P carry=(tangential*.026f).bound(.006f);
            s.slide=s.slide+(carry-s.slide)*approach(dt,.026f);
            for(int k=0;k<5;++k){
                auto& d=s.digit[k];
                if(!good[k]){d.gain*=release;continue;}
                const int tipIndex=5*(k+1);
                const P root=read(q+3*(tipIndex-(k?3:2)));
                const P bend=read(q+3*(tipIndex-(k?2:1)));
                Surface::Segment first,last;
                if(!(validPoint(root) && validPoint(bend) && (root-palm).sq()<.020f &&
                     (bend-palm).sq()<.031f && first.set(root,bend) && last.set(bend,tip[k]))){
                    d.gain*=release;continue;
                }
                d.first=first;d.last=last;d.gain+=(1.f-d.gain)*engage;
            }
        }
        // Unlike attraction at a fingertip, the shaft displaces material
        // radially. Adjacent fingers leave a low-pressure channel between them.
        // Smooth kernels reach zero before the spatial rejection boundary.
        P deflect(P p,float& sheen)const{
            const auto& s=surface;
            if(s.gain<=0)return {};
            const P off=p-s.centre;
            const float rho=off.sq();
            if(rho>=.046225f)return {};
            const float h=off.dot(s.normal);
            const float zone=saturate(1.f-rho*184.f-h*h*455.f);
            const float weight=zone*zone;
            const float signedDepth=h/sqrtf(.000025f+h*h);
            P delta=(s.normal*(.0135f*signedDepth)+s.slide*.82f)*weight;
            float light=weight*.28f;
            for(int k=0;k<5;++k){
                const auto& d=s.digit[k];
                if(d.gain<.01f)continue;
                const P one=d.first.gap(p),two=d.last.gap(p);
                const P gap=one.sq()<two.sq()?one:two;
                const float dist=gap.sq();
                const float x=1.f-dist*2000.f;
                if(x<=0)continue;
                const float w=x*x*d.gain;
                // Relative motion shears the current without another emitter.
                const P flow=attraction[k].drag*.32f+s.slide*.43f;
                delta=delta+(gap*(.0095f/sqrtf(.000009f+dist))+flow)*w;
                light=std::max(light,w*(.48f+flow.len()*36.f));
            }
            sheen=std::max(sheen,s.gain*light);
            return delta*s.gain;
        }
        bool active=false;
        // Small involuntary motion should not tow distant material.
        // Nothing downstream of this anchor locates a fingertip or strike.
        P wakeAnchor{};
        bool resting=false;
        void advanceField(float dt){
            if(!live)resting=false;
            else{
                if(!resting)wakeAnchor=palm;
                resting=true;
                const P motion=palm-wakeAnchor;
                const float still=1.f-saturate(force*4.f+std::max(0.f,motion.len()-.010f)*50.f);
                wakeAnchor=palm-motion.bound(.011f)*still;
            }
            const float follow=approach(dt,.023f),enter=approach(dt,.041f);
            const float decay=expf(-dt*20.f);
            const float drift=approach(dt,.170f);
            active=false;
            for(int k=0;k<5;k++){
                auto& a=attraction[k];
                if(live && good[k]){
                    const P gap=tip[k]-a.at;
                    // A discontinuous reacquisition cannot drag the old
                    // influence across the visible space to the new sample.
                    if(a.gain==0 || gap.sq()>.027f)a={tip[k],0,tip[k],{}};
                    else a.at=a.at+(gap*follow).bound(dt*.91f);
                    // Tangential motion otherwise cancels as particles cross
                    // neighbouring fingers. Couple them to a short segment
                    // of the real gesture, preserving the same grain IDs.
                    const P step=(a.at-a.origin).bound(.042f);
                    a.origin=a.at-step*(1-drift);
                    const float d=step.len();
                    const P target=step*std::max(0.f,1.f-.0020f/std::max(.0020f,d));
                    a.drag=a.drag+((target.bound(.014f)-a.drag)*follow).bound(dt*.39f);
                    a.gain+=(1-a.gain)*enter;
                }else{
                    a.drag=a.drag*decay;a.gain*=decay;
                    if(a.gain<.015f)a=Attraction{};
                }
                active|=a.gain>0;
            }
        }
    } hand[2]{};
    // Blend the influence of neighbouring fingers continuously so the
    // same grain can pass between them. Preserve the same slot identity.
    P gather(P p)const{
        constexpr float restWeight=.43f;
        P displacement{},pressure{},carry{};float dragWeight=.24f;
        float sum=restWeight;
        const float radial=saturate(((p-eye).sq()-.11f)*3.6f);
        const float inverse=125.f-radial*14.00f;
        for(const auto& h:hand){
            if(!h.active || (h.palm-p).sq()>=.16f)continue;
            for(int k=0;k<5;k++){
                const auto& a=h.attraction[k];
                if(a.gain<=0)continue;
                const P gap=a.at-p;
                const float r=1.f-gap.sq()*inverse;
                if(r<=0)continue;
                const float local=1.f-gap.sq()*260.0f;
                if(local>0)pressure=pressure+h.touch[k].shift*(local*local*a.gain);
                const float w=r*r*r;
                // The footprint fades around the path, not across the room.
                float u=saturate(1.f-(gap-a.drag*.60f).sq()*184.f);
                u*=u*a.gain;
                carry=carry+a.drag*u;dragWeight+=u;
                displacement=displacement+gap*(w*a.gain);
                sum+=w*(.64f+.36f*a.gain);
            }
        }
        if(sum<=restWeight)return p;
        // Limit convergence and flex separately, even when hands overlap.
        // The angular limit keeps near-eye motion smaller.
        const float distance=(p-eye).len();
        return p+(displacement*(.88f/sum)).bound(std::min(distance*.037f,.014f+radial*0.0060f))
              +pressure.bound(std::min(distance*.014f,.0055f))
              +(carry*(.87f/dragWeight)).bound(std::min(distance*.030f,.0135f));
    }
    // Short world-space pressure waves, not an emitter. A lift or second
    // note must not teleport the old impulse onto the new finger position.
    struct Stroke {
        P at,axis,across;float life,attack,spacing;
    };
    static constexpr int maxStrokes=12;
    Stroke stroke[maxStrokes]{};
    int sounding=0;
    P eye,origin,mid,span,catchMid,peakMid;
    // Yaw and pitch define the *frame* for unused matter, never the pulse.
    struct Basis {
        P right{1,0,0},up{0,1,0},back{0,0,1};
        P local(P v)const{return right*v.x+up*v.y+back*v.z;}
        bool load(const float* e){
            const float x=e[12],y=e[13],z=e[14],w=e[15];
            const float n=x*x+y*y+z*z+w*w;
            if(n<.995f||n>1.005f)return false;
            const float k=2/n;
            right={1-k*(y*y+z*z),k*(x*y+w*z),k*(x*z-w*y)};
            up={k*(x*y-w*z),1-k*(x*x+z*z),k*(y*z+w*x)};
            back={k*(x*z+w*y),k*(y*z-w*x),1-k*(x*x+y*y)};
            return true;
        }
    } view{},caught{};
    float palms=0,available=0;
    float shapeTime=0,apartTime=0,closedPeak=0;
    P graspAxis{};
    // The three ten-digit layers use the original contact indices.
    static float backWeight(int layer){return layer==0?0.f:layer==1?.16f:.59f;}
    static bool core(int i){return i>=88&&i<endTouch;}
    static int digit(int i){return ((i-88)>>1)%5;}
    bool initialized=false,armed=false,pulling=false,spent=false,started=false,lifted=false;
    float strength=0,glow=0,angle=0,pace=0;
    // Carry seven overlapping portions of the midrange along the same
    // gathered material. This is spectral balance, not pitch tracking.
    float overtone[7]{},midFloor=0;
    float shade(float material)const{
        const float q=saturate(material+.5f)*6.f;
        const int i=std::min(5,int(q));
        const float f=q-i;
        float local=overtone[i]+(overtone[i+1]-overtone[i])*f;
        return std::clamp(2.65f*(local-midFloor),-.75f,1.f);
    }
    float visibility=0,lost=0,age=0,openFloor=1,initial=0,maximum=0,stay=0,quiet=0;
    float mark=0,elapsed=0,low=0,body=0,air=0,pulse=0,energy=0,phase=0,ever=0;
    int live=0;
    // Two independent pieces of the existing dust can remember a pull.
    // Leave the smaller parcels free when both pieces are held in memory.
    struct Remnant {
        P origin{},mid{},span{};
        Basis basis{};
        float mark=0,age=0,strength=0;
    } other{};
    static_assert(endTouch+reserve<cells && reserve<=primary);
    bool second=false;
    static int startOf(bool alt){return alt?endTouch:0;}
    static int countOf(bool alt){return alt?reserve:primary;}
    static float weight(float amplitude,float seconds){
        return amplitude*(1.f-easeBloom((seconds-13.f)/8.f));
    }
    static void fade(float& level,float& seconds,float dt,float energy){
        if(level<=0)return;
        seconds+=dt;
        level*=expf(-dt*(.059f+.042f*energy));
        if(seconds>=21.f)level=0;
    }
    float overlap(bool alt,P point)const{
        // Integrate the density inside a palm-sized neighbourhood. One
        // stray grain does not select the entire cloud on another side.
        float q=0;
        for(int i=startOf(alt);i<startOf(alt)+countOf(alt);i++){
            if(!node[i].retained)continue;
            const float a=saturate(1.f-(node[i].p-point).sq()*24.f);
            q+=a*a;
        }
        return q/countOf(alt);
    }
    void choose(P unit){
        const float a=weight(mark,age), b=weight(other.mark,other.age);
        const float here=a>.035f?overlap(second,catchMid):0;
        const float there=b>.035f?overlap(!second,catchMid):0;
        const bool again=std::max(here,there)>.058f;
        // On a third, unrelated pull, recycle only the older material.
        const bool rotate=again ? there>here :
            (a>.035f && (b<=.035f || other.age>age)) || (a<=.035f && b<=.035f && second);
        if(rotate){
            std::swap(other.origin,origin);std::swap(other.mid,mid);
            std::swap(other.span,span);std::swap(other.basis,caught);
            std::swap(other.mark,mark);std::swap(other.age,age);
            std::swap(other.strength,strength);
            second=!second;
        }
        const int first=startOf(second),count=countOf(second);
        for(int i=first;i<first+count;i++)node[i].link=-1;
        // On recapture the hands may have brushed right through the old
        // centre. Keep its intrinsic order, even if the user rotates it.
        if(again)return;
        // Assign initial order only once. Blend projection and rank for
        // continuity along the whole span, preserving density variations.
        float projection[primary];int index[primary];
        for(int j=0;j<count;j++){
            projection[j]=(node[first+j].p-catchMid).dot(unit);
            index[j]=j;
        }
        std::sort(index,index+count,[&](int i,int j){
            return projection[i]==projection[j]?i<j:projection[i]<projection[j];
        });
        const float lo=projection[index[count/10]],hi=projection[index[count-1-count/10]];
        const float centre=.5f*(lo+hi),scale=1.f/std::max(.05f,hi-lo);
        for(int j=0;j<count;j++){
            const int i=index[j];
            const float order=float(j)/(count-1)-.5f;
            const float bias=std::clamp((projection[i]-centre)*scale,-.5f,.5f);
            node[first+i].material=.73f*order+.27f*bias;
        }
    }
    static bool validPoint(P p){return p.sq()>.000001f && p.sq()<2500.f;}
    // One physical validity test for all three paths: worker contact,
    // late mesh correction and joint outlines. The displacement of a whole
    // hand depends on sample cadence. A lone stretching bone does not.
    static bool pad(const float* joints,int k,P palm,P tip){
        if(!validPoint(tip)||(tip-palm).sq()>.235f*.235f)return false;
        const P distal=read(joints+15*(k+1)-3);
        if(validPoint(distal)&&(distal-tip).sq()>.065f*.065f)return false;
        const P base=read(joints+15*(k+1)-(k?9:6));
        return !validPoint(base)||(base-tip).sq()<=.135f*.135f;
    }
    static bool inReach(P palm,P head){
        const P rel=palm-head;
        return validPoint(palm) && rel.sq()>=.0144f && rel.sq()<=1.37f &&
            rel.y>=-.79f && rel.y<1.02f;
    }
    // An HMD callback may age on the UI thread before the short native
    // grace period begins. Carry its age through both. Dim only the space
    // the viewer might have moved into, without predicting a hand position.
    float eyeAge=0,nearLimit=.128f;
    static float clearance(float seconds){
        return .128f+std::clamp(seconds*.92f,0.f,.24f);
    }
    void reset(){
        eyeAge=0;nearLimit=.128f;
        initialized=armed=pulling=spent=started=lifted=false;
        std::fill_n(overtone,7,0.f);midFloor=0;
        strength=glow=pace=visibility=mark=lost=stay=ever=energy=pulse=quiet=low=body=air=0;live=sounding=0;
        hand[0]=hand[1]=Contact{};palms=available=shapeTime=apartTime=0;view=Basis{};caught=view;
        other={};second=false;age=0;
    }
    void suspend(){
        if(pulling)release();
        started=lifted=armed=false;shapeTime=apartTime=0;live=sounding=0;hand[0]=hand[1]=Contact{};
    }
    void fill(){
        origin=eye;
        for(int i=0;i<moving;i++){
            auto& a=node[i];a=Parcel{};
            // Each layer spans the reachable volume. Neighbouring layers
            // are offset, with jitter, so a lattice does not read on screen.
            // Contact-only slots stay invisible until the corresponding hand
            // is observed. Never teleport bright distant points onto fingers.
            if(i>=fringe && i<fringe+weave){
                const int k=i-fringe;
                const float x=(float(k%6)-2.5f)*.126f;
                const float y=(float(k/6%11)-5.f)*.062f-.093f;
                const float z=(float(k/66)-3.f)*.063f;
                a.rest={x+.005f*sinf(16.f*y+10.f*z),y+.005f*cosf(13.f*x+20.f*z),z-.427f+.005f*sinf(17.f*x-9.f*y)};
            }else if(i>=fringe){
                // Stratify inside the binocular, arm-reachable frustum.
                // Keep depth layers irregular as the music carries them.
                const int k=i-fringe;
                const float x=2.f*fmodf(.819172513f*k+.397f,1.f)-1.f;
                const float y=2.f*fmodf(.671043606f*k+.141f,1.f)-1.f;
                const float depth=.232f+.422f*fmodf(.549700478f*k+.243f,1.f);
                a.rest={x*std::min(.356f,depth*1.04f),-.034f+y*std::min(.330f,depth*1.02f),-depth};
            }else if(i>=endTouch && i<priorEnd){
                // A low-discrepancy fill breaks up gaps between the depth layers.
                const int k=i-endTouch;
                const float x=fmodf(.75487767f*k+.171f,1.f)-.5f;
                const float y=fmodf(.56984029f*k+.333f,1.f)-.5f;
                const float depth=.28f+.49f*fmodf(.381966f*k+.137f,1.f);
                a.rest={x*(.36f+.55f*depth),-.027f+y*.51f,-depth};
            }else if(!core(i)){
                const int j=i<88?i:i-(priorEnd-88);
                const int cell=(j*41+19)%144;
                const int layer=cell/36;
                const float depth=.302f+.128f*layer+.042f*norm(i+671);
                const float x=cell%6-2.5f+.38f*norm(i+584)+.33f*((layer&1)-.5f);
                const float y=(cell/6)%6-2.5f+.35f*norm(i+762)-.33f*((layer>>1)-.5f);
                a.rest={x*(.088f+.058f*depth),-.012f+y*(.071f+.052f*depth),-depth};
            }
            a.p=origin+view.local(a.rest);
            a.turn=seed(i+8886)*6.283185f;
        }
        initialized=true;
    }
    void release(){
        pulling=false;armed=false;spent=true;lifted=true;age=0;
        mark=saturate((maximum-initial)*3.8f);
        if(mark<.18f)mark=0;
        // Only a local neighbourhood and parcel momentum survive the release.
        // Never replay a hand path, pin an endpoint, or restore a saved mesh.
        const int first=startOf(second),end=first+countOf(second);
        for(int i=first;i<end;i++){
            auto& n=node[i];n.link=-1;
            float best=.21f;
            for(int j=first;j<end;j++){
                float delta=node[j].material-n.material;
                if(delta<=.0002f||delta>=best)continue;
                best=delta;n.link=j;
            }
            n.v=n.v.bound(.12f);
        }
    }
    // The piano and conductor agree on the ONE way to hand over to a duet.
    // Only a mutually facing, close pair can begin. Once caught, the two
    // hands may separate well beyond the initial span without dropping it.
    static bool joined(const PlayingHand& l,const PlayingHand& r){
        if(!l.shapeKnown()||!r.shapeKnown())return false;
        const P v={r.x-l.x,r.y-l.y,r.z-l.z};
        const float d=v.len();
        return d>.028f&&d<.182f&&l.faces(v.x,v.y,v.z)>.67f*d&&
               r.faces(-v.x,-v.y,-v.z)>.67f*d;
    }
    void grip(float dt,const PlayingHand& l,const PlayingHand& r){
        started=lifted=false;
        if(live!=2){
            lost+=dt;
            if(lost>(armed&&!pulling?.17f:.074f)){if(pulling)release();armed=false;shapeTime=apartTime=0;}
            if(lost>.29f)spent=false;
            return;
        }
        lost=0;
        const P center=(hand[0].palm+hand[1].palm)*.5f, axis=hand[1].palm-hand[0].palm;
        // A lost knuckle is not a closed fist. A single invalid frame
        // must not lower the opening reference or release a stretched shape.
        const bool aperture=l.apertureKnown()&&r.apertureKnown()&&l.shapeKnown()&&r.shapeKnown();
        const float bend=aperture?.5f*(l.curvature()+r.curvature()):0.f;
        const float d=axis.len(),opened=aperture?.5f*(l.open+r.open):1.f;
        if(d<.038f && armed && !pulling && center.y>=eye.y-.65f)return;
        if(d<.038f||d>1.35f || center.y<eye.y-.65f){
            shapeTime=apartTime=0;
            if(pulling)release();
            armed=false;return;
        }
        if(!pulling){
            // Require an actual return of both hands to rearm a second pull.
            if(d<.331f && d<maximum-.052f)spent=false;
            const P unit=axis*(1.f/d);
            const bool toward=l.faces(unit.x,unit.y,unit.z)>.64f &&
                              r.faces(-unit.x,-unit.y,-unit.z)>.64f;
            if(!armed&&!joined(l,r)){
                shapeTime=apartTime=0;return;
            }
            const bool curved=armed && l.cupping() && r.cupping();
            if(spent || unit.dot(view.right)<-.25f || d>.49f ||
               (armed && unit.dot(graspAxis)<.67f)){
                armed=false;shapeTime=apartTime=0;return;
            }
            if(d<.35f && (curved || toward)){
                shapeTime=std::min(.17f,shapeTime+dt);
                apartTime=0;
            }else if(!curved && !toward){
                apartTime+=dt;
                if(apartTime>.088f){shapeTime=0;armed=false;}
            }
            if(shapeTime<=0)return;
            if(d<.35f && (!armed||d<initial)){
                graspAxis=unit;
                armed=true;initial=d;catchMid=center;openFloor=opened;stay=0;
            }
            if(!armed)return;
            if((center-catchMid).sq()>.072f){armed=false;shapeTime=apartTime=0;return;}
            openFloor=std::min(openFloor,opened);
            if(d-initial<.062f || shapeTime<.060f || (!curved&&!toward))return;
            shapeTime=apartTime=0;
            choose(unit);
            caught=view;origin=eye;closedPeak=bend;
            pulling=started=true;mark=age=0;maximum=d;peakMid=mid=center;span=axis;
        }
        if(d>maximum){maximum=d;peakMid=center;}
        openFloor=std::min(openFloor,opened);
        const float since=maximum-initial;
        closedPeak=std::max(closedPeak,bend);
        const bool uncurled=closedPeak>.29f && bend<.19f && closedPeak-bend>.20f;
        const bool openedUp=aperture && (opened-openFloor>.15f || uncurled) && since>.061f;
        const bool dropping=center.y<peakMid.y-.084f && since>.14f;
        const bool relaxing=d<maximum-.079f && since>.12f;
        // A stationary cup is still holding the matter. Only time out a
        // motionless pair without clear finger evidence (e.g. flat palms).
        const bool holding=aperture && bend>.27f && !uncurled;
        stay=(!holding && l.move+r.move<.13f)?stay+dt:0;
        if(openedUp||dropping||relaxing||stay>1.05f){
            release();return;
        }
        mid=center;span=axis;
    }
    // World input and the 6.0 sample are immutable for the parallel draw.
    void advance(float dt,const float* e,P head,const PlayingHand& l,const PlayingHand& r,
                 const float* bins,const float* xyz,bool playing=false){
        if(!e||e[11]<.5f){reset();return;}
        eye=head;live=0;
        int keep=0;
        for(int k=0;k<sounding;k++){
            stroke[k].life-=dt*4.5f;
            if(stroke[k].life>0)stroke[keep++]=stroke[k];
        }
        sounding=keep;
        if(e[23]>.5f){
            view.load(e);
            eyeAge=std::max(0.f,e[23]-1.f);
        }else eyeAge+=dt;
        nearLimit=clearance(eyeAge);
        for(int j=0;j<2;j++){
            auto& a=hand[j];auto& h=j?r:l;
            const float* q=e+32+j*80+2;
            a.live=false;
            if(!h.valid){a.arrival=std::max(0.f,a.arrival-dt*8); continue;}
            a.palm={h.x,h.y,h.z};
            if(!inReach(a.palm,eye))continue;
            a.velocity=P{h.vx,h.vy,h.vz}.bound(1.55f);
            a.live=true;live++;a.force=h.move;
            a.inward={h.faces(1,0,0),h.faces(0,1,0),h.faces(0,0,1)};
            a.arrival+=(1-a.arrival)*approach(dt,.046f);
            for(int k=0;k<5;k++){
                auto p=read(q+15*(k+1));
                a.good[k]=pad(q,k,a.palm,p);
                a.tip[k]=a.good[k]?p:a.palm;
                a.press[k]=h.tap[k];
                if(a.good[k] && (h.strikes&(1u<<k)) && a.inward.sq()>.8f){
                    if(sounding==maxStrokes){
                        for(int i=1;i<sounding;i++)stroke[i-1]=stroke[i];
                        --sounding;
                    }
                    const P span=read(q+22*3)-read(q+7*3);
                    const P across=span*(1.f/std::max(span.len(),.008f));
                    const float pitch=std::clamp(span.len()/3.f,.017f,.030f);
                    stroke[sounding++]={p,a.inward,across,1.f,a.press[k],pitch};
                }
            }
        }
        for(int j=0;j<2;j++){
            hand[j].pressField(e+32+j*80+2,dt);
            hand[j].advanceField(dt);
            hand[j].sampleSurface(e+32+j*80+2,dt);
        }
        if(!initialized && !live && e[23]<.5f)return;
        if(!initialized)fill();
        if(playing&&!pulling){
            armed=started=lifted=false;shapeTime=apartTime=0;
        }else grip(dt,l,r);
        ever=live?0.f:ever+dt;
        fade(mark,age,dt,energy);
        fade(other.mark,other.age,dt,energy);
        palms+=((live||ever<.6f||mark>.10f||other.mark>.10f?1.f:0.f)-palms)*approach(dt,live?.062f:.52f);
        available=std::min(1.f,available+dt*2.7f);
        visibility=live?1.f:std::max(palms,available);
        if(ever>4.f && mark==0 && !live && !pulling){
            armed=spent=false;strength=0;age=0;initial=maximum=0;span={};mid={};
        }
        // Music specifies shear, local curl and energy, including after release.
        // Use the measured spectral channels, not a timer or a song ID.
        float bass=0,midrange=0,high=0;
        if(e[10]>.5f){
            for(int k=0;k<8;k++)bass+=bins[k];
            for(int k=8;k<22;k++)midrange+=bins[k];
            for(int k=22;k<32;k++)high+=bins[k];
        }
        float raw[7]{};
        if(e[10]>.5f)for(int j=0;j<7;j++)raw[j]=.5f*(saturate(bins[8+2*j])+saturate(bins[9+2*j]));
        midFloor=0;
        for(int j=0;j<7;j++){
            const float goal=.58f*raw[j]+.21f*(raw[std::max(0,j-1)]+raw[std::min(6,j+1)]);
            overtone[j]+=(goal-overtone[j])*approach(dt,goal>overtone[j]?.079f:.34f);
            midFloor+=overtone[j]/7;
        }
        low+=(saturate(.125f*bass)-low)*approach(dt,.125f);
        body+=(saturate(midrange/14.f)-body)*approach(dt,.18f);
        air+=(saturate(.10f*high)-air)*approach(dt,.092f);
        float attack=e[10]>.5f?saturate(bins[35]):0;
        pulse=std::max(attack,pulse*expf(-dt/.16f));
        energy=saturate(.41f*low+.48f*body+.34f*air);
        phase+=dt*(.33f+low*.53f+1.15f*body+.24f*air);
        elapsed+=dt;
        // When the last palm disappears, ramp back to the flow instead
        // of accelerating the 48 guided parcels home on the very next frame.
        // This changes no joint pose, hit, grip or released strand.
        const bool justLost=!live && (hand[0].active || hand[1].active);
        const float returnFlow=justLost ? .08f+.92f*easeBloom(ever/.20f) : 1.f;
        const float decay=expf(-dt*2.25f);
        const float pull=approach(dt,.023f), hold=approach(dt,.041f);
        const float after=weight(mark,age),echo=weight(other.mark,other.age);
        other.strength+=(echo-other.strength)*approach(dt,.28f);
        strength+=( (pulling?saturate((maximum-initial)*3.5f):after)-strength)*approach(dt,.28f);
        // Envelope drives a bending wave perpendicular to the actual pull.
        // No global axis or target geometry. Silence contributes no wave.
        auto across=[](const Basis& b,P axis){
            return (b.up*axis.dot(b.right)-b.right*axis.dot(b.up))*(1.f/std::max(.12f,axis.len()));
        };
        const P normal=across(caught,span),oldNormal=across(other.basis,other.span);
        pace+=(body-low-pace)*approach(dt,.55f);
        angle+=dt*(.29f+.61f*low+.83f*body);
        glow+=(energy-glow)*approach(dt,.56f);
        for(int i=0;i<moving;i++){
            auto& n=node[i];
            const auto* sample=xyz+4*((i*67+613)&(N-1));
            const float zoom=.082f/std::max(1.5f,sample[2]);
            const float a=n.turn*.24f+n.material*4.91f;
            float u=sinf(phase+a),v=cosf(.73f*phase+n.turn*.53f-3.3f*n.material);
            float crest=sinf(n.material*7.8f-angle+.14f*n.turn);
            const bool field=i>=endTouch && i<endTouch+reserve;
            const bool selected=second?field:i<primary;
            const bool old=second?i<primary:field;
            const bool held=selected&&pulling;
            const float memory=selected?after:(old?echo:0.f);
            // Allow individual parcels to rejoin the music gradually. A
            // shared stop time made oblique views brighten all at once.
            const float keep=memory*easeBloom((memory-.012f-.17f*seed(i+9931))*14.f);
            const float lineage=selected?strength:(old?other.strength:0.f);
            const bool traced=held || keep>.005f;
            const Basis& frame=old?other.basis:caught;
            float thread=saturate(1.f-1.65f*std::abs(n.material))*lineage;
            const float bias=traced?shade(n.material):0.f;
            const float free=traced&&!held?easeBloom((old?other.age:age)*1.25f):0.f;
            const float curve=(.19f*pace+.13f*glow)*crest+.048f*u*body;
            // The measured hand span remains sovereign. After let-go
            // redistribute the force over the surviving neighbourhood.
            const float energyHere=.90f+.34f*bias+.17f*v;
            const P shear=(old?oldNormal:normal)*(curve*(1.f+free*(energyHere-1.f))+
               free*.055f*bias*(.64f+.36f*u));
            P drift={v*.045f+sample[0]*zoom,u*(.019f+.063f*body)+sample[1]*zoom,
                     .041f*v-.021f*u*low};
            if(i>=fringe)drift=drift*(i<fringe+weave?.105f:.46f);
            drift=(traced?frame:view).local(drift);
            n.drift=(i<primary||traced||(field&&lineage>.005f))?n.drift+(drift-n.drift)*approach(dt,.058f):drift;
            const P desired=view.local(n.rest);
            P home=eye+desired+drift;
            if(i>=fringe && i<fringe+weave){
                // Spread the small free neighbourhoods across the binocular cone.
                float depth=-n.rest.z;
                float fit=std::clamp((depth-.19f)*5.f,0.f,1.f);
                home=home+view.up*(.044f*(1-fit))+view.right*(n.rest.x*(-.226f)*(1-fit));
            }
            if(i>=fringe){
                // Bias the reachable volume towards gravity as pitch changes
                // while still respecting the orientation of the view.
                const float lift=std::clamp(view.back.y,-.55f,.55f);
                home=home+view.up*(-n.rest.z*lift*(i<fringe+weave?.28f:.48f));
            }
            if(keep>.005f)home=(old?other.origin:origin)+frame.local(n.rest)+drift;
            // Only re-seed an unseen vacancy. Never drag a released shape with the viewer.
            if(!core(i) && !traced && (n.p-eye).dot(view.back)>.01f){
                n.p=home;n.v={};
                // Expiring behind the viewer must not respawn the whole
                // ribbon in front at once. Stagger its unseen restoration.
                n.returning=n.retained?-11.4f*seed(i+7133):0;
            }
            n.retained=traced;

            float hot=0;
            if(held){
                P scatter=caught.local(n.rest-P{0,-.018f,-.44f});
                // Keep the outermost material in contact with a hand.
                const float reach=1.f-easeBloom((std::abs(n.material)-.25f)*4.f);
                const float cord=n.material*(.80f+.80f*n.material*n.material);
                P target=mid+span*cord+(scatter*(.143f-.077f*thread)+drift*.29f+shear*.28f)*(.35f+.65f*reach);
                n.v=(target-n.p).bound(.04f)*2.7f;
                const float elastic=saturate((std::abs(n.material)-.23f)*3.3f);
                // Contact cores answer immediately. The surrounding mass travels
                // continuously to the strand. Never collapse an entire volume
                // into two hands in a single frame.
                float speed=std::clamp((n.p-eye).len()*2.95f,.38f,1.52f);
                P delta=(target-n.p)*(pull+(1-pull)*elastic);
                n.p=n.p+delta.bound(dt*speed);
                hot=.56f+.26f*u;
            }else{
                P push=(home-n.p)*(.52f*(1-keep)*(1-keep)+.014f);
                if(keep>.005f){
                    // Rotate the *current* cloud by a local gradient. Scatter
                    // survives, links stretch and can dissolve. No fixed path.
                    P off=n.p-(old?other.mid:mid);
                    push=push+shear*(.95f*keep);
                    push=push+P{-.035f*off.y*u,.044f*off.x*v,.02f*u}*keep+
                        P{.019f*v*body,.057f*body*u+.023f*air*v,-.046f*low*v}*keep;
                    if(n.link>=0){
                        P edge=node[n.link].p-n.p;
                        if(edge.sq()<.041f)push=push+edge*(keep*.125f);
                        else n.link=-1;
                    }
                    hot=keep*(.24f+.21f*u+.16f*body);
                }else if(!pulling || old){
                    n.v=n.v+(home-n.p)*(.66f*dt);
                }
                n.v=(n.v*decay+push*dt).bound(.27f);
                n.p=n.p+n.v*dt;
                int j=i&1;
                if(!hand[j].live)j=1-j;
                if(i<48 && hand[0].live && hand[1].live) {
                    const auto da=(hand[0].palm-n.p).sq(),db=(hand[1].palm-n.p).sq();
                    if(std::abs(da-db)>.005f)j=da<db?0:1;
                }
                const auto& h=hand[j];
                if(core(i) && hand[i&1].live) {
                    const auto& owner=hand[i&1];
                    int k=digit(i),layer=(i-88)/10;
                    const P contact=owner.good[k]?owner.tip[k]:owner.palm;
                    // Match the actual moving finger. Only the material's
                    // relative orbit has inertia. The outer layers reach
                    // the knuckle and palm instead of chasing a wrist.
                    const float back=backWeight(layer);
                    n.p=contact+(owner.palm-contact)*back+
                        view.local(P{.008f*u,.007f*v,.004f*crest})*(.56f*layer);
                    hot=.60f+.35f*owner.force;
                }else if(h.live && i<48 && !pulling && !traced){
                    P offset=view.local(n.rest-P{0,-.018f,-.44f});
                    const float far=easeBloom(((h.palm-n.p).len()-.055f)*11.f);
                    const P guidePalm=h.palm+(h.wakeAnchor-h.palm)*far;
                    const P dest=guidePalm+offset*.56f+drift*.33f;
                    // When hands appear, keep faraway dust in place. Brush only
                    // local matter, without any delay on the fingertips.
                    const float brush=saturate((.51f-(guidePalm-n.p).len())*4.5f);
                    const float speed=std::clamp((n.p-eye).len()*1.12f,.18f,.77f);
                    const P guide=(dest-n.p)*hold+h.velocity*(dt*(1-hold)*(1-far+far*saturate(h.force*4.f)));
                    n.p=n.p+guide.bound(dt*speed)*brush+(home-n.p)*(dt*.53f*(1-brush));
                    hot=brush*(.40f+.31f*h.force);
                }else if(!core(i) && !traced){
                    // Near material stays put at rest and flows around a
                    // passing hand. It repopulates space as the user turns.
                    // Large turns follow an arc to avoid cutting through
                    // the eyes. Bound visual speed more tightly up close.
                    // Small local motions and wakes recover more slowly.
                    const float d=(n.p-home).sq();
                    const float relax=i>=fringe && i<fringe+weave ? .041f+.37f*expf(-455.f*d) : i>=fringe ? .069f+.52f*expf(-108.f*d)
                                                : .086f+1.36f*expf(-55.f*d);
                    const P axis=n.p-eye;
                    const float radius=axis.len();
                    const float cap=std::clamp(radius*3.28f,.70f,1.84f);
                    const float a=approach(dt,relax+.21f*n.stirred);
                    P offset=axis+(home-n.p)*a;
                    if(d>.01f){
                        const float arc=saturate((d-.01f)*10.f);
                        const float target=radius+a*((home-eye).len()-radius);
                        offset=offset*(1.f+arc*(target/std::max(.01f,offset.len())-1.f));
                    }
                    const float speed=i<48 ? cap*returnFlow : cap;
                    n.p=n.p+(offset-axis).bound(dt*speed);
                }
            }
            // A moving palm parts *existing* free material. It can be
            // touched before and after the hand passes. Opposite approaches
            // leave opposite displacements. Bass gives the wake inertia;
            // higher sustained energy opens it sideways. No emitter.
            n.stirred*=expf(-dt*(1.75f+.87f*air));
            if(!core(i) && !held){
                for(const auto& h:hand)if(h.live && h.force>.02f){
                    const P to=n.p-h.palm;
                    // A brush moves the edge of a released cloud. Its
                    // inertia keeps a passing palm from towing the whole.
                    const float influence=saturate(1-to.sq()*(14.8f+keep*26.f));
                    if(influence<=0)continue;
                    const P w=h.velocity;
                    const float drive=influence*influence*h.force*(1.f-.62f*keep);
                    // The strong wake forms behind the palm. Pushing
                    // equally ahead of it swept the chosen grains away
                    // before the fingers could reach them.
                    const float along=to.dot(w);
                    // A released strand already has a specific place and shape.
                    // Let a passing hand brush it aside in either direction,
                    // keeping a second deliberate pull visibly distinct.
                    const float wake=traced?7.70f:.68f+7.02f*easeBloom(-along*45.f);
                    const P outward=to-w*(along/(.013f+w.sq()));
                    n.v=(n.v+(w*(.94f+.60f*low)+outward*(1.11f+1.6f*body))*
                            (dt*wake*drive)).bound(.51f);
                    n.stirred=std::max(n.stirred,drive);
                }
            }
            // Bias only nearby material. A fast finger can stir a resting
            // galaxy again without replacing its strain with a new pose.
            for(const auto& h:hand)if(h.live){
                P d=n.p-h.palm;
                if(d.sq()>.084f)continue;
                for(int k=0;k<5;k++)if(h.good[k]){
                    P gap=n.p-h.tip[k];
                    float q=1.f-gap.sq()*61.f;
                    if(q<=0)continue;
                    // The hand reference layers retain their original light
                    // through the near fade. Only free grains need less push.
                    const float rest=core(i)?.15f:.10f;
                    const float f=q*q*(rest+h.press[k]+.16f*h.force);
                    n.v=n.v+(gap*.52f+h.inward*(.28f*h.press[k])-view.back*.056f+h.velocity*.10f)*(dt*f*3.2f);
                    hot+=.42f*f;
                }
            }
            // Radial fade in draw() protects near vision without moving the material.
            if(n.returning<0 && live){
                for(const auto& h:hand)if(h.live && (n.p-h.palm).sq()<.052f)n.returning=0;
                if(held)n.returning=0;
            }
            n.returning=std::min(1.f,n.returning+dt*5.8f);
            n.heat=saturate(hot);
            n.light=(.19f+.17f*energy+.15f*body*u+.10f*air*v+.22f*n.heat+.065f*pulse)*
                    (.84f+.20f*seed(i+236));
            if(i<primary||traced)n.light*=1.f+thread*(.58f+.62f*(1+crest)*glow);
            // As the second gathering narrows, concentrate its rim. The
            // surrounding parcels remain present and keep their velocity.
            if(field)n.light*=1.f+.24f*lineage;
            float radius;
            if(core(i))radius=.018f+.0125f*((i-primary)/10);
            else if(i>=fringe)radius=.071f;
            else if(i>=endTouch && !traced)radius=.108f;
            else radius=(.074f+.035f*(1-palms))*(1-.49f*thread-(field?.11f*lineage:0.f));
            const float size=i>=fringe && i<fringe+weave ? .063f*(1.f+.035f*v+.045f*body) : radius*(.94f+.28f*body-.19f*low+.16f*v);
            n.scale=((i<primary||traced||(field&&lineage>.005f)) && n.scale>0)?n.scale+(size-n.scale)*approach(dt,.071f):size;
            if(core(i) && hand[i&1].live)n.scale=std::max(.015f,n.scale);
        }
        // Use the same material order that survives a pull. Sample the two
        // nearby clouds independently. A gap in space is never bridged.
        for(int group=0;group<2;group++){
            const int begin=startOf(group),end=begin+countOf(group);
            const bool main=bool(group)==second;
            const float amount=easeBloom((main?strength:other.strength)*1.32f);
            const P stretch=main?span:other.span;
            const P tangent=stretch*(1.f/std::max(.12f,stretch.len()));
            const P normalHere=main?normal:oldNormal;
            for(int i=begin;i<end;++i){
                auto& n=node[i];
                n.weaveGain=0;
                if(amount<.001f)continue;
                P centre{};float sum=0;
                for(int j=begin;j<end;j++){
                    const P gap=node[j].p-n.p;
                    const float delta=(node[j].material-n.material)*12.f;
                    float weight=1.f-gap.sq()*56.f-delta*delta;
                    if(weight<=0.f)continue;
                    weight*=weight;
                    centre=centre+gap*weight;
                    sum+=weight;
                }
                const float mass=easeBloom((sum-1.f)*.34f);
                const float v=sinf(n.material*10.8f-phase*.74f+pace);
                const float curl=sinf(n.material*19.f+angle*.63f);
                n.axis=tangent;
                n.ridge=centre*(.91f/sum)+normalHere*(.021f*v+.010f*curl+.012f*pace);
                n.weaveGain=amount*(.56f+.44f*mass);
                n.colour=saturate(.27f+.32f*v+.13f*curl+.14f*low-.08f*air);
            }
        }
    }

    // Render a tiny view-facing triangle centered on a measured world point.
    // This bypasses the shifted far-camera origin and the old y=1.65 plane.
    static inline void mote(Vertex* b,P p,P head,float width,float r,float g,float blue,int family,float seat){
        P o=p-head;
        float d=sqrtf(std::max(.0001f,o.sq()));
        float base=sqrtf(std::max(.00000001f,o.x*o.x+o.z*o.z));
        float inv=width/base,side=inv*d;
        P across={-o.z*side,0,o.x*side};
        P up={-o.x*o.y*inv,width*base,-o.z*o.y*inv};
        if(base<.001f){across={width*d,0,0};up={0,0,width*o.y};}
        p.z+=seat;
        P low=p-up*.60f;
        // Faint wide grains need the narrower neutral profile and the full
        // cell radius. Otherwise the triangular sprite boundary becomes visible.
        const float wide=saturate((width-.004f)*100.f);
        const float u=((wide>.01f?48.5f:52.5f)+(family&3))*.015625f;
        const float v=1.f-(11.5f+((family>>2)&3))*.0625f;
        const float uv=.00488f+.00149f*wide;
        auto put=[&](int i,P q,float x,float y){
            b[i].x=q.x;b[i].y=q.y;b[i].z=q.z;b[i].u=x;b[i].v=y;
            b[i].r=r;b[i].g=g;b[i].b=blue;b[i].a=1.f;
        };
        // Keep the triangle footprint small, sample the dense centre
        // of each atlas cell so particles survive subpixel motion.
        put(0,low-across,u-uv,v-2.4f*uv);
        put(1,low+across,u+uv,v-2.4f*uv);
        put(2,p+up*1.18f,u,v+4.72f*uv);
    }
    // Place an actual point of contact on the palm and each fingertip.
    // The palm reuses one of the thumb's duplicate proximal samples. Even
    // behind the near fade the point retains its centre, with zero light.
    static constexpr int palmSlot=31;
    // Visual comfort only. Leave the measured hand and reach volume intact.
    static constexpr float dustClear=.23f;
    static float handFade(float depth,float limit){
        return easeBloom((depth-std::max(limit,dustClear))*12.f);
    }
    static void landmark(Vertex* v,P p,P head,bool palm,int n,float limit,float seat=0.f){
        const float gain=(palm?.48f:1.29f)*handFade((p-head).len(),limit);
        mote(v,p,head,palm?.00194f:.00355f,gain*.76f,gain*.94f,gain,n,seat);
    }
    static P centre(const Vertex* v){
        auto at=[&](float Vertex::*f){return ((v[0].*f+v[1].*f)*.59f+v[2].*f*.60f)/1.78f;};
        return {at(&Vertex::x),at(&Vertex::y),at(&Vertex::z)};
    }
    // Keep the underlying parcel simulation intact. Only expose a sparse,
    // stable sample at the hands and in the material that was pulled out.
    inline bool draw(int i,Vertex* out,float shift,const AlbumInk* ink,const DriftBuffer* drift=nullptr,Vertex* extra=nullptr)const{
        if(!initialized)return false;
        const auto& layout=map();
        int n=int(layout.id[i])-1;
        if(n<0)return false;
        if(n>=cloud){
            const auto& h=hand[(n-cloud)/per];
            if(!h.live)return false;
            // During a brief HMD gap the ensemble still has its registered
            // eye and both hands. Do not let a distant star occupy a joint.
            int q=(n-cloud)%per;
            if(q==palmSlot)landmark(out,h.palm,eye,true,n,nearLimit,shift);
            else if(q%32==0 && h.good[q/32])landmark(out,h.tip[q/32],eye,false,n,nearLimit,shift);
            else memset(out,0,3*sizeof(Vertex));
            return true;
        }
        const int cell=parcel(n);

        // Cross-fade in place in the two populations. Never fly through
        // the eyes from a distant sample to the wrist.
        const bool touching=core(cell)&&hand[cell&1].live;
        if(core(cell)&&!touching)return false;
        if(touching&&!hand[cell&1].good[digit(cell)]){
            memset(out,0,3*sizeof(Vertex));return true;
        }
        const float density=available;
        const float window=touching ? 1.f : (density-.65f*seed(i+928))*2.86f;
        if(window<=0)return false;
        // Clear both owned slots on every skipped draw, including after
        // hand loss and buffer reuse. Never repopulate a screen-facing veil.
        const int slot=layout.fine[i]-1;
        const int sample=n%grain;
        const bool show=touching ? (sample==0 || (cell<98 && (sample==13 || sample==23)))
                                 : ((sample&7)==0 && (live || node[cell].retained));
        if(show)drawSample(out,shift,ink,drift,layout.dust[n],n,i,cell,touching,window,-1);
        else memset(out,0,3*sizeof(Vertex));
        if(extra && slot>=0){
            if(show && (sample&15)==0)drawSample(extra+3*slot,shift,ink,drift,layout.lace[slot],n,i,cell,false,window,slot);
            else memset(extra+3*slot,0,3*sizeof(Vertex));
        }
        return true;
    }
    inline void drawSample(Vertex* out,float shift,const AlbumInk* ink,const DriftBuffer* drift,
                           const Dust& s,int n,int i,int cell,bool touching,float window,int slot)const{
        const auto& a=node[cell];
        const bool fine=slot>=0;
        // The particles within a free parcel retain their world-space
        // offsets both before and after a grasp, including at large yaw.
        const float scale=a.scale*(fine?(cell<fringe?.90f:1.08f):1.f);
        const P delta=(touching || (cell>=fringe && cell<fringe+weave))?view.local(s.delta*scale):s.delta*scale;
        P p=a.p+delta+a.drift*((touching?(cell<98?0.f:.105f):.38f)*s.delta.z);
        if(fine && a.weaveGain>0.f){
            const float strand=a.weaveGain*easeBloom(.93f+s.delta.z*.62f);
            const P offset=p-a.p;
            const P along=a.axis*offset.dot(a.axis);
            // Compress across a moving filament, keep its length and survive
            // its break-up. Nearby fingers still address the resulting point.
            p=p+(a.ridge+(along-offset)*.73f)*strand;
        }
        float tap=0;
        float crest=0;
        if(touching){
            // Preserve the registration witness. Only this digit's own
            // pressure changes its intensity. Its neighbours cannot move it.
            const auto& own=hand[cell&1];
            tap=.34f+own.press[digit(cell)];
        }else{
            float closest=.0121f;
            const Contact* owner=nullptr;
            int chosen=0;
            for(const auto& h:hand)if(h.live && (p-h.palm).sq()<.1156f){
                for(int k=0;k<5;k++)if(h.good[k]){
                    float d2=(p-h.tip[k]).sq();
                    if(d2<closest){closest=d2;chosen=k;owner=&h;}
                }
            }
            if(owner){
                const float near=saturate(1-closest*82.6f);
                const float force=near*near;
                // Keep the live, close highlight on the playing digit. The
                // following wake has its own stationary world-space origin.
                const float contact=saturate(1.f-closest*700.f);
                const float sustain=owner->press[chosen]*contact*contact;
                tap=.30f*force+1.23f*sustain;
                // A coarse hand sample must not throw matter a full hand
                // frame ahead of the measured contact or snap back on loss.
                const P lead=(owner->velocity*(.0060f*force)).bound(.014f*(p-eye).len());
                p=p+(owner->tip[chosen]-p)*(.22f*sustain)+lead;
            }
            if(!a.retained && (hand[0].active || hand[1].active)){
                p=gather(p);
                const float distance2=(p-eye).sq();
                if(distance2>.017f){
                    float sheen=0;
                    P flow=hand[0].deflect(p,sheen);
                    flow=flow+hand[1].deflect(p,sheen);
                    if(sheen>0){
                        p=p+flow.bound(std::min(.011f,.024f*sqrtf(distance2)));
                        tap+=sheen*(.29f+.18f*air);
                    }
                }
            }
            // A narrow highlight identifies the active digit, a wider wave
            // moves existing matter along the palm normal. Mix signed pushes
            // before limiting them so opposite strokes do not flash twice.
            P wave{};
            for(int k=0;k<sounding;k++){
                const auto& key=stroke[k];
                const P gap=p-key.at;
                const float d2=gap.sq();
                if(d2>.0289f)continue;
                const float r=1.f-key.life;
                const P towards=gap-key.axis*(.029f*saturate(r*7.f));
                const float focus=saturate(1.f-towards.sq()*265.f);
                const float d=sqrtf(d2+.000001f);
                const float inside=saturate(1.f-d2*82.f);
                const float bloom=saturate(1.f-std::abs(d-(.020f+.12f*r))*21.f);
                const float lateral=gap.dot(key.across);
                const float axis=lateral/key.spacing;
                const float narrow=axis*axis;
                const float lane=1.f/(1.f+1.5f*narrow*narrow);
                const float deep=gap.dot(key.axis);
                const float into=.64f+.90f*saturate(deep*22.f);
                const float near=inside*(.10f+.90f*lane*into);
                const float trail=bloom*bloom*(.25f+.75f*lane);
                const float weight=key.life*key.life*key.attack;
                const float onset=saturate((r+.035f)*8.f);
                const float pressure=onset*weight*(near*(.012f+.034f*saturate(7.f*r))+.004f*trail);
                const float light=weight*(1.8f*focus*lane+.06f*trail);
                crest=std::max(crest,light);
                // The local response starts with light. A softer pulse draws the nearest
                // grains inward and then passes them back to the existing field.
                const P focusPoint=gap-key.axis*(.042f*saturate(r*5.f));
                const float envelope=saturate((r+.026f)*6.1f);
                const float held=envelope*saturate(1.f-d2*128.f)*(.63f+.37f*lane);
                const P thread=key.across*(lateral*.76f);
                const P push=key.axis*pressure-thread*(weight*inside*lane*onset);
                wave=wave+push*(1.f-held)-focusPoint*(weight*held*1.11f)
                         +gap*(key.life*trail*(.003f+.004f*body)/d);
            }
            // A near finger cannot sweep the close field by the same
            // number of centimetres as a finger at arm's length.
            if(wave.sq()>0.f)p=p+(wave*.58f).bound(std::min(.026f,.036f*(p-eye).len()));
            // Combined pushes can spike even when each contribution
            // is bounded separately. Constrain only consecutive free
            // samples. Anchors, held ribbons, and brightness stay immediate.
            if(drift && !a.retained){
                auto& last=drift->previous[fine?cloud+slot:n];
                if(last.frame+1u==drift->frame){
                    const P prior{last.x,last.y,last.z};
                    const P travel=p-prior;
                    const float d2=travel.sq();
                    if(d2>.000001f && d2<.01f){
                        const float limit2=std::min(.000225f,(prior-eye).sq()*.0009f)
                                          *drift->step*drift->step;
                        if(d2>limit2)p=prior+travel*sqrtf(limit2/d2);
                    }
                }
                last={p.x,p.y,p.z,drift->frame};
            }
            tap+=crest*(1.23f+.37f*air);
        }
        const float rr=(p-eye).sq();
        const float clip=std::max(.017f,nearLimit*nearLimit);
        const float layer=easeBloom(window)*easeBloom((rr-clip)*29.f);
        const bool woven=cell>=endTouch && cell<fringe;
        const float accent=woven?(second?strength:other.strength):0.f;
        const float glowWeight=s.lum+(1.f-s.lum)*(.60f*accent);
        float value=layer*easeBloom(a.returning)*glowWeight*std::min(2.12f,(1.80f+.26f*strength)*a.light+.66f*tap);
        if(cell>=endTouch)value*=.76f+.22f*body;
        if(!touching && cell<88)value*=.70f+.30f*palms;
        // Finger outlines and strikes are immediate. Blend in only
        // the soft surrounding volume, which would otherwise flash on.
        if(touching && !crest && (cell-88)/10>0)value*=.15f+.85f*hand[cell&1].arrival;
        // Local pressure is readable in peripheral vision, without a
        // whole-room flash. Preserve a little of the current album palette.
        float warm=saturate(.16f+low*.34f+a.heat*.23f+s.delta.z*.28f+.38f*crest);
        const bool selected=second?woven:cell<primary;
        const bool old=second?cell<primary:woven;
        if(pulling&&selected)value*=1.f+.30f*(1-saturate(std::abs(a.material)*2));
        if(selected||old)value*=1+.33f*(selected?mark:other.mark);
        const float lineage=selected?strength:(old?other.strength:0.f);
        const float gesture=saturate(.89f*a.stirred+.58f*lineage+.84f*tap+.35f*crest);
        const float tint=saturate((touching?.31f:0.f)+gesture);
        float r=(.33f+.93f*warm)*value,g=(.79f+.25f*body)*value,b=(1.21f-.43f*warm)*value;
        const float blend=.76f*tint;
        const float dusk=saturate(.18f+low*.66f+.22f*crest);
        r+=(value*(.18f+1.34f*dusk)-r)*blend;
        g+=(value*(1.17f-.22f*dusk)-g)*blend;
        b+=(value*(1.39f-.91f*dusk)-b)*blend;
        const float width=s.width*(1.115f+.13f*tint);
        if(fine){
            // Pale blue in the quieter seams; warm pinpoints only along a
            // played ridge.
            const float glint=saturate(.36f+.76f*s.delta.y+.16f*s.delta.x);
            const float highlight=glint*gesture;
            const float sparkle=.79f+.29f*glint+.13f*highlight;
            r=(r*(.73f+.25f*glint)+value*.29f*highlight)*sparkle;
            g=(g*1.01f+value*.105f*highlight)*sparkle;
            b=b*(1.12f-.27f*highlight)*sparkle;
        }
        if(!touching && a.weaveGain>0.f){
            // Bright layers used to add up to flat white. Roll them off
            // before the additive blend and leave small pearl tips intact.
            const float edge=a.weaveGain;
            const float warmTip=saturate(a.colour+.19f*s.delta.z);
            const float shine=std::max({r,g,b});
            const float roll=1.f/(1.f+edge*shine*(fine?.27f:.36f));
            const float ember=easeBloom((warmTip-.43f)*2.15f);
            const float t=edge*(fine?.90f:.62f);
            const float lift=roll*(1.f+edge*(fine?.16f:-.09f));
            r*=lift*(1.f+t*(-.66f+1.13f*ember));
            g*=lift*(1.f+t*(-.045f-.21f*ember));
            b*=lift*(1.f+t*(.22f-.73f*ember));
        }
        // The lit crescent belongs to the contact grains themselves. No
        // pointer or additional sprite, no movement of the registered pad.
        if(touching && hand[1-(cell&1)].live){
            const Contact& own=hand[cell&1];
            const Contact& partner=hand[1-(cell&1)];
            const P span=partner.palm-own.palm;
            const float dist=span.len();
            if(dist>.12f && dist<1.08f){
                const P across=span*(1.f/dist);
                const P d=p-own.palm;
                const float x=d.dot(across);
                const float transverse=std::max(0.f,d.sq()-x*x);
                const float rim=easeBloom(1.f-std::abs(x-.078f+4.6f*transverse)*31.f);
                const float cup=easeBloom((x+.008f)*14.f);
                const float ready=(1.f-easeBloom(strength*2.25f))*easeBloom((dist-.12f)*9.f)*
                                  easeBloom((1.08f-dist)*3.5f)*std::min(own.arrival,partner.arrival);
                const float f=ready*(.69f*cup+.31f*rim);
                // Colour and light only. Fingertip and gesture tests see
                // exactly the same hand sample even on the first frame.
                const float edge=ready*rim*(.82f+.21f*body+.29f*air);
                r*=1.f-.76f*f;
                g*=1.f+.28f*f+.48f*edge;
                b*=1.f+.65f*f+.58f*edge;
            }
        }
        if(ink)ink->blend(i,r,g,b,.85f);
        // Avoid a sheet of dust between the viewer and the main cloud.
        // A released ribbon retains a few grains while its light bands
        // evolve independently. The radius is in metres, not screen space.
        float local=.51f+.20f*std::min(1.f,tap);
        if(!touching){
            float contact=0.f;
            for(const auto& h:hand)if(h.live){
                const float rim=easeBloom((.0256f-(p-h.palm).sq())*64.f);
                contact=std::max(contact,rim*h.arrival);
            }
            local=contact*(.27f+.24f*crest)+(a.retained?.57f*lineage:0.f);
        }
        if(local<=0.f && !a.retained){ memset(out,0,3*sizeof(Vertex));return; }
        local*=easeBloom((rr-dustClear*dustClear)*17.f);
        mote(out,p,eye,width,r*local,g*local,b*local,fine?slot:n,shift);
    }
    // Match each layer to the same finger/palm blend used by advance().
    // Read only this slot's rendered points. No mutable pose history.
    static void refine(Vertex* dest,const float* e,unsigned permitted){
        if(!e||e[23]<.5f||e[11]<.5f||e[29]<.5f)return;
        const float limit=clearance(e[23]-1.f);
        const auto& layout=map();
        for(int side=0;side<2;side++){
            if(!(permitted&(1u<<side)))continue;
            const float* h=e+32+side*80;
            if(h[0]<.5f)continue;
            const P palm=read(h+2);
            const P head=read(e+24);
            auto slot=[&](int q){return dest+3*layout.index[cloud+side*per+q];};
            const auto* reference=slot(palmSlot);
            const P start=centre(reference);
            const bool measured=reference[0].a>0 && validPoint(start) && inReach(palm,head);
            const P palmDelta=palm-start;
            P motion[5]{};
            bool ok[5]{};
            for(int k=0;k<5 && measured;k++){
                const P target=read(h+2+(k+1)*15);
                if(!pad(h+2,k,palm,target))continue;
                const auto* v=slot(k*32);
                if(v[0].a<=0.f)continue;
                P tip=centre(v);
                if((tip-start).sq()>.236f*.236f)continue;
                motion[k]=target-tip;
                ok[k]=true;
            }
            for(int i=88+side;i<endTouch;i+=2){
                const int k=digit(i);
                if(!ok[k]){
                    for(int n=i*grain;n<(i+1)*grain;n++)
                        memset(dest+3*layout.index[n],0,3*sizeof(Vertex));
                    continue;
                }
                const float mix=backWeight((i-88)/10);
                const P delta=motion[k]*(1.f-mix)+palmDelta*mix;
                const bool moving=delta.sq()>=1e-10f;
                // Include a fully extended finger when the near fade widens.
                const float radius=std::max(.55f,limit+.28f);
                const bool close=(palm-head).sq()<radius*radius;
                if(!moving && !close)continue;
                for(int n=i*grain;n<(i+1)*grain;n++){
                    auto* v=dest+3*layout.index[n];
                    if(v[0].a<=0)continue;
                    if(moving)for(int t=0;t<3;t++){v[t].x+=delta.x;v[t].y+=delta.y;v[t].z+=delta.z;}
                    if(close && (centre(v)-head).sq()<limit*limit){
                        for(int t=0;t<3;t++)v[t].r=v[t].g=v[t].b=0.f;
                    }
                }
            }
        }
    }
    // Called after seat(), and again at upload with the freshest accepted
    // frame. The second pass uses only the exclusive completed vertex buffer.
    // No mutable simulation objects or sensor histories cross threads.
    static unsigned detail(Vertex* dest,const float* e,unsigned permitted=3){
        if(!e||e[11]<.5f||e[29]<.5f)return 0;
        if(e[23]<.5f)return 0;
        const float limit=clearance(e[23]-1.f);
        P head=read(e+24);
        const auto& layout=map();
        unsigned wrote=0;
        for(int j=0;j<2;j++){
            const float* h=e+32+80*j;
            if(!(permitted&(1u<<j))||h[0]<.5f)continue;
            auto joint=[&](int q){return read(h+2+q*3);};
            P palm=joint(0);
            if(!inReach(palm,head))continue;
            wrote|=1u<<j;
            const int mark=cloud+j*per+palmSlot;
            landmark(dest+3*layout.index[mark],palm,head,true,mark,limit);
            for(int d=0;d<5;d++){
                const int tip=5+d*5;
                P top=joint(tip);
                if(!pad(h+2,d,palm,top)){
                    // Also invalidate the witness in a newly rendered mesh.
                    memset(dest+3*layout.index[cloud+j*per+32*d],0,3*sizeof(Vertex));
                    continue;
                }
                const int first=cloud+j*per+32*d;
                landmark(dest+3*layout.index[first],top,head,false,first,limit);
                if((top-head).sq()<limit*limit)continue;
                // Three outline glints complement the exact fingertip.
                for(int q : {4,13,21}){
                    int n=first+q;
                    int i=layout.index[n];
                    float f=seed(1790+n);
                    P pos;
                    {
                        // Stratified contact points on the last three segments.
                        int segment=1+(q-1)/8;
                        if(d==0)segment=std::min(3,segment);
                        P a=joint(tip-segment),b=joint(tip-segment+1);
                        if(!validPoint(a)||!validPoint(b)||(a-palm).sq()>.0625f||(b-palm).sq()>.0625f)continue;
                        pos=b+(a-b)*((float((q-1)%8)+f)*.125f);
                        pos=pos+P{norm(n)*.0031f,norm(n+92)*.0031f,norm(n+712)*.0021f};
                    }
                    float depth=(pos-head).len();
                    if(depth<limit)continue;
                    float light=(.20f+.39f*f)*handFade(depth,limit);
                    mote(dest+i*3,pos,head,.00169f+.00104f*f,
                        light*.76f,light*.94f,light,n,0);
                }
            }
        }
        return wrote;
    }
};
