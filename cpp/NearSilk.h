#pragma once

// A single patch of the surrounding galaxy held in the listener's stage.
// Birth comes from Reach's opposed-palm latch, never from a note or an
// isolated finger. These four existing atlas strips are its whole geometry.
struct NearSilk {
    using P=Reach::P;
    static constexpr int refs=44, cols=49, rows=7, stride=cols*rows;
    static_assert(HELD_BANDS==4*stride);
    bool active=false;
    unsigned contacts=0;
    float resonance=0,ripple=0,glide=0,gravity=0,interference=0;

    // One centreline, four optical depths. Transverse displacement and
    // longitudinal shear travel down the same damped chain.
    struct Knot {
        P position{},v{};
        float pressure=0;
    } knot[cols]{};
    struct Pull {
        P drift{};
        float weight=0;
    };
    P tip[12]{};
    P stroke[12]{};
    float prior[12]{};
    // One impulse per hand and worker step, signed position along the pinned strip.
    float attack[2]{},site[2]{};
    float landing[2]{};
    static constexpr float margin=.015f;
    P center{}, axis{1,0,0},up{0,1,0},towards{0,0,1};
    float half=.18f,opacity=0,phase=0;
    float wind=0,beat=0,undertone=0;
    float stamp[2]{-1,-1},gap[2]{};
    unsigned padMask=0,accept=0;
    bool stretching=false;
    static float sat(float x){return std::clamp(x,0.f,1.f);}
    static float ease(float dt,float tau){return Reach::approach(dt,tau);}
    static P mix(P a,P b,float f){return a+(b-a)*f;}
    static P unit(P p,P fallback){return LightBands::unit(p,fallback);}
    static P read(const Vertex& v){return {v.x,v.y,v.z};}
    static bool measurable(P v){
        return Ensemble::finiteInput(&v.x)&&Ensemble::finiteInput(&v.y)&&Ensemble::finiteInput(&v.z)&&Reach::validPoint(v);
    }
    static float core(float t){float x=sat(1.f-t*t);return x*x;}
    void forget(int j){
        contacts&=~(1u<<j);stamp[j]=-1;gap[j]=0;touch[j]={};
        padMask&=~(63u<<(6*j));
        for(int d=0;d<6;d++){tip[j*6+d]={};stroke[j*6+d]={};prior[j*6+d]=0;}
    }
    // The only frame of reference here is the stage. Store the exact two
    // endpoints of the last extension. No headset or "ideal" arm length
    // participates in a release, even on loss of both hands.
    P left{},right{},returnStart[2]{};
    float quietSpread=0,rejoin=0,returnTime=0;
    bool recalled=false;
    void install(P a,P b){
        left=a;right=b;
        center=(a+b)*.5f;
        const P line=b-a;
        half=.5f*line.len();
        axis=unit(line,axis);
        // Use stage up for roll except near a vertical stretch.
        P lateral=LightBands::cross(axis,P{0,1,0});
        if(lateral.sq()<.0025f)lateral=LightBands::cross(axis,up);
        towards=unit(lateral,towards);
        up=unit(LightBands::cross(towards,axis),up);
    }
    void foldBack(P a,P b){
        returnStart[0]=left;returnStart[1]=right;
        returnTime=.19f;
        recalled=true;
        install(a,b);
        // No accumulated displacement or old hand velocity should be
        // transferred to the new pair, even if it spans the whole room.
        forget(0);forget(1);
        for(auto& k:knot)k={};
        calm();
    }
    void place(const Ensemble& g,float dt,bool live){
        const auto& r=g.near;
        returnTime=std::max(0.f,returnTime-dt);
        const bool pair=live&&r.live==2;
        const bool clasp=pair&&r.armed&&!r.pulling&&Reach::joined(g.duo[0].hand,g.duo[1].hand);
        if(!r.armed&&!r.pulling)recalled=false;
        rejoin=clasp?rejoin+dt:0.f;
        if(active&&!stretching&&!recalled&&rejoin>=.069f)
            foldBack(r.hand[0].palm,r.hand[1].palm);
        // A pair can still be closing while the clasp timer fires. Only
        // further deliberate convergence can refine the recall point.
        if(recalled&&clasp&&returnTime>0.f&&
           (r.hand[0].palm-r.hand[1].palm).sq()<4.f*half*half)
            install(r.hand[0].palm,r.hand[1].palm);
        if(pair&&r.pulling&&r.started){
            const P a=r.hand[0].palm,b=r.hand[1].palm;
            if(active&&!recalled)foldBack(a,b);
            else install(a,b);
            stretching=active=true;
            recalled=false;quietSpread=0;
            return;
        }
        if(!stretching)return;
        if(!live||!r.pulling){stretching=false;return;}
        if(!pair)return; // brief occlusion: hold the last pair in place
        const P a=r.hand[0].palm,b=r.hand[1].palm;
        const P da=a-left,db=b-right;
        const float growth=(db-da).dot(axis);
        const float down=max(0.f,max(-da.y,-db.y));
        const float deviation=max(da.len(),db.len());
        // A single palm falling can *increase* Euclidean separation.
        // Measure outward movement on the previous axis, never peak norm.
        if(growth>.000035f&&growth>1.04f*down&&growth>.31f*deviation){
            install(a,b);quietSpread=0;
        }else{
            quietSpread+=dt;
            if(down>.018f||deviation>.036f||quietSpread>.30f)stretching=false;
        }
    }
    struct Touch {
        float age=1.f,still=0,flow=0;
        bool armed=true;
        P direction{};
    } touch[2]{};
    unsigned emitted=0;
    void calm(){
        resonance=ripple=glide=gravity=interference=0;
        for(auto& t:touch)t={};
    }
    // Contact alone does not play a note. Re-arm on a pause or a change
    // of stroke direction. No pulse on hand loss or lifting off the sheet.
    void sense(int j,float power,float x,P dir,float ds,float speed){
        auto& t=touch[j];
        if(power<=0.f&&speed<.074f)t.still+=ds;
        else t.still=0.f;
        if(t.still>=.019f)t.armed=true;
        if(landing[j]>0.f){
            if(t.still>=.083f)landing[j]=0.f;
            return;
        }
        if(power<=0.f||t.age<.056f||(!t.armed&&dir.dot(t.direction)>.34f))return;
        t.age=0.f;t.armed=false;t.direction=dir;
        attack[j]=sat(.32f+.68f*power);
        site[j]=clamp(x,-1.f,1.f);
        ++emitted;
        resonance=max(resonance,attack[j]);
    }
    void response(float dt){
        ripple=max(attack[0],attack[1]);
        interference=min(attack[0],attack[1]);
        glide=gravity=0;
        for(int j=0;j<2;j++){
            auto& t=touch[j];
            if(!(contacts&(1u<<j)))t.armed=true;
            t.age+=dt;
            glide=max(glide,t.flow);
            t.flow*=expf(-dt*10.f);
        }
    }
    // Tangential motion and radiance share the same slowly evolving folds.
    P spine(int n)const{
        const float x=(n-24)*(1.f/24.f),t=phase;
        const float a=sin(4.53f*x+t),b=sin(7.15f*x-2*t+.57f*a);
        // The center and both ends remain exact. Music bends the
        // surface between them, rather than translating the entire span.
        const float scaling=sat(half*4.2f)*3.95f*x*x*(1.f-x*x);
        const float offY=(.019f*a+.013f*b+.014f*(x*x-.37f))*scaling;
        const float offZ=(.021f*cos(2.8f*x-2*t)+.012f*sin(6.14f*x+t))*scaling;
        return center+axis*(x*half)+up*offY+towards*offZ;
    }
    // Find the nearest knot on the actual curved surface. A wide search
    // along the horizontal axis is unnecessary because transverse drift
    // never moves an individual section by more than a few centimetres.
    void stir(Pull* inputs,int j,const Reach::Contact& arm,float ts){
        const int bit=1<<j;
        const bool latched=contacts&bit;
        bool contact=false;
        float ds=ts-stamp[j];
        const bool newSample=ds>0.f;
        const bool validMove=stamp[j]>=0.f&&ds>.0009f&&ds<.079f&&gap[j]==0.f;
        if(newSample)stamp[j]=ts;
        // Separate moving the entire hand into/out of the fabric from
        // articulating a fingertip. A rigid approach carries all pads in
        // depth, whereas a pluck moves against the palm or across the silk.
        const int base=6*j;
        const bool wrist=validMove&&(padMask&(1u<<(base+5)));
        const P palmMove=wrist?arm.palm-tip[base+5]:P{};
        const float advance=fabsf(palmMove.dot(towards));
        const bool sliding=wrist&&advance>.018f*ds&&advance*advance>.025f*palmMove.sq();
        // Fingers curling simultaneously with a folding thumb are a change
        // of grip. Measure relative motion only, so a whole-hand chord can
        // still be played immediately, including on a stationary wrist.
        bool folding=false;
        if(wrist&&arm.good[0]&&(padMask&(1u<<base))){
            const P thumb=arm.tip[0]-tip[base]-palmMove;
            if(thumb.sq()>.032f*.032f*ds*ds){
                int linked=0;
                P sum{};float travel=0;
                for(int d=1;d<5;d++)if(arm.good[d]&&(padMask&(1u<<(base+d)))){
                    const P curl=arm.tip[d]-tip[base+d]-palmMove;
                    if(curl.sq()>.052f*.052f*ds*ds){
                        sum=sum+curl;travel+=curl.len();++linked;
                    }
                }
                // Uncorrelated tracking jitter and rolling individual digits
                // do not have the parallel motion of a grip.
                folding=linked>=3&&sum.sq()>.76f*travel*travel;
            }
        }
        float peak=0,where=0,maxSpeed=0; P direction{};
        for(int d=0;d<6;d++){
            const bool palm=d==5;
            const int id=6*j+d;
            const unsigned mask=1u<<id;
            const P p=palm?arm.palm:arm.tip[d];
            if((!palm&&!arm.good[d])||!measurable(p)){
                tip[id]={};stroke[id]={};prior[id]=0;padMask&=~mask;continue;
            }
            const bool known=(padMask&mask)!=0;
            const P delta=known&&validMove?p-tip[id]:P{};
            if(newSample||!known)tip[id]=p;
            padMask|=mask;
            // Integrate only consecutive coherent motion of this digit.
            // Held poses, repeated timestamps and isolated glitches stay silent.
            const float alignment=delta.dot(stroke[id]);
            const float last=prior[id];
            if(newSample)prior[id]=delta.len();
            const bool coherent=alignment>0.f&&alignment*alignment>.25f*delta.sq()*stroke[id].sq();
            if(newSample)stroke[id]=delta.sq()<.00045f*.00045f?P{}:
                (coherent?stroke[id]+delta:delta).bound(.045f);
            const float f=(p-center).dot(axis)/half;
            if(std::abs(f)>1.47f)continue;
            int mid=std::clamp(int((f+1.f)*24.f+.5f),1,47);
            const P at=spine(mid)+knot[mid].position;
            const float distance=(p-at).sq();
            const float radius=palm?.065f:.078f;
            const float reach=radius+(latched?margin:0.f);
            if(distance>reach*reach)continue;
            contact=true;
            const float weight=easeBloom((1.f-distance/(reach*reach))*1.44f);
            const float pad=palm?.061f:.040f;
            if(validMove){
                const float travel=delta.len();
                const float speed=travel/ds;
                maxSpeed=max(maxSpeed,speed);
                const float down=-delta.dot(up);
                const float lateral=delta.dot(axis);
                const float across=-delta.dot(towards);
                const float sideways=fabsf(lateral);
                // A vertical tap plays on its downstroke. Horizontal sweeps
                // can alternate direction. A similar inward brush also plays.
                const bool tap=down>0.f&&down>=sideways&&down>=fabsf(across);
                const bool sweep=sideways>fabsf(down)&&sideways>=fabsf(across);
                const bool brush=across>fabsf(down)&&across>sideways;
                const float dist=tap?-stroke[id].dot(up):sweep?fabsf(stroke[id].dot(axis)):
                    brush?-stroke[id].dot(towards):0.f;
                const float limit=tap?.0038f:.0068f;
                const float pace=tap?.102f:.135f;
                // At 30 Hz a complete fast press can fit in one interval.
                // Permit one decisive stroke, but never a teleport.
                const bool decisive=tap&&travel>.014f&&travel<.057f&&ds>.023f
                    &&touch[j].age<.24f;
                // The first sampled interval can contain almost the whole attack.
                // For the next coherent sample also consider the mean speed.
                const float paceNow=coherent&&ds>.023f?max(speed,(last+travel)/(2.f*ds)):speed;
                const bool carried=sliding&&(delta-palmMove).sq()<.10f*palmMove.sq();
                if(!folding&&!carried&&dist>=limit&&weight>.09f&&paceNow>pace&&
                   travel>.00045f&&travel<.098f&&(coherent||decisive)){
                    const P dir=delta*(1.f/travel);
                    const float power=sat((paceNow-.045f)*2.3f)*weight;
                    if(power>peak){peak=power;where=f;direction=dir;}
                }
                // Lifting a finger re-arms only the hand that played.
                if(coherent&&touch[j].direction.dot(up)<-.5f&&stroke[id].dot(up)>.0035f&&down<-.0008f&&weight>.12f)
                    touch[j].armed=true;
                touch[j].flow=max(touch[j].flow,weight*sat(sideways/ds));
            }
            const P drag=validMove?delta*(1.f/std::max(ds,.004f)):P{};
            const P force=((p-at)*.66f+drag.bound(.83f)*.062f+up*(-.010f*weight)).bound(.064f);
            const int span=std::min(16,1+int(24.f*pad/half));
            for(int n=std::max(1,mid-span);n<=std::min(47,mid+span);n++){
                const float amount=core((n-mid)*(half/(24.f*pad)))*weight;
                Pull& a=inputs[n];
                a.drift=a.drift+force*amount;a.weight+=amount;
            }
        }
        if(contact)contacts|=bit;
        else contacts&=~bit;
        if(newSample&&!contact)landing[j]=0.f;
        if(validMove&&contact)sense(j,peak,where,direction,ds,maxSpeed);
        gap[j]=0;
    }
    void evolve(float dt,const Pull* inputs){
        // Bounded substeps maintain stability after an interrupted frame.
        const int count=std::clamp(int(std::ceil(dt*90.f)),1,7);
        const float h=dt/count;
        const float velocity=std::clamp(.65f*24.f/half,28.f,54.f);
        const float spread=velocity*velocity;
        const float friction=std::exp(-h*12.2f);
        for(int s=0;s<count;s++){
            for(int i=1;i<48;i++){
                auto& a=knot[i];
                const auto& control=inputs[i];
                const P laplace=knot[i-1].position+knot[i+1].position-a.position*2.f;
                const float press=sat(control.weight);
                const P direct=control.drift*(1.f/max(1.f,control.weight));
                const P load=direct*980.f-a.position*(109.f+591.f*press);
                a.v=((a.v+(laplace*spread+load)*h)*friction).bound(1.44f);
            }
            for(int i=1;i<48;i++){
                auto& a=knot[i];
                a.position=(a.position+a.v*h).bound(.064f);
                float shear=a.position.dot(axis);
                a.position=a.position+axis*(clamp(shear,-.024f,.024f)-shear);
                const float target=sat(inputs[i].weight);
                a.pressure+=(target-a.pressure)*ease(h,target>a.pressure?.013f:.09f);
            }
        }
    }
    void step(float dt,const float* e,const Ensemble& g,bool allowed,bool deck,const Music& m){
        dt=std::clamp(dt,0.f,.067f);
        const auto& r=g.near;
        const bool live=allowed&&!deck&&g.enabled&&g.registered&&e;
        place(g,dt,live);
        accept=0;
        attack[0]=attack[1]=site[0]=site[1]=0.f;
        if(!active)return;
        // Dropping the hands after placement must not play a chord. Bound
        // the guard so a continuously moving finger never locks itself out.
        if(stretching||r.armed||returnTime>0.f)landing[0]=landing[1]=.23f;
        else for(auto& l:landing)l=max(0.f,l-dt);
        opacity+=(1.f-opacity)*ease(dt,.092f);
        beat=max(beat*expf(-dt*8.3f),sat(max(m.impulse,m.attack)));
        wind+=(sat(m.breath*.36f+m.lead*.55f+m.bell*.28f)-wind)*ease(dt,.32f);
        undertone+=(sat(m.bass*.65f+m.rhodes*.5f)-undertone)*ease(dt,.51f);
        phase=fmodf(phase+dt*(.29f+.23f*wind+.13f*undertone),6.283185307f);
        resonance*=expf(-dt*1.75f);

        Pull pulls[cols]{};
        for(int j=0;j<2;j++){
            if(!live||stretching||returnTime>0||r.armed){
                forget(j);continue;
            }
            accept|=1u<<j;
            const auto& hand=r.hand[j];
            const float* block=e+32+80*j;
            if(!hand.live||!Ensemble::finiteInput(block)||block[0]<.5f||!Ensemble::finiteInput(block+1)){
                stamp[j]=-1;
                gap[j]+=dt;
                if(gap[j]>.067f)forget(j);
                continue;
            }
            stir(pulls,j,hand,block[1]);
        }
        response(dt);
        evolve(dt,pulls);
    }
    void draw(Vertex* out,const Ensemble& g,P body,P accent,P high,float tension)const{
        if(!active||opacity<.001f){
            memset(out,0,sizeof(Vertex)*HELD_BANDS);return;
        }
        const float t=phase;
        const float returning=easeBloom(returnTime/.19f);
        const P from=returnStart[0]-left,to=returnStart[1]-right;
        const float thickness=.72f+.28f*easeBloom((half-.08f)*5.f);
        for(int n=0;n<cols;n++){
            const auto& a=knot[n];
            const float u=n*(1.f/48.f),x=u*2.f-1.f;
            const float bodyWeight=LightBands::cap(u)*opacity;
            const float fold=sinf(7.4f*u-2*t+.5f*cosf(t+4.f*x));
            const float plume=sinf(10.9f*u+2*t+.59f*fold);
            const float veil=cosf(6.6f*u+t+.53f*plume);
            const float swell=1.f+.20f*wind+.14f*undertone;
            const P deflect=(n==0||n==48)?a.position:
                a.position*.56f+(knot[n-1].position+knot[n+1].position)*.22f;
            // Spatial filtering alone. No extra sample delay on fast plucks.
            const P p=spine(n)+deflect+mix(from,to,u)*returning;
            // Four spatially separated folds use different non-linear atlas
            // coordinates. All share the same displacement and shadow.
            for(int layer=0;layer<4;layer++){
                const bool back=layer==1||layer==3;
                const float alpha=(layer==0?1.22f:layer==1?1.55f:layer==2?1.15f:1.36f);
                const float wav=layer==0?0.f:layer==1?plume:layer==2?-veil:fold;
                const float lift=layer==0?0.f:layer==1?.022f*plume:layer==2?-.038f*veil:.032f*fold;
                const float haze=(layer==0?.097f:layer==1?.057f:layer==2?.077f:.037f)*thickness;
                const float width=haze*swell*(1.f-.24f*tension)*(.82f+.12f*fold+.18f*wav+.11f*veil);
                const float billow=layer==0?.25f*fold:layer==1?.24f-.33f*veil:layer==2?.42f*plume:-.18f;
                const float offset=layer==0?0.f:layer==1?.016f:layer==2?-.025f:.022f;
                const P anchor=p+up*(lift*thickness)+towards*offset;
                const P wing=(up+towards*billow)*width;
                const P twist=towards*(width*(.19f*veil+.09f*wav));
                const float mask=sat(.51f+.32f*wav+.23f*plume+.24f*veil);
                const float colors=.19f+.53f*mask+.22f*wav;
                P hue=mix(body,accent,sat(colors));
                hue=mix(hue,high,.09f+.08f*beat+.22f*tension);
                const float local=.77f+.57f*mask+.12f*wind+.13f*beat;
                const float value=alpha*bodyWeight*local*(.9f+.36f*tension*(1.f-x*x));
                const float at=u+u*(1.f-u)*(.21f*wav+.12f*veil);
                auto v=out+layer*stride+n*rows;
                LightBands::writeColumn(v,anchor,wing,twist,at,value,hue,.67f*fold+.24f*wav,back,nullptr,8+layer);
                for(int z=1;z<6;z++){
                    const float l=(z-3)*.3333333f;
                    const float gain=1.f-.085f*a.pressure*core(l*2.16f);
                    auto& q=v[z];
                    q.r=float(q.r)*gain;q.g=float(q.g)*gain;q.b=float(q.b)*gain;
                }
            }
        }
        LightBands::clearNear(out,g.view.eye,std::max(.222f,g.near.nearLimit));
    }
    // A per-slot handoff, never a pose log. Latest samples can disturb
    // already-uploadable geometry even before the worker sees that pose.
    void sample(float* r)const{
        std::fill_n(r,refs,0.f);
        if(!active||!accept)return;
        r[0]=-37.25f;r[1]=float(accept);r[2]=float(padMask);
        r[3]=stamp[0];r[4]=stamp[1];
        for(int k=0;k<12;k++)if(padMask&(1u<<k)){
            P p=tip[k];
            r[5+3*k]=p.x;r[6+3*k]=p.y;r[7+3*k]=p.z;
        }
        r[41]=float(contacts);
    }
    static void late(Vertex* out,const float* r,const float* e,unsigned mask,float* /*highlights*/){
        if(!r||!e||r[0]!=-37.25f||e[11]<.5f||e[29]<.5f||e[30]!=1.f)return;
        mask&=unsigned(r[1])&3u;
        if(!mask)return;
        const P eye=Reach::read(e+24);
        float lights[cols]{};
        P move[cols]{};
        bool changed=false;
        for(int j=0;j<2;j++)if(mask&(1u<<j)){
            const float* h=e+32+80*j;
            const float* raw=h+2;
            if(!Ensemble::finiteInput(h)||!Ensemble::finiteInput(h+1)||h[0]<.5f)continue;
            const P palm=Reach::read(raw);
            if(!measurable(palm)||!Reach::inReach(palm,eye))continue;
            const float ds=h[1]-r[3+j];
            if(ds<-.001f||ds>.081f)continue;
            for(int d=0;d<=5;d++){
                const P p=d<5?Reach::read(raw+15*(d+1)):palm;
                if(!measurable(p)||(d<5&&!Reach::pad(raw,d,palm,p)))continue;
                const int k=6*j+d;
                const bool seen=unsigned(r[2])&(1u<<k);
                const P delta=seen&&ds>.0008f?p-Reach::read(r+5+3*k):P{};
                int nearest=-1;
                float distance=1.f;
                for(int n=1;n<48;n++){
                    auto v=out+n*rows+3;
                    if(v->a<=.001f)continue;
                    float dot=(p-read(*v)).sq();
                    if(dot<distance){distance=dot;nearest=n;}
                }
                const float reach=(d==5?.065f:.078f)+((unsigned(r[41])&(1u<<j))?margin:0.f);
                if(nearest<0||distance>reach*reach)continue;
                const float pressure=easeBloom((1.f-distance/(reach*reach))*1.4f);
                const float impulse=ds>.0008f?sat((delta.len()-.001f)/(.61f*ds)):0;
                if(impulse<.016f)continue;
                for(int n=max(1,nearest-5);n<=min(47,nearest+5);n++){
                    float weight=pressure*impulse*core((n-nearest)*.20f);
                    if(weight<=lights[n])continue;
                    changed=true;lights[n]=weight;move[n]=delta.bound(.011f)*(weight*.77f);
                }
            }
        }
        if(!changed)return;
        for(int n=1;n<48;n++)if(lights[n]>.001f){
            for(int layer=0;layer<4;layer++)for(int z=1;z<6;z++){
                auto& v=out[layer*stride+n*rows+z];
                if(v.a<=.001f)continue;
                v.x+=move[n].x;v.y+=move[n].y;v.z+=move[n].z;
            }
        }
    }
};
