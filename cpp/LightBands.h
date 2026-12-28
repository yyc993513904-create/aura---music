#pragma once
// World space folds, independent from the listener and the transport.
namespace LightBands {
using P=Reach::P;
constexpr int rows=7, skyCols=65, handCols=49;
static_assert(SKY_BANDS==8*skyCols*rows && HELD_BANDS==4*handCols*rows);
inline float cap(float u){return easeBloom(u*6.6f)*easeBloom((1.f-u)*6.6f);}
inline P unit(P a,P fallback){
    float length=a.sq();
    return length>1e-9f?a*(1.f/sqrtf(length)):fallback;
}
inline P cross(P a,P b){
    return {a.y*b.z-a.z*b.y,a.z*b.x-a.x*b.z,a.x*b.y-a.y*b.x};
}

inline void writeColumn(Vertex* dst,P centre,P wing,P twist,float u,float light,P tint,float ripple,bool reverse,
                        const MusicLight* field,int layer,int num=rows){
    const bool hand=layer>=8 && layer<12;
    const bool deep=layer>=12;
    const float phase=field?field->course:0.f;
    const float launch=hand?min(fabsf(u-.24f),fabsf(u-.76f)):
       fabsf(u-(layer<4?.18f:layer<6?.31f:layer<8?.69f:layer==12?.33f:.67f));
    // Arrival is spatial, never a delay on the entire response.
    const float travel=max(0.f,launch-.041f)*(hand?.41f:deep?.76f:layer<4?.48f+.052f*layer:.53f+.041f*(layer-4));
    const auto signal=field?field->sample(travel):MusicLight::Light{};
    const auto rim=field?field->sample(travel*.52f):MusicLight::Light{};
    const float drive=1.f+.28f*signal.mid;
    // A local crest is stronger at its origin. Distant echoes lose energy.
    const float spark=1.18f/(1.f+1.74f*travel);
    float along=u+(u*(1.f-u))*(hand?.095f:.16f)*sinf(phase+layer*1.9f+4.2f*u+.43f*ripple);
    const float tu=.001f+.998f*(reverse?1.f-along:along);
    const float row=((layer+layer/3)&1)?.502f:.002f;
    for(int k=0;k<num;k++){
        // Crop only the last transparent polygon at each edge of a broad
        // band. Interpolate its geometry AND its atlas coordinate along the
        // old affine edge. Interior samples, strand widths and seams do not
        // move. Preserve the original 5-row touch/return patches exactly.
        if((num>=7 || (num==5 && layer>=14)) && (k==0||k==num-1)){
            const float sign=k?1.f:-1.f;
            const float v=k?1.f:0.f;
            const float n=1.f/(num-1);
            const float slope=sign-.47f*(1.f-n)*ripple;
            // Trim at most 56/512 of an atlas row; this leaves >99.95%
            // of the atlas RGB x alpha energy before the vertex falloff.
            const float trim=num==5?min(.086f,.091f/fabsf(slope)):min(.09375f,.108f/fabsf(slope));
            const float edge=v-trim*slope;
            const float tv=row+.496f*(reverse?1.f-edge:edge);
            const P p=centre+wing*(sign*(1.f-2.f*trim))+twist*(1.f-4.f*trim*(1.f-n));
            put(dst[k],p.x,p.y,p.z,tu,tv,0.f,0.f,0.f);
            dst[k].a=0;
            continue;
        }
        const float v=float(k)/(num-1),h=2*v-1,core=1.f-h*h;
        float v0=v+.47f*v*(1-v)*ripple;
        float tv=row+.496f*(reverse?1-v0:v0);
        const P p=centre+wing*h+twist*(h*h);
        const float edge=1.f-core*core;
        const float local=(spark*signal.low*core*core+.93f*rim.edge*edge+.22f*signal.mid*core);
        const float radiance=light*easeBloom(1.39f*core)*drive*(1.f+local);
        // Keep near silk unchanged. Give the distant folds a luminous core,
        // a cool shoulder and a feathered rim with the same band topology.
        const float profile=hand?1.f:.94f+.157f*core*core-.09f*edge;
        const float l=profile*radiance/(1.f+(hand?.125f:.154f)*radiance);
        const float tip=.095f*core+.095f*signal.low*core+.075f*rim.edge*edge;
        put(dst[k],p.x,p.y,p.z,tu,tv,l*(tint.x+tip+.06f*core),l*(tint.y+tip),l*(tint.z+tip+.14f*edge));
        dst[k].a=clamp(l*(hand?.41f:.58f),0.f,.91f);
    }
}
inline void relief(const Frame& s,Vertex* dest,float gate,const Contrast& contrast){
    static_assert(FLOW_START-DEEP_START==2*97*9);
    if(!s.orbit||gate<=0.f||s.ramp<=.8f){memset(dest,0,(FLOW_START-DEEP_START)*sizeof(Vertex));return;}
    const auto* f=s.lighting;
    const float mass=f?f->settle:0.f,air=f?f->breath:0.f;
    const float t=.25f*s.orbit->travel+(f?.22f*f->course:0.f);
    gate*=easeBloom(5.f*(s.ramp-.8f));
    for(int k=0;k<2;k++){
        const float sign=k?-1.f:1.f;
        for(int i=0;i<97;i++){
            const float u=i/96.f;
            const float arc=3.85f*(u-.5f)+.67f*sign;
            const float roll=sinf(2.01f*arc-t+1.81f*sign);
            const float fold=cosf(4.55f*arc+.58f*t+.54f*roll);
            const float yaw=arc+.052f*fold+.09f*roll;
            const float pitch=sign*(.42f+.115f*roll+.062f*fold-.064f*mass)+.22f*arc;
            const float x=sinf(yaw),z=-cosf(yaw),y=sinf(pitch),a=cosf(pitch);
            const P ray={x*a,y,z*a},up={-x*y,a,-z*y};
            const float d=(k?6.46f:4.48f)+.62f*roll+.49f*fold;
            const float thick=d*(.174f+.064f*roll+.036f*fold+.041f*air);
            const P wing=(up+ray*(.89f*roll))*thick;
            const P turn=ray*(thick*.66f*fold);
            const float fade=.21f+.79f*easeBloom((yaw*yaw+pitch*pitch-.055f)*3.5f);
            const float warm=easeBloom(.40f+.23f*sign+.31f*roll+.18f*mass);
            const P hue={.13f+.97f*warm,.67f+.15f*fold-.08f*warm,1.09f-.69f*warm};
            const float patch=easeBloom(.31f+.42f*roll-.33f*fold+.11f*air);
            const float gain=gate*cap(u)*fade*(.13f+.64f*patch)*(.78f+.44f*air)*(1.f-.85f*contrast.shadow(ray));
            writeColumn(dest,ray*d+P{0,1.65f,0},wing,turn,u,gain,hue,roll,k,f,12+k,9);
            dest+=9;
        }
    }
}
inline void sky(const Frame& s,Vertex* dest,float gate,const Contrast& contrast){
    if(!s.orbit||gate<=0.f||s.ramp<=.8f){memset(dest,0,SKY_BANDS*sizeof(Vertex));return;}
    const auto& o=*s.orbit;
    const auto& a=s.undertow;
    const auto h=s.sky.surface();
    float air=clamp(h.air,0.f,1.f),body=clamp(h.note,0.f,1.f);
    float lift=clamp(.51f*a.rise+.31f*body+.25f*air,0.f,1.f);
    float time=o.travel;
    gate*=easeBloom((s.ramp-.80f)*5.f);
    // Four close companions to the existing C folds. Their continuous
    // azimuth, twist and depth come from the same slow orbit as the dust.
    for(int k=0;k<4;k++){
        float side=(k==0||k==3)?-1.f:1.f;
        float seed=1.55f*k+.42f;
        for(int i=0;i<skyCols;i++){
            float u=i/64.f;
            float yaw=.60f*time+seed;
            float roll=sinf(10.2f*u+yaw+.43f*sinf(7.f*u-.42f*time));
            float line=.52f*roll+.22f*cosf(4.2f*u-.51f*time+seed);
            auto q=o.sample(k,u,line);
            auto lo=o.sample(k,u,line-.29f),hi=o.sample(k,u,line+.29f);
            P p={q.x,q.y,q.z};
            P axis=unit(p,{0,0,-1});
            float span=p.len();
            P wing=unit(P{hi.x-lo.x,hi.y-lo.y,hi.z-lo.z},{0,1,0});
            P centre=p*.74f+P{0,1.65f,0};
            float phase=cosf(6.15f*u-yaw);
            float width=span*(.046f+.031f*(1.f+phase)+.022f*lift);
            float glow=(1.f-.76f*contrast.shadow(axis))*1.51f*gate*cap(u)*(.47f+.53f*q.mask)*(.37f+.45f*lift+.21f*air+.61f*q.wave)*(.85f+.27f*phase);
            float amber=easeBloom(.21f+.26f*side+.34f*roll+.11f*a.coil);
            P c={.21f+.86f*amber,.65f+.17f*roll,.99f-.61f*amber};
            writeColumn(dest,centre,wing*width,axis*(.51f*width*roll),u,glow,c,phase,k%2,s.lighting,k);
            dest+=rows;
        }
    }
    // Long sweeps on both sides of the centre. Their fainter split
    // edges share a spine, briefly part at a curl, then rejoin.
    for(int k=0;k<4;k++){
        bool inner=k&1;
        float side=k<2?1.f:-1.f;
        const float phi=time*(k<2?.34f:-.42f)+side*1.3f;
        for(int i=0;i<skyCols;i++){
            float u=i/64.f,t=2.f*u-1.f;
            float spin=2.94f*t+phi;
            float turn=sinf(spin+.40f*cosf(2.25f*t-.29f*time));
            float crest=cosf(5.2f*t+phi*1.72f+.41f*turn);
            float silk=sinf(8.4f*t+phi*1.11f);
            float lon=t*1.51f+side*.56f+.14f*turn+.053f*crest;
            float lat=side*(.35f+.153f*turn+.107f*crest+.039f*silk)+.19f*t+.049f*h.bow;
            if(inner){lon+=.018f*turn;lat+=side*(.061f+.077f*turn+.055f*silk);}
            float d=10.6f+side*1.6f+1.9f*turn+.61f*crest+(inner?1.48f:0);
            float x=sinf(lon),z=-cosf(lon),y=sinf(lat),flat=cosf(lat);
            P ray={x*flat,y,z*flat},north={-x*y,flat,-z*y};
            const float thread=easeBloom(.43f+.34f*turn+.36f*silk-.23f*crest);
            float width=d*(inner?.060f:.152f)*(.78f+.26f*crest+.26f*lift+.16f*silk)*(.76f+.56f*thread);
            P wing=(north+ray*(.66f*turn))*width;
            P twist=ray*(width*.48f*silk);
            float pearl=easeBloom(.38f+.22f*side+.21f*turn+.18f*silk+.2f*a.coil);
            P tint={.086f+1.12f*pearl,.82f+.14f*crest-.18f*pearl,1.38f-1.02f*pearl};
            // Leave the centre of the listener's field of view in shadow.
            float quiet=.25f+.75f*easeBloom((lon*lon+lat*lat-.017f)*5.f);
            float flare=(.76f+.39f*turn+.12f*silk)*(.48f+.45f*lift+.41f*body+.11f*air);
            float amp=(inner?1.39f:1.91f)*cap(u)*gate*flare*quiet*(1.f-.84f*contrast.shadow(ray));
            amp*=inner?(.35f+.70f*thread):(.98f-.34f*thread);
            float tu=u+.33f*u*(1.f-u)*sinf(1.45f*t+phi);
            writeColumn(dest,ray*d+P{0,1.65f,0},wing,twist,tu,amp,tint,turn,inner^(side<0),s.lighting,4+k);
            dest+=rows;
        }
    }
}
// Guard a whole triangle strip segment against a newer eye sample. All
// seven points and their interpolants lie within the endpoint envelopes.
inline void clearNear(Vertex* base,P eye,float limit){
    for(int l=0;l<4;l++,base+=handCols*rows){

        P prior{};float radius=0;
        for(int i=0;i<handCols;i++){
            Vertex* col=base+i*rows;
            P p={col[3].x,col[3].y,col[3].z};
            float spread=0;
            for(int r=0;r<rows;r++)spread=max(spread,(P{col[r].x,col[r].y,col[r].z}-p).sq());
            spread=sqrtf(spread);
            if(i){
                P d=p-prior;
                float u=clamp((eye-prior).dot(d)/max(1.e-9f,d.sq()),0.f,1.f);
                float safe=limit+max(spread,radius)+.022f;
                if((prior+d*u-eye).sq()<safe*safe){
                    for(int q=-rows;q<rows;q++)col[q].r=col[q].g=col[q].b=col[q].a=0;
                }
            }
            prior=p;radius=spread;
        }
    }
}
inline void hand(const Reach& r,Vertex* out,bool group,float gate,const MusicLight* field=nullptr){
    const bool current=r.second==group;
    float strength=current?r.strength:r.other.strength;
    float weight=gate*easeBloom((strength-.045f)*1.57f);
    if(weight<=.0001f){memset(out,0,2*handCols*rows*sizeof(Vertex));return;}
    const int begin=Reach::startOf(group),end=begin+Reach::countOf(group);
    const auto& frame=current?r.caught:r.other.basis;
    P axis=unit(current?r.span:r.other.span,frame.right);
    P centre[handCols];float valid[handCols]{},colour[handCols]{};
    // Interpolate neighbours in the order established by the hands. No
    // assigned path, saved mesh, or straight chord between separated clouds.
    for(int j=0;j<handCols;j++){
        float u=j/48.f,t=.96f*(u-.5f);
        P sum{};float mass=0,shade=0;
        for(int i=begin;i<end;i++){
            const auto& p=r.node[i];
            float q=(t-p.material)*14.f;
            float w=1.f-q*q;
            if(w<=0 || !p.retained)continue;
            w=w*w;
            sum=sum+(p.p+p.ridge*.62f)*w;
            shade+=p.colour*w;
            mass+=w;
        }
        centre[j]=mass>.00001f?sum*(1.f/mass):r.eye;
        if(mass<.05f)continue;
        float variance=0;
        for(int i=begin;i<end;i++){
            const auto& p=r.node[i];
            float q=(t-p.material)*14.f,w=1.f-q*q;
            if(w>0 && p.retained)variance+=w*w*(p.p-centre[j]).sq();
        }
        colour[j]=shade/mass;
        valid[j]=easeBloom(mass*.71f)*easeBloom((.016f-variance/mass)*88.f);
    }
    // Spatial smoothing only. Never average time or bridge separate pieces.
    P raw[handCols];std::copy_n(centre,handCols,raw);
    for(int j=1;j<handCols-1;j++){
        P delta{};float weight=0;
        for(int sign:{-1,1})for(int k=1;k<=3;k++){
            int i=j+sign*k;
            if(i<0 || i>=handCols || valid[i]<.1f || (raw[i]-raw[i-sign]).sq()>.0036f)break;
            float w=(k==1?.81f:k==2?.44f:.15f)*valid[i];
            delta=delta+(raw[i]-raw[j])*w;
            weight+=w;
        }
        centre[j]=raw[j]+(delta*(1.f/(1.f+weight))).bound(.0095f);
    }
    for(int j=0;j<handCols;j++){
        const float u=j/48.f;
        const int l=max(0,j-1),h=min(handCols-1,j+1);
        P p=centre[j],delta=centre[h]-centre[l];
        P look=p-r.eye;
        float depth=look.len();
        P tangent=unit(delta+axis*.055f,axis);
        P up=unit(cross(tangent,look),frame.up);
        P ray=unit(look,frame.back*(-1.f));
        // A filament breaks before its neighbours visibly separate.
        float gap=max(max((raw[h]-raw[j]).sq(),(raw[l]-raw[j]).sq()),max((centre[h]-p).sq(),(centre[l]-p).sq()));
        float joint=min(valid[j],min(valid[h],valid[l]))*easeBloom((.0049f-gap)*330.f);
        float shape=easeBloom((depth-r.nearLimit-.085f)*8.f);
        float trace=weight*joint*shape*cap(u)*easeBloom(cross(axis,ray).sq()*3.4f)*easeBloom(cross(tangent,ray).sq()*4.f);
        const float timbre=r.shade(.96f*(u-.5f));
        const float free=easeBloom((current?r.age:r.other.age)*1.25f);
        const float wave=sinf(8.5f*u-r.phase*.82f+.34f*r.pace+.52f*free*timbre);
        const float veil=cosf(14.f*u+r.angle*.7f);
        const float mist=easeBloom(.43f+.32f*wave-.21f*veil-.44f*timbre);
        const float spread=min(.054f,depth*.112f)*(.89f+.21f*wave+.22f*r.body+.12f*veil)*(1.f+free*.33f*mist);
        const float warm=easeBloom(colour[j]*1.20f-.04f);
        P tint={.15f+warm*1.08f,.90f-.22f*warm+.103f*wave,1.19f-.78f*warm};
        float touch=0.f;
        for(const auto& arm:r.hand)if(arm.live){
            for(int d=0;d<5;d++)if(arm.good[d])
                touch=max(touch,1.f-(arm.tip[d]-p).sq()*145.f);
        }
        float energy=.72f+.79f*r.body+.38f*r.air+.19f*r.pulse+.45f*touch*touch;
        // Fade from a held thread into mist at different places, keeping
        // the fine grains in the shadow. Never alter the arm position.
        energy*=(1.f-.43f*free*mist)*(1.f+(.34f+.36f*free)*timbre);
        // Keep a little of the cool seam at either end as the span fades.
        const float seam=free*easeBloom((fabsf(u-.5f)-.18f)*5.f);
        energy+=.17f*seam;
        tint.y+=.07f*seam;tint.z+=.06f*seam;
        writeColumn(out+j*rows,p,up*spread,ray*(spread*veil*.34f),u,trace*energy*2.64f,tint,veil,group,field,8+group*2);
        P offset=up*(spread*(.39f*wave+.33f*veil)) + ray*(spread*.12f);
        P tint2={.30f+.77f*warm,.85f-.18f*warm,1.f-.55f*warm};
        writeColumn(out+(j+handCols)*rows,p+offset,up*(spread*.43f),ray*(spread*.16f*wave),u,trace*energy*1.62f,tint2,wave,!group,field,9+group*2);
    }
}
inline void render(const Frame& s,Vertex* dest,float gate,const Contrast& local){
    sky(s,dest,gate,local);
    relief(s,dest+SKY_BANDS+HELD_BANDS,gate,local);
    memset(dest+SKY_BANDS,0,HELD_BANDS*sizeof(Vertex));
}
}
