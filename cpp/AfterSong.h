// Pluck events feed both materials at once. There is no spatial interpolant
// between them. Two small decaying resonators operate in the ink plane.
inline void touch(Field& f,const float* m,float dt){
    auto& t=f.ring;
    t.clock+=dt;t.active=m[0]>.5f && m[4]<.5f;t.mask=t.active?(int(m[1])&3):0;
    t.life=max(0.f,t.life-dt);
    t.song=clamp(m[5],0.f,1.f);t.wind=clamp(m[6],0.f,1.f);
    t.phase+=dt*(.62f+.72f*t.wind+.49f*t.song);
    t.chord*=expf(-dt*4.6f);
    t.instant=t.envelope=0.f;
    if(m[4]>.5f){
        t.life=0.f;t.chord=0.f;
        for(auto& v:t.voice)v={};
        for(auto& g:t.wave)if(g.n)g.age=g.length;
    }
    for(int i=0;i<2;i++){
        auto& v=t.voice[i];
        v.age+=dt;v.heat*=expf(-dt*10.6f);v.ring*=expf(-dt*4.55f);
        if(t.mask&(1<<i)){
            v.old=v.ring;v.site=clamp(m[2+i],-.95f,.95f);v.age=0;
            v.heat=1.f;v.ring=min(1.f,.86f+.23f*v.old);
        }
        v.soft+=(1.f-expf(-dt*17.f))*(v.ring-v.soft);
        v.vib=v.ring*sinf(v.age*36.f+.28f);
        t.instant=max(t.instant,v.heat);
        t.envelope=max(t.envelope,v.soft);
    }
    if(t.mask){
        t.life=.62f;t.notes++;
        if(t.voice[0].age<.105f&&t.voice[1].age<.105f&&t.voice[0].heat*t.voice[1].heat>.04f)t.chord=1.f;
    }
    if(!t.active)t.life=0;
}
struct Tint {float energy,body,kick,vib;};
inline Tint response(const Trail& t,float x){
    Tint val{};
    for(int i=0;i<2;i++){
        const auto& v=t.voice[i];
        float dx=x-.53f*v.site;
        float match=.09f+.91f/(1.f+11.8f*dx*dx);
        float shine=match*(.83f*v.heat+.52f*v.soft);
        val.energy+=shine;val.kick+=v.heat*match;
        val.body+=v.soft*match;
        val.vib+=v.vib*match;
    }
    val.energy=min(1.20f,val.energy+.13f*t.chord);
    val.kick=min(1.f,val.kick);val.vib=clamp(val.vib,-1.f,1.f);val.body=min(1.f,val.body);
    return val;
}
// The pulse lives inside the strokes. Keep most grains on their original
// positions. Scattered edge samples lift, roll in a tiny eddy and settle.
inline void quiver(Field& f,Source& p,float s){
    auto& t=f.ring;
    if(t.instant+t.envelope<.004f)return;
    auto& a=p.live;
    auto val=response(t,a.x);
    const float rim=easeBloom((p.tint-.84f)*6.25f);
    float angle=6.283185f*p.phase+12.f*a.x+.56f*t.phase;
    float local=cosf(23.f*a.x+.85f*sinf(7.f*a.y)+1.65f*t.phase);
    float chime=val.vib*(.68f+.32f*local);
    float grain=.014f*chime+.004f*val.kick;
    float loose=rim*val.body*(.63f+.32f*p.phase);
    float crest=sinf(angle+1.05f*local+.51f*t.song);
    a.x+=.32f*grain*crest+loose*(.075f*cosf(angle)+.048f*local);
    a.y+=grain*(.54f*local+.46f*crest)+loose*(.043f+.134f*p.drift+.045f*crest);
    a.d-=.025f*chime+loose*(.14f+.13f*p.drift);
    float warm=val.energy*(.63f+.15f*local+.19f*p.drift);
    a.r+=warm*(1.18f+.50f*rim);a.g+=warm*(.52f+.37f*rim);
    a.b+=warm*(.13f+.29f*rim);
    a.size*=1.f+.056f*val.energy+.26f*rim*val.kick;
}
// The word is identified from the first frame. A narrow pearly crest
// traverses its actual ink. Earlier words settle to a quiet blue-green.
// No new quads or global blink. Gold from a hand always wins locally.
inline void accent(const Field& f,Source& p,bool struck,float x){
    if(p.word<=0)return;
    const auto& w=f.pulse;
    auto& a=p.live;
    if(w.focus==p.word) {
        const float edge=w.phase*1.12f-.06f-x;
        const float sung=easeBloom(.50f+edge*3.8f);
        const float crest=1.f-easeBloom(fabsf(edge)*5.6f);
        const float energy=.76f+.24f*w.guide;
        const float base=max(.49f,.30f*a.r+.42f*a.g+.28f*a.b);
        a.r=base*(.22f-.15f*sung+.56f*crest);
        a.g=base*(1.13f+.65f*sung+.55f*crest)*energy;
        a.b=base*(1.74f-.28f*sung+.66f*crest)*energy;
        a.size*=1.075f+.075f*sung+.094f*crest;
    } else if(p.word<=w.completed) {
        a.r*=.31f;a.g*=.80f;a.b*=.90f;
    } else {
        a.r*=.87f;a.g*=.87f;a.b*=.87f;
    }
    if(!struck)return;
    auto h=w.at(w.row,p.word);
    if(!h)return;
    const float rim=easeBloom((p.tint-.86f)*7.15f);
    const float air=rim*h->soft;
    const float turn=6.283185f*p.phase+7.8f*h->age+3.f*a.x;
    const float movement=.0033f*h->vibrato;
    const float heat=min(1.f,h->heat+.82f*h->soft+h->held);
    a.x+=air*.044f*cosf(turn);
    a.y+=movement+air*(.066f+.052f*p.drift+.024f*sinf(turn));
    a.d-=movement*4.f+air*.075f;
    a.size*=1.f+.16f*h->heat+rim*.17f*h->soft;
    a.r+=heat*(1.90f+.36f*p.phase);
    a.g=blend(a.g,1.18f+.24f*p.tint,heat);
    a.b=blend(a.b,.19f+.08f*p.drift,heat);
}
// A retiring stroke lends a small, deterministic subset of its own samples.
// Only a late pluck leaves a memory. Later events can't refresh an old lyric.
inline void gather(Field& f,Row &row){
    auto& t=f.ring;
    const auto* last=row.timed?f.pulse.latest(row.serial):nullptr;
    if(row.timed ? !last : f.pulse.plain!=row.serial)return;
    const float life=last?.62f-last->release:t.life;
    if(!t.active || life<=0.f || row.count<48 || row.progress<.13f)return;
    Trail::Flight* available=nullptr;
    for(auto& g:t.wave)if(!g.n){available=&g;break;}
    if(!available)return;
    auto& g=*available;
    g.age=0;g.phase=t.phase;g.accent=easeBloom(life/.62f);
    g.length=.69f+.86f*g.accent;
    if(last){
        // Retain only grains actually belonging to the last touched word.
        // A short word can keep a delicate outline even if the line is long.
        for(int j=0;j<row.count && g.n<Trail::limit;j++){
            auto& p=row.stars[j];
            if(p.word!=last->word || f.excluded[p.id]!=1 ||
               p.drift>.38f+.34f*g.accent)continue;
            g.mote[g.n++]={p.live,p.id,p.phase,p.drift,p.tint};
            f.excluded[p.id]=2;
        }
        if(g.n)t.caught++;
        return;
    }
    int n=min(Trail::limit,int(row.count*(.115f+.17f*g.accent)));
    for(int i=0;i<n;i++){
        int j=(i*row.count+int(noise(i+321)*row.count))/n;
        auto& p=row.stars[min(row.count-1,j)];
        if(f.excluded[p.id]!=1)continue;
        g.mote[g.n++]={p.live,p.id,p.phase,p.drift,p.tint};
        f.excluded[p.id]=2;
    }
    if(g.n)t.caught++;
    t.life=0;
}
constexpr int glowStart=BASE_TOTAL-OPAL-FACETS, glowCount=384;
static_assert(glowCount*4<=OPAL+FACETS);
inline void halo(Vertex* b,const Body& p,float radius,float lum,float gold,int j){
    float k=p.d/1.9f,x=p.x*k,y=1.65f+(p.y-.09f)*k,w=radius*k;
    float u=(j%4+.5f)*.25f,v=.625f;
    float r=lum*(.60f+.63f*gold),g=lum*(.78f+.055f*gold),blue=lum*(1.09f-.66f*gold);
    for(int c=0;c<4;c++){
        float dx=(c&1)?1.f:-1.f,dy=(c&2)?1.f:-1.f;
        put(b[c],x+dx*w,y+dy*w,-p.d-.001f,u+.121f*dx,v+.121f*dy,r,g,blue);
    }
}
inline void carry(Field& f,Vertex* world,float dt){
    auto& t=f.ring;t.count=0;
    auto halos=world+glowStart;
    // Same excitation and temperature as the glyphs, confined to the
    // hand material. No positions, UVs or vertices extend off the silk.
    if(t.envelope+t.instant>.003f){
        auto* base=world+BAND_START+SKY_BANDS;
        for(int j=1;j<48;j++){
            float u=j/24.f-1.f;
            float val=0;
            for(auto& h:t.voice){
                float d=u-h.site;
                val+= (.87f*h.heat+.42f*h.soft)/(1.f+27.f*d*d);
            }
            float light=min(1.5f,val*1.39f+.19f*t.chord);
            for(int layer=0;layer<4;layer++)for(int k=0;k<7;k++){
                auto& v=base[7*(layer*49+j)+k];
                v.r*=1.f+light*.84f;v.g*=1.f+light*.57f;v.b*=1.f+light*.22f;
            }
        }
        for(auto &row:f.rows)if(!row.returning&&!row.index&&row.count>32){
            float settle=easeBloom((row.progress/max(.01f,row.travel)-.65f)*3.4f);
            if(settle<=.01f)continue;
            if(row.timed){
                // Use only existing halo slots. No halo between hand and sky.
                if(f.pulse.lit(row.serial))for(int i=0;i<288;i++){
                    const auto& grain=row.stars[(i*row.count+row.count/2)/288];
                    const auto* h=f.pulse.at(row.serial,grain.word);
                    if(!h)continue;
                    float lum=settle*(.18f*h->heat+.21f*h->soft+.12f*h->held)*(.68f+.31f*grain.phase);
                    halo(halos+4*i,grain.live,.021f+.018f*grain.tint+.016f*h->soft,lum,.94f,i);
                }
                continue;
            }
            if(f.pulse.plain!=row.serial)continue;
            // Use neighbouring stroke density, not text length, to protect fine
            // counters. The feather is broad; its energy is intentionally low.
            int density[64][14]={};
            auto bx=[](float x){return clamp(int(32.f+x*20.f),1,62);};
            auto by=[](float y){return clamp(int(7.f+(y-.111f)*24.f),1,12);};
            for(int j=0;j<row.count;j++){
                const auto& p=row.stars[j].live;
                density[bx(p.x)][by(p.y)]++;
            }
            for(int i=0;i<288;i++){
                const auto& grain=row.stars[(i*row.count+row.count/2)/288];
                const auto& p=grain.live;
                auto val=response(t,p.x);
                float broad=i%5==0?1.f:0.f;
                int a=bx(p.x),b=by(p.y);
                float count=density[a][b]+.29f*(density[a-1][b]+density[a+1][b]+density[a][b-1]+density[a][b+1]);
                float shade=1.f/(1.f+.024f*count);
                float bright=settle*shade*val.energy*(.44f+.29f*grain.drift)*(.94f-.52f*broad);
                float radius=.034f+.014f*grain.phase+.062f*broad;
                halo(halos+4*i,p,radius,bright,.76f+.19f*grain.tint,i);
            }
        }
    }
    int slot=288;
    for(auto& g:t.wave){
        if(!g.n)continue;
        g.age+=dt;
        if(g.age>=g.length){
            for(int j=0;j<g.n;j++)f.excluded[g.mote[j].id]=0;
            g.n=0;t.home++;continue;
        }
        t.count+=g.n;
        for(int j=0;j<g.n;j++){
            auto& m=g.mote[j];
            Vertex* v=world+3*m.id;
            float u=clamp(g.age/g.length,0.f,1.f);
            float a=m.a,q=m.b,r=m.c;
            float open=easeBloom(g.age/(.159f+.072f*q));
            float drift=easeBloom(u*1.23f);
            float turn=6.283f*a+g.phase+.71f*sinf(11.f*m.start.x+g.phase);
            float twirl=turn+(r>.51f?1.08f:-1.28f)*drift;
            float scatter=(.001f+.032f*open+.086f*drift)*(.41f+.75f*r);
            Body p=m.start;
            p.x+=scatter*cosf(twirl)+drift*.078f*sinf(8.f*m.start.x+.84f*g.phase);
            p.y+=open*(.152f+.045f*q)+scatter*.88f*sinf(twirl)+drift*(.060f+.105f*r)+open*.029f*sinf(9.f*p.x+g.phase+drift*1.8f);
            p.d+=.18f*drift+.13f*open*(q-.5f);
            float appear=easeBloom(g.age*10.f);
            float end=.57f+.32f*r;
            float tail=1.f-easeBloom((u-.205f-.107f*q)/(end-.205f-.107f*q));
            float glint=easeBloom((sinf(42.f*q+8.7f*g.age)-.55f)*2.23f);
            float lum=(.64f+.71f*q+.47f*glint)*(.57f+.43f*g.accent);
            float warm=.16f+.77f*r;
            p.size=blend(p.size,.0049f+.0037f*q+.0039f*glint,appear);
            p.r=tail*blend(p.r,lum*(.46f+.91f*warm),appear);
            p.g=tail*blend(p.g,lum*(.77f+.13f*warm),appear);
            p.b=tail*blend(p.b,lum*(1.25f-.67f*warm),appear);
            if(u<.9f){ensureAtlas(v,m.id);stamp(v,p,1.f);}
            else {
                float w=easeBloom((u-.9f)*10.f);
                for(int k=0;k<3;k++){v[k].r*=w;v[k].g*=w;v[k].b*=w;}
            }
            if(slot<glowCount&&j%6==0&&tail>.002f){
                halo(halos+4*slot,p,.031f+.025f*q,tail*(.095f+.23f*glint)*appear,warm,j);
                slot++;
            }
        }
    }
}
