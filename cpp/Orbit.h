#pragma once
#include "Hands.h"

// Sampling the C folds into a small smooth lattice removes trigonometry from
// the per-vertex path. Hashes distribute permanent motes, never musical states.
struct Orbit {

    bool comfort=true;
    float time=0,travel=0;
    static float mixf(float a,float b,float w){return a+(b-a)*w;}
    static float sqr(float x){return x*x;}
    static float hash(unsigned x){
        x^=x>>16;x*=0x7feb352du;x^=x>>15;x*=0x846ca68bu;x^=x>>16;
        return float(x>>8)*(1.f/16777216.f);
    }
    struct Ring { float x,y,z,cr, cg, cb, wave, mask; };
    // Sample only the analytical idle drift at two neighboring times.
    // Only slow ambient motion survives in the four outer folds.
    struct Basis {float x,y,z,gloss,light,mask;};
    Basis lane(float u,float v,float side,float layer,float time,float travel) const {
        // Fixed, world-space folds run clockwise around the listener.
        float seed=1.5f*layer+side*.88f;
        float drift=.16f*time+.23f*sinf(.65f*travel+seed);
        float yaw=.332f+1.36f*u+1.52f*u*u+.032f*sinf(drift+seed)+layer*.045f;
        float a=5.45f*yaw+seed+.48f*drift, b=2.72f*yaw-.35f*drift+seed;
        float f=sin(a),g=cos(b),curl=sin(2.1f*a+.65f*g+.29f*drift);
        float half=.121f+.039f*sin(b+.53f)+.028f*layer;
        float start=easeBloom(u*5.75f)*easeBloom((1-u)*6.5f);
        float lat=side*(.238f-.522f*layer+.149f*g+.083f*f+.016f*curl)+.084f*sin(3.71f*yaw+drift+side*.44f);
        float bend=.59f*curl+.4f*g+.25f*sin(drift);
        float curve=v;
        float radius=25.f+7.5f*layer+3.0f*f+2.4f*curve*g+1.45f*curl;

        // Hold the breathing folds clear of the axis of the main cloud.
        float sign=layer>.5f?-1.f:1.f;
        float shelf=sign*(.247f+.050f*cos(4.75f*yaw+seed)+.036f*sin(8.2f*yaw+seed*.7f))
                     +.028f*sin(3.71f*yaw+drift+side*.44f);
        float blend=easeBloom((u-.30f)*4.2f);
        lat=mixf(shelf,lat,blend);
        float dx=0,dy=0,swell=0,light=0;
        // Retain the two slowly evolving twists within each C fold.
        for(int h=0;h<2;h++){
            float site=h?.123f:.232f;
            float x=(u-site)/.071f;
            float d=(yaw-(.332f+1.36f*site+1.52f*site*site+.032f*sinf(drift+seed)+layer*.045f));
            float e=half*(curve+.22f*bend*v*v)+.018f*sin(drift*1.8f+seed);
            float weight=expf(-.60f*x*x-13.f*e*e);
            float memory=.315f+.085f*sinf(.65f*drift+seed+h*2.6f);
            float mass=memory*weight;
            float polarity=h?1.f:-1.f;
            float turn=mass*(2.78f+.28f*sinf(drift*2.3f+seed)+.26f*bend+.18f*curve)*polarity;
            float radial=1.f-.22f*mass;
            float unit=radial*cosf(turn)-1.f, ortho=radial*sinf(turn);
            dx+=unit*d-ortho*e;
            dy+=ortho*d+unit*e+mass*polarity*.031f;
            swell+=mass;
            light+=mass*(.88f+.12f*cos(6.f*curve+.46f*x+drift));
        }
        yaw+=dx+.021f*curve*f+.008f*g*v*v;
        lat+=sign*(dy+half*(curve+.22f*bend*v*v));
        radius+=swell*(1.55f*curve+.75f*f);
        float h=radius*cos(lat);
        float dot=1.f/(1.f+5.8f*sqr(curve-.15f*f));
        float lum=(.136f+.91f*light)*dot;
        float gloss=(.87f+.16f*sin(13.f*u+.27f*travel+seed))*.88f;
        float vis=mixf(1.0f,1.22f,easeBloom((.22f-u)*7.f));
        start=easeBloom(u*10.8f)*easeBloom((1-u)*6.5f);
        const float sx=side*sinf(yaw), sz=-cosf(yaw),y=radius*sinf(lat);
        return {sx*h,y,sz*h,gloss,lum,start*vis};
    }


    static constexpr int cols=52,rows=5;
    Ring grid[4][cols+1][rows];
    struct Band {
        Basis b[2][cols+1][rows];
        float lo=0,hi=0;
        int first=0;
    } band[4]{};
    void updateGrid(int k,float side){
        constexpr float stride=.050f;
        auto& cache=band[k];
        auto fill=[&](int page,float t){
            const float at=travel+(t-time)*.118f;
            for(int j=0;j<=cols;j++)for(int l=0;l<rows;l++)
                cache.b[page][j][l]=lane(float(j)/cols,(l-2)*.65f,side,k>>1,t,at);
        };
        // Stagger the four folds. Ignore discontinuous time when resuming.
        if(cache.hi==0||time>=cache.hi+stride||time<cache.lo){
            cache.lo=time;cache.hi=time+stride*(k+1)*.25f;cache.first=0;
            fill(0,cache.lo);fill(1,cache.hi);
        }else if(time>=cache.hi){
            cache.lo=cache.hi;cache.hi+=stride;cache.first^=1;
            fill(1-cache.first,cache.hi);
        }
        float w=(time-cache.lo)/(cache.hi-cache.lo);
        for(int j=0;j<=cols;j++)for(int l=0;l<rows;l++){
            const auto& a=cache.b[cache.first][j][l];
            const auto& b=cache.b[1-cache.first][j][l];
            float gloss=mixf(a.gloss,b.gloss,w);
            grid[k][j][l]={
                mixf(a.x,b.x,w),
                mixf(a.y,b.y,w),
                mixf(a.z,b.z,w),
                gloss,gloss,gloss,mixf(a.light,b.light,w),a.mask};
        }
    }
    // Deliberately no audio, beat-grid, track ID or play state argument.
    void prepare(float dt,bool gentle,float ramp){
        comfort=gentle;time+=dt;travel+=dt*.118f;
        if(ramp<.80f)return;
        for(int k=0;k<4;k++)updateGrid(k,(k==0||k==3)?-1.f:1.f);
    }
    static Ring blend(const Ring& a,const Ring& b,float t){
        return {mixf(a.x,b.x,t),mixf(a.y,b.y,t),mixf(a.z,b.z,t),
                mixf(a.cr,b.cr,t),0,0,mixf(a.wave,b.wave,t),mixf(a.mask,b.mask,t)};
    }
    Ring sample(int k,float u,float v)const{
        float x=clamp(u,0.f,1.f)*cols,y=clamp(v/.65f+2,0.f,4.f);
        int j=min(cols-1,int(x)),l=min(3,int(y));
        auto &a=grid[k][j],&b=grid[k][j+1];
        return blend(blend(a[l],a[l+1],y-l),blend(b[l],b[l+1],y-l),x-j);
    }
};
