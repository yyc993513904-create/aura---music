#pragma once
// Passive layers only. No controllers, travel, user velocity or gesture clock.
struct TransitSpace {
    using P=Reach::P;
    static constexpr float tau=6.28318530718f;
    double life=0;
    float signal=0,air=0;
    void advance(float dt,const Music& m){
        life+=dt;
        signal=clamp(m.kickLight+.62f*m.tickLight+.55f*m.impulse,0.f,1.f);
        air+=(-expm1f(-dt*3.f))*(clamp(.53f*m.lead+.43f*m.breath+.32f*m.density,0.f,1.f)-air);
    }
    void curtains(Vertex* vertex,P pivot,float gate,P base,P neighbour,P hot,
                  const MusicLight* light,float resonance)const{
        static_assert((10*33+2*49)*5==HAND_START-FLOW_START);
        if(gate<.00001f){memset(vertex,0,(HAND_START-FLOW_START)*sizeof(Vertex));return;}
        const float drift=float(fmod(life,4096.*tau));
        const float force=clamp(resonance,0.f,1.f);
        for(int l=0;l<12;l++){
            const int samples=l<10?33:49;
            const float volume=21.5f+5.3f*Orbit::hash(l+193);
            const float loc=(l+.3f+.36f*Orbit::hash(l+406))/12.f,z=volume*(loc-.67f);
            const unsigned id=311u*l;
            const float a=Orbit::hash(id+923),b=Orbit::hash(id+176);
            const float seed=Orbit::hash(id+503)*tau;
            const float pos=.49f+float(l%6)*1.0472f+((l/6)?.47f:0.f)+.65f*(a-.5f);
            const float phase=seed+drift*float(4+l%5)/64.f;
            const float driftRate=drift*float(3+l%7)/64.f;
            const float focus=.62f+.45f*air+.18f*sinf(phase);
            const float fade=easeBloom(loc*6.f)*easeBloom((1.f-loc)*6.f);
            const float lightness=gate*fade*(.78f+.19f*signal+.68f*force);
            const P hue=base*(1-a)+neighbour*a;
            const float height=.22f+.14f*b;
            const float pitch=.6f+.44f*air+.29f*a;
            const float flow=2.f;
            for(int k=0;k<samples;k++){
                const float u=float(k)/(samples-1),t=2*u-1;
                const float ripple=sinf(t*5.6f+phase);
                const float fold=cosf(3.6f*t-driftRate+seed+pitch*.41f*ripple);
                const float wrinkle=sinf(t*8.1f+seed+1.10f*fold+.25f*driftRate);
                const float angle=pos+t*(1.31f+.36f*b)+
                    (.115f+.035f*air)*fold+.085f*cosf(phase)+.038f*wrinkle;
                const float x=cosf(angle),y=sinf(angle);
                const P radial{x,y,0},tangent{-y,x,0};
                // The shortest radius is outside the local instrument.
                const float radius=(4.72f+2.17f*b+.45f*fold+.22f*ripple)*(1+.10f*wrinkle+.025f*signal);
                const float along=z+flow*t+.81f*fold+.49f*ripple+.15f*wrinkle;
                P q=radial*radius+P{0,0,along};
                const float width=radius*height*(.85f+.28f*fold+.17f*ripple);
                P wing=((radial*(.98f+.15f*wrinkle)+tangent*(.28f*ripple)+P{0,0,-.52f*fold})*width);
                P bow=((tangent*(.29f*fold)+P{0,0,.36f*ripple})*width);
                // Apparent brightness is bounded when two layers overlap.
                const float veil=.56f+.22f*fold+.14f*wrinkle+.12f*ripple;
                const float rim=(.18f+.22f*u+.17f*easeBloom(.52f+.48f*ripple))*.76f;
                const P color=hue*(1.f-rim)+hot*rim;
                float level=(.76f+focus*.79f)*lightness*LightBands::cap(u)*veil;
                level*=1.f-.43f*easeBloom((6.f-abs(along))*.16f);
                LightBands::writeColumn(vertex,pivot+q,wing,bow,u,level,color,ripple,l&1,light,14+l,5);
                vertex+=5;
            }
            // Smooth only the world sheets. Keep outer edges and the two
            // ends intact. Use unfiltered neighbours for a symmetric kernel.
            Vertex* begin=vertex-samples*5;
            for(int j=0;j<5;j++){
                P prev{begin[j].x,begin[j].y,begin[j].z};
                for(int k=1;k<samples-1;k++){
                    Vertex& v=begin[k*5+j];const Vertex& next=begin[k*5+j+5];
                    const P original{v.x,v.y,v.z};
                    const P softened=original*.46f+(prev+P{next.x,next.y,next.z})*.27f;
                    v.x=softened.x;v.y=softened.y;v.z=softened.z;prev=original;
                }
            }
        }
    }
};
