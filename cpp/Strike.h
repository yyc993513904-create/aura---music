#pragma once
#include <cmath>

// One palm, one stream of positions in metres (+Y up). No audio or tempo
// enters this detector. A stroke is provisional until Hands checks intent.
struct HandStrike {
private:
    bool newTrack=true, tracking=false, armed=false, falling=false;
    double last=0, ready=0, started=0, emitted=-100, braking=0;
    float px=0,py=0,pz=0,sx=0,sy=0,sz=0,top=0,bottom=0,tx=0,tz=0;
    float v=0,peak=0,lateral=0;
    void begin(double t,float x,float y,float z) {
        newTrack=true; tracking=true; armed=falling=false; last=t; ready=t+.052;
        sx=px=tx=x; sy=py=top=bottom=y; sz=pz=tz=z;
        peak=v=0; braking=0;
    }
public:
    float step(double nowSeconds,bool valid,float x,float y,float z) {
        const double t=nowSeconds;
        if (!valid || !std::isfinite(t) || !std::isfinite(x) ||
            !std::isfinite(y) || !std::isfinite(z)) {tracking=false;return 0;}
        const double elapsed=t-last;
        if (tracking && elapsed==0) return 0;
        const float dt=float(elapsed), dx=x-px,dy=y-py,dz=z-pz;
        const float jump=.036f+dt*3.05f;
        if (!tracking || dt<0 || dt>.080f || dx*dx+dy*dy+dz*dz>jump*jump) {
            if (dt<0) emitted=-100;
            begin(t,x,y,z);
            return 0;
        }
        last=t; px=x; py=y; pz=z;
        const float a=-std::expm1(-dt/.013f), b=-std::expm1(-dt/.017f);
        float before=sy;
        sx+=a*(x-sx);sy+=a*(y-sy);sz+=a*(z-sz);
        v+=b*((before-sy)/dt-v); // Positive when travelling down.
        if (sy<bottom) bottom=sy;
        if (!armed) {
            // No response at reacquisition. Re-arm only after a real lift.
            if (sy-bottom<.026f && !(newTrack && t>ready+.090 && std::fabs(v)<.065f)) return 0;
            newTrack=false;
            armed=true;top=sy;tx=sx;tz=sz;
        }
        if (sy>=top) {
            top=sy;tx=sx;tz=sz;falling=false;peak=0;braking=0;
            return 0;
        }
        if (!falling) {
            if (v<.098f) return 0;
            falling=true;started=t;peak=v;braking=0;bottom=sy;lateral=0;
        }
        const float u=sx-tx,w=sz-tz;
        lateral=std::fmax(lateral,u*u+w*w);
        if (v>peak) peak=v;
        if (v<(peak<.42f?.15f:.33f)*peak) braking+=dt; else braking=0;
        const float drop=top-bottom;
        // Detect braking near the low point; don't wait for a large upswing.
        // Require sustained braking to avoid firing on one duplicated sample.
        const bool stopped=braking>=(peak<.42f?.025:.018) || sy-bottom>.0035f;
        const double duration=t-started;
        if (!stopped && duration<.50) return 0;
        // Reject sideways arcs even when they end directly below their start.
        const bool hit=stopped && duration>=.026 && duration<.50 &&
            drop>=.039f && peak>=.15f && drop>=.105f*duration &&
            lateral<.80f*drop*drop && t>=ready && t-emitted>=.123;
        const float impact=peak;
        falling=false;peak=0;braking=0;
        if (drop>=.034f) armed=false;
        else {top=sy;tx=sx;tz=sz;}
        if (!hit) return 0;
        emitted=t;
        return std::fmin(1.f,.30f+3.f*(drop-.034f)+.20f*impact);
    }
};
