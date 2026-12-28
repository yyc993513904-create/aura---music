#pragma once
// Two independent strike envelopes, then a shared reflection for a chord.
// The 70/30 split is in normalized art controls (light vs bending); the
// displacement is calibrated in cloud radii, never in camera motion.
struct Resonance {
    static constexpr float lightShare=.70f, bendShare=.30f, window=.090f;
    struct Voice {
        float spot=0,hot=0,body=0,age=1;
        bool waiting=false;
    } lane[2]{};
    unsigned hits=0;
    bool duet=false;
    float joint=0,air=0,light=0,bend=0,sky=0;
    void advance(float dt,const NearSilk& silk,bool allowed) {
        hits=0;duet=false;
        const float decay=expf(-dt*8.6f),tail=expf(-dt*4.5f);
        const float follow=-expm1f(-dt*23.f);
        joint*=expf(-dt*2.9f);
        for(int j=0;j<2;j++){
            auto& v=lane[j];
            v.age=min(1.f,v.age+dt);v.hot*=decay;
            if(!allowed||v.age>window||!silk.active||silk.stretching)v.waiting=false;
            const float a=allowed?silk.attack[j]:0.f;
            if(a>0.f){
                hits|=1u<<j;
                v.age=0;v.waiting=true;v.spot=clamp(silk.site[j],-1.f,1.f);
                // Reserve contrast for the next note without stacking flashes.
                v.hot=min(1.f,.47f+.46f*a+.10f*v.hot);
            }
            v.body+=(v.hot-v.body)*follow;
            if(v.hot<.001f)v.hot=0;
            if(v.body<.001f)v.body=0;
        }
        if(hits&&lane[0].waiting&&lane[1].waiting){
            lane[0].waiting=lane[1].waiting=false;
            duet=true;
            joint=min(1.f,.51f+.43f*min(lane[0].hot,lane[1].hot)+.15f*joint);
        }
        // A soft wash in existing folds. No new geometry, lights or pass.
        air+=(joint-air)*(1.f-tail*tail*tail);
        if(max(air,joint)<.001f)air=joint=0;
        light=lightShare*max(lane[0].hot,lane[1].hot);
        bend=bendShare*max(lane[0].body,lane[1].body);
        sky=lightShare*min(1.f,air+.19f*joint);
    }
    // Overlay broad asymmetric patches on the actual music-driven body.
    // Zero away from the original luminous mass. Translation is shared by
    // all corners of each primitive, so halos stay aligned and keep size.
    inline float field(float x,float y,float z,float& dx,float& dy)const{
        const float yy=y-.16f*x;
        float glow=0;
        for(int j=0;j<2;j++){
            const auto& v=lane[j];
            if(v.body==0&&v.hot==0)continue;
            const float a=x-.65f*v.spot,b=yy+.13f*v.spot;
            const float u=max(0.f,1.f-.51f*a*a-.76f*b*b-.18f*z*z);
            const float w=u*u;
            const float turn=w*bendShare*(1.43f*v.body+.19f*v.hot);
            dx-=turn*(.24f*b+.046f*v.spot);
            dy+=turn*(.153f+.13f*a);
            glow=max(glow,w*v.hot);
        }
        return 1.34f*lightShare*glow;
    }
};
