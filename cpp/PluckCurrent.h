#pragma once
// Angular momentum lives in the cloud solver. Press events add impulse;
// the music continues to advect and stretch the same two local eddies.
// No trail vertices, hand coordinates, clip clock or cue IDs are used.
struct PluckCurrent {
    struct Eddy {
        float spin=0, pressure=0, turn=0, size=0, target=0, lateral=0;
        float cx=0,cy=0, lift=0, cs=1, sn=0, envelope=0;
    } side[2];
    float activity=0;
    void push(int hand,float strength,float site,float tangent,float down){
        auto& w=side[hand];
        float s=clamp(site,-1.f,1.f);
        // Mirror normal downstrokes; a side brush contributes its own sign.
        float sense=(hand==0?1.f:-1.f);
        float a=clamp(strength,0.f,1.f);
        float signedPush=clamp(sense*(.35f+.65f*max(0.f,down))+1.15f*tangent,-1.2f,1.2f);
        float impulse=.175f+.42f*a;
        float roll=impulse*signedPush;
        w.spin=clamp(w.spin+roll*(1.f-.56f*max(0.f,(roll>=0.f?1.f:-1.f)*w.spin)),-1.42f,1.42f);
        w.pressure+=impulse*(1.f-w.pressure);
        w.target=1.45f*s-.47f*sense;
        if(w.size<.001f)w.lateral=w.target;
    }
    void evolve(float dt,float bass,float air,float onset,float breath){
        activity=0;
        for(int i=0;i<2;i++){
            auto& w=side[i];
            if(w.pressure<.00035f&&abs(w.spin)<.00035f&&w.size<.00035f){w={};continue;}
            w.spin*=expf(-dt*(.65f+.23f*air));
            w.pressure*=expf(-dt*(.72f+.19f*bass));
            w.lateral+=(w.target-w.lateral)*(1.f-expf(-4.6f*dt));
            w.size+=(w.pressure-w.size)*(1.f-expf(-(w.pressure>w.size?5.6f:2.18f)*dt));
            float drive=1.37f+.66f*bass+.87f*air+.53f*onset;
            w.turn=remainderf(w.turn+dt*w.spin*drive,6.2831853f);
            w.cs=cosf(w.turn);w.sn=sinf(w.turn);
            const float sign=i?1.f:-1.f;
            w.cx=w.lateral+.24f*w.sn+.18f*sign*breath;
            w.cy=.25f+.33f*(1.f-w.cs)+.22f*sign*w.sn;
            w.lift=.31f+.41f*breath+.28f*onset;
            w.envelope=min(1.f,w.size*(1.04f+.20f*breath+.12f*onset));
            activity=max(activity,w.envelope);
        }
    }
    // Compact 3-D vorticity. The main solver removes net translation and
    // bounds acceleration/velocity after all musical and hand forces combine.
    inline void spinForce(float x,float y,float z,float pitch,float emphasis,
                          float& ax,float& ay,float& az)const{
        for(const auto& w:side){
            float u=x-w.cx,v=y-w.cy,d=z+.23f*w.sn;
            float r=1.f/(1.f+.27f*u*u+.32f*v*v+.22f*d*d);
            float k=r*r*(.87f+.35f*pitch+.44f*emphasis);
            float angular=3.95f*w.spin*k;
            float shear=w.size*k*(1.38f+w.lift);
            ax+=angular*(-v+.28f*d)+shear*(.69f*w.cs*u+.59f*w.sn*v);
            ay+=angular*(u+.19f*d)+shear*(.59f*w.sn*u-.69f*w.cs*v+.27f*w.lift);
            az+=angular*(-.28f*u-.19f*v)+.42f*shear*(w.sn*v-w.cs*u);
        }
    }
    // The luminous fluid has eight folded surfaces. Each samples the same
    // low-frequency motion as the parcels, with its own depth and shear.
    inline void roll(float& x,float& y,float& z,float band,float flank)const{
        if(activity<.00035f)return;
        // Offset the folding phase through depth, so overlaps remain soft.
        const float phase=(band-.5f)*.80f+.25f*flank;
        float dx=0,dy=0,dz=0,weight=0;
        for(const auto& w:side){
            const float u=x-1.59f*w.cx,v=y-1.26f*w.cy,h=z+5.7f;
            const float q=1.f/(1.f+.066f*u*u+.098f*v*v+.039f*h*h);
            float flow=w.envelope*q*q;
            weight+=flow;
            float c=w.cs-phase*w.sn-.46f*phase*phase*w.cs;
            float s=w.sn+phase*w.cs-.46f*phase*phase*w.sn;
            float radial=.25f*c+.14f*flank;
            float bend=.44f*s+.13f*w.spin;
            dx+=flow*(radial*u-bend*v+.35f*c*h+.31f*s*flank);
            dy+=flow*(bend*u-radial*v+.61f*c*flank+.54f*w.lift+.27f*s*h);
            dz+=flow*(.63f*s*u-.28f*c*v+.70f*flank+.23f*band);
        }
        // Saturate overlapping currents without flattening the free wake.
        float soft=1.f/(1.f+.29f*weight*weight);
        x+=1.28f*dx*soft;y+=1.46f*dy*soft;z+=1.18f*dz*soft;
    }
};
