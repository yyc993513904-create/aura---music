#pragma once
// One additive triangle per sample. Project the long axis of the sprite onto
// the current eye plane so filaments follow the fingers even in a side view.
// All 26 anchors and all the subdivisions come from the same latest hand.
struct LyraHand {
    using P=Reach::P;
    static constexpr int count=320, stride=count*3, vertices=2*stride;
    static_assert(26+5*36+4*24+18==count);
    static bool finite(const float& f){
        // Keep invalid sensor values detectable under the native fast-math build.
        uint32_t b;std::memcpy(&b,&f,sizeof(b));
        volatile uint32_t bits=b;
        return (bits&0x7f800000u)!=0x7f800000u;
    }
    static bool valid(P p){ return finite(p.x)&&finite(p.y)&&finite(p.z)&&Reach::validPoint(p); }
    static bool segment(P a,P b,float length){
        if(!valid(a)||!valid(b))return false;
        const float d=(a-b).sq();return d>.000001f && d<length*length;
    }
    static float sat(float x){return finite(x)?std::clamp(x,0.f,1.f):0.f;}
    static P mix(P a,P b,float f){return a+(b-a)*f;}
    static P cross(P a,P b){return LightBands::cross(a,b);}
    static P unit(P p,P fallback){return LightBands::unit(p,fallback);}
    static P clean(P p){return {sat(p.x),sat(p.y),sat(p.z)};}
    struct Ink {
        P eye,body,edge;
        float limit,fade;float gather;unsigned side;
        Vertex* out;
        void emit(int id,P p,P tangent,float w,float elong,float energy,float pigment)const{
            if(energy<.004f)return;
            P ray=p-eye;
            float range=ray.len();
            if(range<limit || range>1.43f)return;
            // Depth is measured at the sprite centre. The entire triangle lies
            // in the tangent plane and is at least this far from the eye.
            energy*=easeBloom((range-limit)*10.f)*fade;
            // Draw a thin converging shell from beyond the hand, never from
            // the lens. The same seed reverses as the current song finishes.
            if(id>=26 && energy>.001f){
                float toward=1.f-easeBloom((gather-.83f*Orbit::hash(9679u+unsigned(id+517)*137u+side*917u))*5.85f);
                if(toward>0){
                    float seed=Orbit::hash(id+9679);
                    P d=ray*(1.f/range);
                    P u=unit(cross(d,{0,1,0}),{1,0,0});
                    P v=cross(u,d);
                    const float depth=toward*(.16f+.38f*seed);
                    const float arc=toward*(seed-.50f);
                    p=p+d*depth+u*(arc*.16f)+v*(arc*.083f);
                    ray=p-eye;range=ray.len();
                }
            }
            if(energy<.004f)return;
            const P dir=ray*(1.f/range);
            P u=cross(dir,tangent);
            const float ortho=u.sq();
            if(ortho<.0001f)u=cross(dir,fabsf(dir.y)<.9f ? P{0,1,0}:P{1,0,0});
            u=unit(u,{1,0,0});
            const P v=cross(u,dir);
            float size=std::min(.0052f,range*w*1.47f);
            P along=v*(size*(1.f+elong*std::min(1.f,ortho*2.6f)));
            P across=u*size;
            const P low=p-along*.60f;
            const P tri[]={low-across,low+across,p+along*1.18f};
            // Neutral rows from the same atlas as the main cloud. Keep
            // sufficient padding for the two bevelled sides of each mote.
            const float x=(49.5f+(id&1))*(1.f/64.f);
            const float y=1.f-(7.5f+((id>>2)&3))*(1.f/16.f);
            const float uv=.0102f;
            const float tx[]={x-uv,x+uv,x};
            const float ty[]={y-2.f*uv,y-2.f*uv,y+3.933333f*uv};
            const P c=mix(body,edge,pigment)*(energy*(id<26?1.46f:1.38f));
            for(int t=0;t<3;t++){
                Vertex& q=out[3*id+t];
                q.x=tri[t].x;q.y=tri[t].y;q.z=tri[t].z;
                q.u=tx[t];q.v=ty[t];q.r=c.x;q.g=c.y;q.b=c.z;q.a=1.f;
            }
        }
    };
    static void draw(Vertex* dst,const float* e,unsigned mask,float gain,P tint,P accent,const float* finger){
        std::memset(dst,0,sizeof(Vertex)*vertices);
        if(!e || !(mask&3u) || !(e[11]>.5f) || !(e[29]>.5f) || e[30]>1.5f ||
            !finite(e[23]) || e[23]<.5f || e[23]>1.25f)return;
        const P eye=Reach::read(e+24);
        if(!finite(eye.x)||!finite(eye.y)||!finite(eye.z))return;
        const float limit=std::max(.23f,Reach::clearance(e[23]-1.f));
        const float ageFade=1.f-easeBloom((e[23]-1.125f)*8.f);
        const float gather=sat(gain);
        const P white{1.f,1.f,1.f};
        const P hue=mix(clean(tint),white,.29f),flash=mix(clean(accent),white,.17f);
        for(int side=0;side<2;side++){
            if(!(mask&(1u<<side)))continue;
            const float* h=e+32+80*side;
            if(!finite(h[0])||h[0]<.5f||!finite(h[1])||h[1]<0.f)continue;
            P pos[26];
            for(int j=0;j<26;j++)pos[j]=Reach::read(h+2+j*3);
            const P palm=pos[0],wrist=pos[1];
            if(!valid(palm)||!Reach::inReach(palm,eye)||!segment(palm,wrist,.155f))continue;
            const Ink a{eye,hue,flash,limit,ageFade,gather,unsigned(side),dst+stride*side};
            bool live[5]{};
            float hit[5]{},pressure=0;
            int first=-1,last=-1;
            for(int d=0;d<5;d++){
                const int begin=d?5*d+1:2;
                const int tip=5+5*d;
                bool good=segment(pos[begin],palm,.145f)&&Reach::pad(h+2,d,palm,pos[tip]);
                for(int i=begin+1;i<=tip&&good;i++)
                    good=segment(pos[i],pos[i-1],(i==begin+1)?.114f:.078f) && (pos[i]-palm).sq()<.0625f;
                if(!good)continue;
                live[d]=true;
                hit[d]=finger?sat(finger[side*5+d]):0.f;
                pressure=std::max(pressure,hit[d]);
                if(d>0){if(first<0)first=d;last=d;}
            }
            // Need at least two measured knuckles, including for a pinch.
            // No procedural fingers, mirrored sides or remembered past pose.
            if(first<0||first==last)continue;
            const P left=pos[5*first+2],right=pos[5*last+2];
            P across=right-left;
            if(across.sq()<.000045f)continue;
            float scale=std::clamp(across.len()/(.022f*(last-first)),.72f,1.33f);
            across=unit(across,{1,0,0});
            P forward=(left+right)*.5f-wrist;
            P surface=cross(across,forward);
            if(surface.sq()<.00015f)continue;
            surface=unit(surface,{0,1,0});
            forward=cross(surface,across);
            const float clock=h[1]*1.52f;
            const float c=cosf(clock),s=sinf(clock);
            // Permanent sample identities keep the constellation stationary
            // on the hand. Only the light through its threads breathes.
            auto hash=[side](int slot){return Orbit::hash(9679u+unsigned(slot)*137u+side*917u);};
            auto form=[&](int id){
                return easeBloom((gather-.83f*hash(id+517))*5.85f);
            };
            a.emit(0,palm,forward,.0053f,.22f,.49f+.21f*pressure,.17f);
            a.emit(1,wrist,forward,.0047f,.2f,.32f+.15f*gather,.11f);
            for(int d=0;d<5;d++)if(live[d]){
                const int tip=5+5*d;
                float f=hit[d];
                const float wave=s*(.52f-.21f*d)+c*(d%2?.47f:-.47f);
                for(int j=d?5*d+1:2;j<=tip;j++){
                    const bool pad=j==tip;
                    P t=unit(pos[j]-pos[j==2||j==5*d+1?0:j-1],forward);
                    float intensity=pad?.91f+.57f*f:(.22f+.23f*hash(j))*(.27f+.73f*gather+.42f*f);
                    a.emit(j,pos[j],t,pad?.0061f:.0048f,pad?.2f:.44f,intensity,pad?.14f+.77f*f:.12f+.48f*f);
                }
                // Two illuminated wisps run on opposite edges of each digit.
                // They turn in 3D with the actual knuckles rather than being
                // drawn as continuations of the screen-space fingertip.
                for(int k=0;k<3;k++){
                    P start=pos[tip-3+k],end=pos[tip-2+k];
                    P tangent=unit(end-start,forward);
                    P sideDir=d?across:forward;
                    P normal=unit(cross(sideDir,tangent),surface);
                    P sideway=cross(tangent,normal);
                    for(int j=0;j<12;j++){
                        int id=26+d*36+k*12+j;
                        float phase=form(id),seed=hash(id);
                        if(phase<.001f)continue;
                        float u=(j/2+.075f+.85f*seed)*(1.f/6.f);
                        float p=(k+u)*(1.f/3.f);
                        float sign=j%2?1.f:-1.f;
                        float ring=scale*(d?.0073f:.0087f)*(1.f-.27f*p-.45f*easeBloom((p-.83f)*6.f));
                        float shell=(.14f+.92f*hash(id+36))*(1.f+.95f*(1.f-phase));
                        float slope=(p-.5f)*.76f+seed*1.4f-.73f;
                        P x=mix(start,end,u)+sideway*(ring*sign*shell)+normal*(ring*slope*sign);
                        float bright=.18f+.83f*seed*seed+.21f*seed*wave*(p-.5f);
                        float shine=bright*(.78f+.23f*p+f*p)*phase;
                        bool star=hash(id+951)<.59f;
                        float width=star?.0047f+.0015f*seed:.0035f+.0011f*seed;
                        float strand=star?.08f:1.7f+2.4f*seed;
                        a.emit(id,x,tangent,width,strand,shine,.06f+.66f*p*f+.13f*p);
                    }
                }
                if(!d)continue;
                // The back of the hand is a fan of soft streams which start
                // across the wrist, cross the metacarpals and open at the MCP.
                P base=pos[5*d+1],joint=pos[5*d+2];
                float edge=(d-2.5f)*(1.f/1.5f);
                P start=wrist+across*(edge*.023f*scale);
                for(int j=0;j<24;j++){
                    int id=206+(d-1)*24+j;
                    float phase=form(id);
                    if(phase<.001f)continue;
                    float seed=hash(id);
                    float t=(j/2+.13f+seed*.74f)*(1.f/12.f);
                    float outer=1.f-t;
                    const float hump=t*outer*4.f;
                    const float sign=(j&1)?1.f:-1.f;
                    const float spread=(.0019f+.0077f*seed)*(1.f+1.3f*(1.f-phase));
                    P x=start*(outer*outer)+base*(.5f*hump)+joint*(t*t);
                    x=x+across*((spread*sign+edge*.0039f*hump)*scale)
                       +surface*((.0027f+.006f*hump+.017f*(hash(id+321)-.5f))*sign*scale);
                    P tangent=unit((base-start)*outer+(joint-base)*t,forward);
                    const float value=(.22f+.55f*seed*seed)*phase*(1.f+.52f*t*f+.13f*wave);
                    const bool point=hash(id+838)<.51f;
                    a.emit(id,x,tangent,point?.0059f:.0043f,point?.05f:2.5f+3.4f*hash(id+984),value,.05f+.34f*f);
                }
            }
            if(live[0]){
                for(int j=0;j<18;j++){
                    const int id=302+j;
                    float phase=form(id);
                    if(phase<.001f)continue;
                    float seed=hash(id),t=(j/2+.25f+.5f*seed)/9.f;
                    const float q=t*(1.f-t);
                    P root=wrist-across*(.021f*scale);
                    P p=mix(root,pos[3],t)+surface*((j%2?.009f:-.009f)*hash(id+484)*scale)
                        +across*((seed-.5f)*.018f-.025f*q);
                    a.emit(id,p,unit(pos[3]-root,forward),.0048f,hash(id+771)>.46f?.25f:1.3f+3.8f*seed,
                           (.13f+.62f*seed*seed)*phase,.09f+.48f*hit[0]);
                }
            }
        }
    }
};
