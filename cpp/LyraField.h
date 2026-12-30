#pragma once
// A point is only moved in the presentation mesh. The 6.0 integrator and
// the headset camera never consume this warp. Both eyes see the same world.
struct LyraField {
    using P=Reach::P;
    static float sat(float v){return clamp(v,0.f,1.f);}
    static float slide(float dt,float tau){return -expm1f(-dt/tau);}
    static P mix(P a,P b,float t){return a+(b-a)*t;}
    static P unit(P p,P fallback){return LightBands::unit(p,fallback);}
    static P dye(int v){
        P p={float((v>>16)&255),float((v>>8)&255),float(v&255)};
        float m=max(p.x,max(p.y,p.z));
        if(m<7.f)return {.72f,.72f,.72f};
        return p*(.89f/m)+P{.055f,.055f,.055f};
    }
    struct Palette{
        P env{.33f,.43f,.67f},body{.43f,.7f,.95f},neighbor{.65f,.53f,.88f},accent{.83f,.87f,.96f},high{.94f,.97f,1};
        float mono=0,weight=0;
    } paint{},goal{};
    int colors[6]{};
    bool has=false;
    void pigment(float dt,const float* e,float ramp){
        if(e && e[16]==-7.f){
            bool changed=!has;
            for(int i=0;i<6;i++){int value=int(clamp(e[17+i],0.f,16777215.f));changed|=colors[i]!=value;colors[i]=value;}
            if(changed){
                auto hue=[&](int k){return dye(colors[k]);};
                goal={hue(0),hue(1),hue(2),hue(3),mix(hue(4),{1,1,1},.54f),float(colors[5]!=0),1.f};
                if(goal.mono>0){
                    P s{.79f,.79f,.79f};goal.env=goal.neighbor=goal.body=s;
                    goal.accent=goal.high={1,1,1};
                }
                if(!has && ramp<.72f)paint=goal;
                has=true;
            }
        }else if(e && e[16]==-9.f){has=false;goal=Palette{};}
        const float f=slide(dt,1.45f);
        paint.body=mix(paint.body,goal.body,f);paint.neighbor=mix(paint.neighbor,goal.neighbor,f);
        paint.env=mix(paint.env,goal.env,f);paint.accent=mix(paint.accent,goal.accent,f);
        paint.high=mix(paint.high,goal.high,f);paint.mono+=(goal.mono-paint.mono)*f;
        paint.weight+=(goal.weight-paint.weight)*f;
    }
    TransitSpace current{};
    NearSilk silk{};
    Resonance sound{};
    P eye{0,1.65f,0},centre{0,1.65f,-6};
    bool centered=false;
    float entrance=0,song=0,wind=0,constellation=0,lifetime=0;
    void step(float dt,const float* e,const Ensemble& g,float ramp,const Music& m){
        pigment(dt,e,ramp);
        entrance=easeBloom((ramp-.68f)/.32f);
        const bool deck=e&&e[30]==2.f;
        const bool allowed=e&&ramp>=.999f&&e[11]>.5f&&e[29]>.5f&&e[30]==1.f&&g.enabled&&g.registered;
        const bool disabled=e&&e[30]<.5f&&ramp>=.999f&&e[31]>.5f;
        if(g.registered)eye=g.view.eye;
        if(ramp<.01f){
            current=TransitSpace{};silk=NearSilk{};sound=Resonance{};
            centered=false;lifetime=constellation=0;
        }
        if(disabled){silk=NearSilk{};sound=Resonance{};}
        silk.step(dt,e,g,allowed,deck,m);
        sound.advance(dt,silk,allowed);
        current.advance(dt,m);
        song=clamp(.31f*m.bell+.46f*m.lead+.3f*m.rhodes+.14f*m.impulse,0.f,1.f);
        wind=clamp(m.breath*.57f+.24f*m.density+.35f*m.impulse,0.f,1.f);
        if(allowed&&g.near.live)lifetime=min(21.f,lifetime+dt*(1.f+.45f*song));
        if(e&&e[28]>.01f)lifetime=min(lifetime,21.f*(1.f-easeBloom(e[28])));
        constellation+=(easeBloom(lifetime/21.f)-constellation)*slide(dt,.14f);
    }
    void finish(Vertex* out,const Ensemble& g,const MusicLight& light){
        current.curtains(out+FLOW_START,{0,1.65f,0},entrance,paint.body,
          paint.neighbor,paint.accent,&light,sound.sky+.14f*sound.light);
        auto* held=out+BAND_START+SKY_BANDS;
        if(entrance<=.0001f)memset(held,0,HELD_BANDS*sizeof(Vertex));
        else {
            silk.draw(held,g,paint.body,paint.accent,paint.high,0.f);
            if(entrance<1.f)for(int i=0;i<HELD_BANDS;i++)held[i].a=float(held[i].a)*entrance;
        }
        memset(out+HAND_START,0,(TOTAL-HAND_START)*sizeof(Vertex));
    }
    // Robust estimate from the actual rendered matter, skipping the hand
    // donors and distant side folds. No fabricated sphere or head-locked sky.
    void locate(const Vertex* v,float dt){
        P sum{};float mass=0;
        auto& ids=Reach::map();
        for(int i=5;i<N;i+=37){
            if(ids.id[i]||Orbit::hash(i+191)<.196f)continue;
            auto& p=v[3*i];P loc={p.x,p.y,p.z};
            if(p.a<=0||loc.z>-.9f||loc.z<-31.f)continue;
            float lum=max({float(p.r),float(p.g),float(p.b)});
            if(lum<.009f)continue;
            float w=.16f+min(1.1f,lum);sum=sum+loc*w;mass+=w;
        }
        if(mass>2.f){
            P observed=sum*(1.f/mass);
            centre=centered?mix(centre,observed,slide(dt,.65f)):observed;
            centered=true;
        }
    }
    static inline void tone(Vertex& x,P hue,float opacity,float value){
        float l=max({float(x.r),float(x.g),float(x.b)});
        const float f=value*(1.f-opacity);
        float k=value*l*opacity;
        x.r=float(x.r)*f+hue.x*k;
        x.g=float(x.g)*f+hue.y*k;
        x.b=float(x.b)*f+hue.z*k;
    }
    static inline P pos(const Vertex& p){return {p.x,p.y,p.z};}
    static inline void putAt(Vertex& v,P d){v.x=d.x;v.y=d.y;v.z=d.z;}
    // Every 32 input particles produce halos for slots 2, 10 and 22.
    // Reuse the emitter's membership, not the ordinal of the packed quad.
    static int haloSource(int j){
        constexpr int rem[3]={2,10,22};
        return (j/3)*32+rem[j%3];
    }
    void transform(Vertex* mesh,float dt,const Ensemble& g,const FiveLight* five=nullptr){
        if(entrance<=.001f)return;
        locate(mesh,dt);
        const P ref=centre;
        const float radius=max(1.4f,abs(ref.z)*.39f);
        const float scale=1.f/radius;
        const float ink=paint.weight*entrance;
        const float sky=sound.sky*entrance;
        const float impulse=1.26f-.28f*sky;
        const bool playing=(sound.light+sound.bend+sky)>.0001f && centered;
        const auto& layout=Reach::map();
        const auto& masks=DustMask::get();
        P spectrum[16];
        for(int i=0;i<16;i++){
            float s=float(i)/15;
            spectrum[i]=mix(mix(paint.body,paint.neighbor,s),paint.accent,(.05f+.26f*song)*s*s);
        }
        // Soft projected shadow behind the palm. It changes radiance only:
        // no depth cutout, gaze cursor or hole through the stellar field.
        P shadeDir[2]{};float shadeWidth[2]{},shadeStart[2]{};
        unsigned palms=0;
        if(g.enabled)for(const auto& hand:g.near.hand)if(hand.live){
            P delta=hand.palm-eye;
            float depth=delta.len();
            if(depth<.225f||depth>1.25f)continue;
            shadeDir[palms]=delta*(1.f/depth);
            shadeStart[palms]=(depth+.095f)*(depth+.095f);
            shadeWidth[palms]=max(.76f,1.f-.025f/(depth*depth));palms++;
        }
        auto easeBehind=[&](P d){
            if(!palms)return 1.f;
            float sq=d.sq();if(sq<.106f)return 1.f;
            float feather=0;
            for(unsigned j=0;j<palms;j++){
                if(sq<shadeStart[j])continue;
                float dp=d.dot(shadeDir[j]);
                if(dp<=0 || dp*dp<sq*shadeWidth[j]*shadeWidth[j])continue;
                float v=(dp/sqrtf(sq)-shadeWidth[j])/(1.f-shadeWidth[j]);
                feather=max(feather,easeBloom(1.32f*v));
            }
            return 1.f-feather*(.36f+.33f*constellation);
        };
        // Match the ownership test at Reach::draw. A released strand can
        // be more than an arm's length away after the viewer steps back.
        // Distance must never reclassify it as part of the central body.
        const auto& reach=g.near;
        const bool hasReach=g.enabled&&reach.initialized;
        auto nearOwned=[&](int i){
            int slot=int(layout.id[i])-1;
            if(!hasReach || slot<0)return false;
            if(slot>=Reach::cloud)return reach.hand[(slot-Reach::cloud)/Reach::per].live;
            int cell=Reach::parcel(slot);
            if(Reach::core(cell))return reach.hand[cell&1].live;
            return reach.available>.65f || reach.available>.65f*Reach::seed(i+928);
        };
        auto sprite=[&](Vertex* v,int count,int index,bool close,int source){
            if(v->a<=0.f)return;
            P at=count==3?Reach::centre(v):(pos(v[0])+pos(v[3]))*.5f;
            P p=at-eye;float length2=p.sq();
            if(length2<.012f)return;
            const bool peripheral=source>=0 && masks.peripheral[source];
            float alpha=1.f;
            // Stable particle identities and soft depth thresholds. The
            // original cloud and every cover sample still evolve in full.
            if(count==3){
                const auto& a=masks.alpha[index+(v>=mesh+BASE_TOTAL?N:0)];
                const float weight=close?a.near:a.main;
                alpha+=(weight-alpha)*entrance;
                if(alpha<.0001f){memset(v,0,3*sizeof(Vertex));return;}
            }
            float light=0;
            if(playing&&!close){
                if(!peripheral){
                    const P d=(at-ref)*scale;
                    float dx=0,dy=0;
                    light=sound.field(d.x,d.y,d.z,dx,dy);
                    if(abs(dx)+abs(dy)>.000001f){
                        for(int k=0;k<count;k++){v[k].x+=dx*radius;v[k].y+=dy*radius;}
                    }
                }
                light+=sky*(peripheral?.53f:.39f);
                const float radiance=light*(count==4?2.39f:1.22f);
                alpha*=(1.f+radiance/(1.f+.115f*radiance));
            }
            // Keep the sides of each tinted cloud visible through its brighter crest.
            // One gain per quad, no camera-locked mask or extra luminous layer.
            if(count==4){
                const float remote=clamp((-p.z-2.6f)*.14f,0.f,1.f);
                const float peak=max({float(v->r),float(v->g),float(v->b)});
                const float shoulder=1.f+.11f*entrance*max(0.f,peak-1.03f);
                alpha*=(1.f+entrance*(.136f+.196f*remote))/shoulder;
            }
            if(!close && palms)alpha*=easeBehind(p);
            if(ink>.001f||alpha!=1.f||light>0.f||five){
                P hue=spectrum[(unsigned(index)*2654435761u)>>28];
                if(count==4){
                    // Tint by the depth of the emitter in the cloud. Broad,
                    // overlapping strata move with the music, not the gaze.
                    const float stratum=clamp(.48f+(at.z-ref.z)*.15f+(at.y-ref.y)*.08f,0.f,1.f);
                    hue=mix(hue,mix(paint.neighbor,paint.body,stratum),.47f);
                    hue=mix(hue,paint.high,.095f+.135f*stratum);
                }
                if(light>0.f)hue=mix(hue,paint.accent,min(.8f,light*.49f));
                const float amount=ink*(.80f+.20f*paint.mono)*(five&&!close?1.f-.77f*five->blend:1.f);
                // Primary dust and halos usually share a colour across the
                // entire primitive. Preserve nonuniform hand highlights.
                uint64_t rgba;memcpy(&rgba,&v->r,8);
                tone(*v,hue,amount,alpha);
                if(five&&!close&&!peripheral){
                    const P d=(at-ref)*scale;
                    float r=v->r,g=v->g,b=v->b;
                    five->receive(d.x,d.y,d.z,r,g,b,entrance,count==4);
                    v->r=r;v->g=g;v->b=b;
                }
                for(int k=1;k<count;k++){
                    uint64_t other;memcpy(&other,&v[k].r,8);
                    if(rgba==other)memcpy(&v[k].r,&v->r,8);
                    else tone(v[k],hue,amount,alpha);
                }
            }
        };
        if(entrance>.0001f){
            for(int i=0;i<N;i++){
                const bool owned=nearOwned(i);
                sprite(mesh+i*3,3,i,owned,i);
                // Fine particles are secondary samples of this same parcel.
                // They migrate to Reach and rejoin the cloud with the donor.
                const int slot=int(layout.fine[i])-1;
                if(slot>=0)sprite(mesh+BASE_TOTAL+slot*3,3,slot,owned,i);
            }
            for(int i=0;i<H;i++)sprite(mesh+N*3+i*4,4,i,false,haloSource(i));
        }
        // Bloom into the existing 360-degree folds. The dark background and
        // nearby hand strand are exempt, as are settled lyric particles.
        auto sheet=[&](int start,int stop){
            const P hue=mix(mix(paint.env,paint.body,.31f+.32f*wind),paint.accent,min(.85f,sky*.56f));
            for(int i=start;i<stop;i++){
                Vertex& v=mesh[i];if(v.a<=0.f)continue;
                const bool point=start==N*3+H*4 && i<start+4*STARS;
                // Catch the leading edge of a pluck on the forward fold on
                // that side, even when most of the fine dust is singing.
                float edge=0.f;
                if(!point&&sound.light>0.f&&v.z<-.8f){
                    const float az=v.x/max(-v.z,1.f);
                    const float x=az-.55f*sound.lane[0].spot,y=az-.55f*sound.lane[1].spot;
                    edge=max(0.f,max(sound.lane[0].hot*(1.f-2.3f*x*x),
                                      sound.lane[1].hot*(1.f-2.3f*y*y)));
                }
                const float level=(point?.66f:1.f)*
                    (1.f+(point?.27f:impulse)*sky+.84f*edge+.086f*sound.light);
                tone(v,hue,ink*(.75f+.25f*paint.mono+.16f*sky*(1.f-paint.mono)),level*easeBehind(pos(v)-eye));
                if(five&&!point){
                    float r=v.r,g=v.g,b=v.b;
                    const bool cloud=i>=N*3+H*4+STARS*4&&i<N*3+H*4+STARS*4+8*40*7;
                    const P where=cloud?(pos(v)-ref)*scale:(pos(v)-eye)*.12f;
                    five->receive(where.x,where.y,where.z,r,g,b,cloud?entrance:entrance*.55f,true);
                    float keep=cloud?1.f:(1.f-.54f*entrance*five->blend);
                    v.r=r*keep;v.g=g*keep;v.b=b*keep;
                }
            }
        };
        // No index range references the two archived effects.
        sheet(N*3+H*4,BASE_TOTAL-OPAL-FACETS);
        sheet(BAND_START,BAND_START+SKY_BANDS/2);
        sheet(BAND_START+SKY_BANDS/2,BAND_START+SKY_BANDS);
        // The local layer is submitted afterwards.
        sheet(DEEP_START,FLOW_START);
    }
};
