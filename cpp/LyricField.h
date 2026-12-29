#pragma once
// A local transformation of the submitted vertex buffer. The next frame still
// evolves from LivingField. All ownership and interaction state is read-only.
namespace Lyric {
constexpr int grains=8192, capacity=7744;
struct Body { float x,y,d,size,r,g,b; };
struct Source { Body from,live; int id; float phase,drift,tint; int word; };
constexpr float widthM=1.99f,heightM=widthM*256.f/1664.f;
constexpr int bins=21;
struct Light {float r,g,b,level,slope,height;};
constexpr int stride=4+2*grains, budget=2016, rowCount=2;
static_assert(budget*rowCount==4032);
constexpr float rowScale[rowCount]={1.20f,1.05f};
#include "WordPulse.h"
struct Row {
    Source stars[budget];
    int count,serial,index;
    float progress,travel,spread,brief;
    bool returning,sliding,timed;
};
struct Trail {
    static constexpr int limit=584;
    struct Ash { Body start; int id; float a,b,c; };
    struct Flight { Ash mote[limit]; int n; float age,length,accent,phase; } wave[3];
    struct Tone {float heat,ring,site,age,soft,vib,old; } voice[2];
    unsigned count,caught,notes,home;
    float clock,life,song,wind,chord,envelope,instant,phase;
    int mask,active;
};
struct Field {
    Trail ring;
    WordPulse pulse;
    Light l[bins]; float phase,lastAge,lean,swell,passage,crest,opacity;
    Row rows[2];
    int count,primary,owners[3],departing;
    bool current,settled;
    uint8_t excluded[N];
    unsigned epoch,shared;
    Light at(float x) const {
        float q=clamp((.5f+x/2.1f)*(bins-1),0.f,float(bins-1));
        int i=min(bins-2,int(q));
        auto a=l[i],b=l[i+1]; float f=q-i;
        return {a.r+(b.r-a.r)*f,a.g+(b.g-a.g)*f,a.b+(b.b-a.b)*f,
                a.level+(b.level-a.level)*f,a.slope+(b.slope-a.slope)*f,a.height+(b.height-a.height)*f};
    }
    void sample(const Vertex* world,float dt) {
        Light sum[bins]={};
        // Project onto the mean reading plane. Handheld and gesture geometry is excluded.
        auto add=[&](const Vertex& v,float x,float y,float z,float k,float tangent){
            if(z>-.38f || float(v.a)<=0.f)return;
            float u=-1.9f*x/z,h=-1.9f*(y-1.65f)/z+.09f;
            if(fabsf(u)>1.35f||fabsf(h)>.64f)return;
            float r=clamp(float(v.r),0.f,2.f),g=clamp(float(v.g),0.f,2.f),b=clamp(float(v.b),0.f,2.f);
            float lum=.27f*r+.59f*g+.14f*b;
            if(lum<.002f)return;
            k/=1.f+24.f*h*h;
            float col=(.5f+u/2.1f)*(bins-1);
            int c=int(col+.5f);
            for(int i=max(0,c-3);i<=min(bins-1,c+3);++i){
                float d=col-i, w=k/(1.f+.78f*d*d);
                auto& a=sum[i]; a.r+=r*w;a.g+=g*w;a.b+=b*w;a.level+=lum*w;
                a.slope+=tangent*lum*w;
                a.height+=h*lum*w;
            }
        };
        for(int j=0;j<H;j+=3) {
            const Vertex* a=world+N*3+j*4;
            add(*a,.5f*(a->x+a[3].x),.5f*(a->y+a[3].y),.5f*(a->z+a[3].z),1.f,0.f);
        }
        for(int j=0;j<10;j++){
            bool far=j>=8;
            int cols=far?97:65,rows=far?9:7;
            const Vertex* band=world+(far?DEEP_START+(j-8)*cols*rows:BAND_START+j*cols*rows)+rows/2;
            for(int i=0;i<cols-1;i+=2){
                auto &v=band[rows*i], &n=band[rows*(i+1)];
                float dx=n.x-v.x,dy=n.y-v.y;
                add(v,v.x,v.y,v.z,.8f,2.f*dx*dy/(dx*dx+dy*dy+.00001f));
            }
        }
        float follow=phase==0?1.f:1.f-expf(-dt*6.f);
        float flow=0;
        for(int i=0;i<bins;i++) {
            auto& a=sum[i]; auto& p=l[i];
            float norm=1.f/(.055f+max({a.r,a.g,a.b})), energy=a.level/(.43f+a.level);
            p.r+=follow*((.028f+a.r)*norm-p.r);
            p.g+=follow*((.045f+a.g)*norm-p.g);
            p.b+=follow*((.055f+a.b)*norm-p.b);
            p.level+=follow*(energy-p.level);
            p.slope+=follow*(a.slope/(.08f+a.level)-p.slope);
            p.height+=follow*.58f*(a.height/(.13f+a.level)-p.height);
            flow+=p.level;
        }
        phase+=dt*(.41f+.60f*flow/bins);
        if(phase>628.31853f)phase-=628.31853f;
    }
};
static_assert(sizeof(Field)<=1024*1024);
inline float noise(unsigned x){
    x^=x>>16;x*=0x7feb352du;x^=x>>15;x*=0x846ca68bu;x^=x>>16;
    return float(x&65535u)*(1.f/65535.f);
}
// x and y in metres at a reference depth. The arc is fixed in the room, never locked to gaze.
inline float arch(const Field& f,float x){return f.lean*x+f.swell*x*x;}
inline float distanceAt(float x){return 3.08f+.42f*x-.18f*x*x;}
inline float cell(int k,const float* points){return (points[2*k]-.5f)*widthM;}
inline float ordinate(int k,const float* points){return (.5f-points[2*k+1])*heightM;}
inline void bend(Field& field,Vertex* mesh,float amount,float turn) {
    if(amount<.0001f)return;
    // Displace a whole cross-section, including its transparent rim.
    // Hold the ends and do not touch the strip stretched between the palms.
    for(int b=0;b<10;b++){
        bool far=b>=8;
        int cols=far?97:65,rows=far?9:7;
        Vertex* strip=mesh+(far?DEEP_START+(b-8)*cols*rows:BAND_START+b*cols*rows);
        for(int i=1;i<cols-1;i++){
            auto* v=strip+i*rows;
            const auto& m=v[rows/2];
            if(m.z>-.91f)continue;
            float d=-m.z,u=1.9f*m.x/d,h=1.9f*(m.y-1.65f)/d+.09f;
            float w=easeBloom((1.48f-fabsf(u))/.74f)*easeBloom((.92f-fabsf(h))/.54f);
            if(w==0.f && !far)continue;
            float wave=sinf(3.7f*u+.52f*b-turn);
            float side=2.f*easeBloom(.5f+(h-arch(field,u))*3.3f)-1.f;
            float dif=arch(field,u)+side*(.064f+.047f*wave)-h;
            float gain=easeBloom(min(i,cols-1-i)*.22f)*w*amount;
            float dy=gain*clamp(dif*.56f,-.165f,.165f);
            // When the centre clears, send a local bend down the original distant
            // light band. The impulse follows the reading direction and dies at the
            // edges. Only one patch takes a deep bow at a time.
            float lane=0.f;
            if(far){
                float delta=u-field.crest;
                float hot=easeBloom(1.f-fabsf(delta)/1.04f);
                float sideWeight=(b==8?.5f:-.5f);
                float pulse=.51f+.79f*sideWeight*sinf(1.53f*turn+.93f*u);
                lane=field.passage*easeBloom(min(i,cols-1-i)*.22f)*
                    easeBloom((1.83f-fabsf(u))/.77f)*easeBloom((1.73f-fabsf(h))/.75f)*
                    (.31f+.69f*hot)*pulse;
                dy+=lane*clamp(dif*.87f,-.66f,.66f);
            }
            for(int k=0;k<rows;k++){
                v[k].y+=dy*(d/1.90f);
                v[k].x+=.044f*gain*wave*(d/1.90f);
                v[k].z+=gain*d*.046f;
                float glow=1.f+gain*(.19f+.22f*wave)+lane*1.88f;
                if(lane>0.f)v[k].a=min(1.f,float(v[k].a)*(1.f+lane*.38f));
                v[k].r=float(v[k].r)*glow; v[k].g=float(v[k].g)*glow; v[k].b=float(v[k].b)*glow;
            }
        }
    }
}

// A particle is always its original triangle with the same index, atlas and
// ownership. There is no separate draw for type, even at full legibility.
inline Body project(const Vertex* v){
    auto p=Reach::centre(v);
    float d=max(.15f,-p.z), k=1.90f/d;
    float dx=v[0].x-v[1].x,dy=v[0].y-v[1].y,dz=v[0].z-v[1].z;
    return {k*p.x,k*(p.y-1.65f)+.09f,d,.5f*k*sqrtf(dx*dx+dy*dy+dz*dz),
        float(v[0].r),float(v[0].g),float(v[0].b)};
}
// Radial coordinates keep a star at either side of the viewer outside
// the reading area at take-off. Never project a point behind the eyes
// directly onto the plane of the strokes.
inline Body origin(const Vertex* v) {
    const auto p=Reach::centre(v);
    float h=p.y-1.65f, radial=sqrtf(p.x*p.x+h*h+.000001f);
    if(-p.z>.64f && radial< -1.33f*p.z)return project(v);
    const float dist=sqrtf(radial*radial+p.z*p.z+.00001f);
    float arc=clamp(1.33f+.39f*(.601f+p.z/dist),1.20f,1.97f);
    float size2=(v[1].x-v[0].x)*(v[1].x-v[0].x)+(v[1].y-v[0].y)*(v[1].y-v[0].y)
               +(v[1].z-v[0].z)*(v[1].z-v[0].z);
    return {1.90f*arc*p.x/radial, .09f+1.90f*arc*h/radial,clamp(dist*.60f,1.9f,6.f),
            .95f*sqrtf(size2)/dist,float(v[0].r),float(v[0].g),float(v[0].b)};
}
// Reuse dormant particle slots if the previous couplet still has a trail.
// Keep the UVs when a live but dimmed source is available. A culled
// triangle is restored from the original atlas only while it is spoken for.
inline void ensureAtlas(Vertex* v,int id){
    if(v[0].a>0.f)return;
    float u=(48.5f+(id&3))*.015625f,w=1.f-10.5f*.0625f;
    float x=3.1f*(noise(id+37)-.5f),y=2.06f+noise(id+21),d=-3.6f-noise(id+119);
    put(v[0],x-.003f,y,d,u-.0065f,w-.0156f,0,0,0);
    put(v[1],x+.003f,y,d,u+.0065f,w-.0156f,0,0,0);
    put(v[2],x,y+.003f,d,u,w+.03068f,0,0,0);
}
inline void recruit(Field& f,Row& row,Vertex* world) {
    constexpr int binsX=192;
    int start[binsX]={}, n=0;
    uint16_t bucket[capacity],ids[capacity];
    const auto& layout=Reach::map();
    // First draw on the foreground; as needed bring in side and far stars.
    // Never take a hand, a glow donor or an ID used by the previous line.
    int sizes[3]={};
    uint16_t sorted[3][capacity];
    for(int i=0;i<N;i++){
        int j=i&31;
        if(f.excluded[i] || layout.id[i] || j==2||j==10||j==22)continue;
        Vertex* v=world+3*i;
        if(float(v->a)<=0.f || float(v->r)+float(v->g)+float(v->b)<=.00005f)continue;
        auto p=Reach::centre(v);
        float h=p.y-1.65f;
        float m=p.x*p.x+h*h+p.z*p.z;
        if(m<.58f || p.sq()<=0.f)continue;
        float dx=v[1].x-v[0].x,dy=v[1].y-v[0].y,dz=v[1].z-v[0].z;
        if(dx*dx+dy*dy+dz*dz<m*1.e-10f)continue;
        int band=p.z<-.1f && p.z*p.z>.34f*m?0:(p.z<0.f?1:2);
        sorted[band][sizes[band]++]=i;
    }
    for(int band=0;band<3 && n<budget;band++){
        int total=sizes[band],keep=min(total,budget-n);
        if(band==0 && total>budget && sizes[1]+sizes[2]>budget/4)keep=min(keep,total*4/5);
        for(int j=0;j<keep;j++){
            int i=sorted[band][(j*total+total/2)/keep];
            auto a=origin(world+3*i);
            int b=clamp(int((a.x+3.9f)*(binsX/7.8f)),0,binsX-1);
            start[b]++;bucket[n]=b;ids[n++]=i;
        }
    }
    if(n<budget && f.ring.count){
        for(int pass=0;pass<2 && n<budget;pass++)for(int q=0;q<N && n<budget;q++){
            int i=(q*4051+137)&(N-1),j=i&31;
            if(f.excluded[i]||layout.id[i]||j==2||j==10||j==22)continue;
            auto v=world+3*i;
            if(pass==0){
                if(v->a<=0.f||float(v->r)+float(v->g)+float(v->b)>.00005f)continue;
                if(-v->z<.9f)continue;
            }else {
                if(v->a>0.f||!DustMask::get().omit[i])continue;
                ensureAtlas(v,i);
            }
            int b=clamp(int((origin(v).x+3.9f)*(binsX/7.8f)),0,binsX-1);
            start[b]++;bucket[n]=b;ids[n++]=i;
        }
    }
    int offset=0;
    for(int i=0;i<binsX;i++){int q=start[i];start[i]=offset;offset+=q;}
    for(int i=0;i<n;i++){
        int id=ids[i],rank=start[bucket[i]]++;
        auto &p=row.stars[rank];
        p.id=id;p.live=origin(world+3*id);p.from=p.live;
        p.phase=noise(id+137);p.drift=noise(id+1177);p.tint=noise(id+27169);
    }
    if(!n)return; // Never use the previous letters to stand in for missing dust.

    for(int i=0;i<n;i++)f.shared+=f.excluded[row.stars[i].id];
    for(int i=0;i<n;i++)f.excluded[row.stars[i].id]=1;
    ++f.epoch;
    row.count=n;
}
inline float blend(float a,float b,float w){return a+(b-a)*w;}
inline Body between(Body a,Body b,float w){
    return {blend(a.x,b.x,w),blend(a.y,b.y,w),blend(a.d,b.d,w),blend(a.size,b.size,w),
        blend(a.r,b.r,w),blend(a.g,b.g,w),blend(a.b,b.b,w)};
}
inline void stamp(Vertex* v, Body a, float weight){
    float k=a.d/1.9f,x=k*a.x,y=1.65f+k*(a.y-.09f),r=k*a.size;
    if(weight<=0.f)return;
    float bowX=0.f,bowY=0.f;
    if(weight<1.f){
        auto p=Reach::centre(v);
        float h=p.y-1.65f;
        float radius=sqrtf(p.x*p.x+h*h+.000001f);
        float d=sqrtf(radius*radius+p.z*p.z+.00001f);
        float bow=4.f*weight*(1.f-weight)*easeBloom((p.z/d+.48f)*1.45f)*min(2.7f,d);
        bowX=bow*p.x/radius;bowY=bow*h/radius;
    }
    for(int b=0;b<3;b++){
        auto& m=v[b];
        m.x=blend(m.x,x+(b==1?r:b==0?-r:0.f),weight)+bowX;
        m.y=blend(m.y,y+(b==2?1.18f:-.60f)*r,weight)+bowY;
        m.z=blend(m.z,-a.d,weight);
        m.r=blend(float(m.r),a.r,weight);m.g=blend(float(m.g),a.g,weight);
        m.b=blend(float(m.b),a.b,weight);
    }
}
#include "AfterSong.h"
// This is one world mesh. Each row holds the same particles from the time
// it joins the bottom until it drifts off the top. The preview moves up
// immediately while the new preview waits for the departing stars.
inline int draw(Field& f, Vertex* world, const float* data, float dt,float motion,float travel) {
    touch(f,data+2*stride,dt);
    const float* controls=data+2*stride;
    f.pulse.read(controls,int(data[0]),f.ring.mask,dt);
    const float step=clamp(motion,0.f,.06f);
    const float span=data[2];
    const float slide=clamp(.295f*span,.045f,.218f);
    int keys[rowCount]={};
    float baseline[rowCount]={},pad[rowCount]={};
    for(int i=0;i<rowCount;i++){
        const auto *m=data+i*stride;
        keys[i]=int(m[0]);
        pad[i]=max(.049f,m[3]*heightM)*rowScale[i];
    }
    // Keep the sung line near eye level. Base spacing on the sampled ink.
    baseline[0]=.111f;
    for(int i=1;i<rowCount;i++)baseline[i]=baseline[i-1]-pad[i-1]-pad[i]-.057f;
    bool occupied[rowCount]={}, freed[rowCount]={};
    for(int k=0;k<rowCount;k++) {
        auto& row=f.rows[k];
        if(!row.count)continue;
        int wanted=-1;
        for(int i=0;i<rowCount;i++)if(keys[i]==row.serial)wanted=i;
        if(wanted<0) {
            if(!row.returning){
                if(row.index==0)gather(f,row);
                row.returning=true;
                row.progress=0.f;
                row.travel=keys[0]?slide:(.395f+row.index*.045f);
                for(int j=0;j<row.count;j++)row.stars[j].from=row.stars[j].live;
            }
            row.progress+=step;
            if(row.progress>=row.travel){
                for(int j=0;j<row.count;j++){auto& state=f.excluded[row.stars[j].id]; if(state==1)state=0;}
                row.count=0;
                freed[k]=true; // Leave the natural sky untouched for at least one upload.
            }
            continue;
        }
        occupied[wanted]=true;
        if(row.returning || row.index!=wanted) {
            row.returning=false;
            row.index=wanted;
            row.progress=0.f;
            row.travel=slide;
            row.sliding=true;
            for(int j=0;j<row.count;j++)row.stars[j].from=row.stars[j].live;
        }
        row.progress+=step;
    }
    // A seek can evict both slots. Normal playback reuses the preview.
    // Never overwrite a slot mid-departure, even when strings are identical.
    for(int i=0;i<rowCount;i++){
        if(!keys[i] || occupied[i])continue;
        int k=0;
        while(k<rowCount && (freed[k] || f.rows[k].count))k++;
        if(k==rowCount)break;
        auto& row=f.rows[k];
        recruit(f,row,world);
        if(!row.count)break;
        row.serial=keys[i];
        row.index=i;
        row.returning=row.sliding=row.timed=false;
        row.progress=0.f;
        // Short lines have already spent part of their span lifting the
        // old line. Leave the next words enough settled time for a glance.
        row.travel=clamp(i==1?min(travel,.28f*span):travel,.044f,1.06f);
        const auto *m=data+i*stride;
        row.brief=1.f-easeBloom((m[2]-.34f)/.32f);
        row.spread=easeBloom((m[3]*2.f-.42f)*5.2f);
    }
    f.count=0;f.current=false;f.departing=0;f.settled=false;
    memset(f.owners,0,sizeof(f.owners));
    for(auto& row:f.rows){
        f.count+=row.count;
        if(!row.count)continue;
        if(row.returning)f.departing=row.serial;
        else {
            f.owners[row.index]=row.serial;
            if(row.index==0){
                f.current=true;
                f.settled=row.progress>=row.travel;
            }
        }
    }
    if(!f.count){ f.opacity=f.passage=0.f; carry(f,world,dt);return 0; }
    bool fresh=f.phase==0.f;
    f.sample(world,clamp(dt,.001f,.07f));
    float follow=fresh?1.f:1.f-expf(-min(dt,.065f)*.86f);
    float grad=f.at(.56f).height-f.at(-.56f).height;
    float curve=f.at(.56f).height+f.at(-.56f).height-2.f*f.at(.0f).height;
    f.lean+=follow*(.034f+clamp(.49f*grad,-.116f,.064f)-f.lean);
    f.swell+=follow*(.032f+clamp(.47f*curve,-.17f,.13f)-f.swell);
    if(f.primary!=keys[0]){ f.primary=keys[0]; f.lastAge=0.f; }
    f.lastAge+=step;
    const float age=f.lastAge;
    const float wanted=f.current?easeBloom((span-1.03f)/.94f):0.f;
    f.opacity+=(wanted-f.opacity)*(1.f-expf(-dt*(f.current?5.2f:8.f)));
    f.passage=f.opacity*easeBloom((span-1.7f)/1.6f)*easeBloom(age/.76f)*easeBloom((span-age)/1.05f);
    f.crest=1.72f*(max(age,0.f)/max(span,.04f)-.5f);
    bend(f,world,f.opacity,f.phase*1.1f);
    // Attenuate only the far halo sprites, never the lyric donors, hands
    // or the star integrator. Reuse the reading plane and the measured arc,
    // so the light stays in the room when the listener turns their head.
    if(f.opacity>.001f){
        const float centre=.5f*(baseline[0]+baseline[1]);
        const float radius=.5f*(baseline[0]-baseline[1])+.16f;
        for(int j=0;j<H;++j){
            Vertex* q=world+N*3+4*j;
            const float depth=-(q[0].z+q[3].z);
            if(depth<1.7f || q[0].a<=0.f)continue;
            const float x=(q[0].x+q[3].x)*1.9f/depth;
            if(fabsf(x)>1.30f)continue;
            const float h=(q[0].y+q[3].y-3.30f)*1.90f/depth+.09f-arch(f,x)-centre;
            const float w=easeBloom((radius+.09f-fabsf(h))*5.5f)
                         *easeBloom((1.30f-fabsf(x))*2.55f);
            if(w<=0.f)continue;
            const float k=1.f-.66f*f.opacity*w;
            for(int n=0;n<4;n++){
                q[n].r=float(q[n].r)*k; q[n].g=float(q[n].g)*k; q[n].b=float(q[n].b)*k;
            }
        }
    }
    // A feathered exposure change under the ink curbs the glare of a
    // passing strand. Touch only the sky, before the nearer material.
    if(f.opacity>.001f){
        // Preserve the interior of the cloud. Only lower exposure where
        // distant glints are crossing the two reading baselines.
        for(int id=0;id<N;id++){
            Vertex* v=world+id*3;
            if(f.excluded[id]||v->a<.001f||v->z>-.98f)continue;
            float k=-1.90f/v->z,x=v->x*k;
            if(abs(x)>.82f)continue;
            float y=(v->y-1.65f)*k+.09f-arch(f,x);
            float distance=min(abs(y-baseline[0]),abs(y-baseline[1]));
            float shade=1.f-.62f*f.opacity*easeBloom((.82f-abs(x))*3.3f)*easeBloom((.21f-distance)*7.4f);
            for(int j=0;j<3;j++){v[j].r*=shade;v[j].g*=shade;v[j].b*=shade;}
        }
        for(int j=0;j<SKY_BANDS+2*97*9;++j){
            Vertex& v=world[j<SKY_BANDS?BAND_START+j:DEEP_START+j-SKY_BANDS];
            if(v.a<.001f || v.z>-.74f)continue;
            float k=-1.9f/v.z,x=v.x*k;
            if(fabsf(x)>.87f)continue;
            float y=(v.y-1.65f)*k+.09f-arch(f,x);
            float w=easeBloom((.87f-abs(x))*3.6f)*easeBloom((.31f-abs(y-.025f))*6.4f);
            float fade=1.f-.62f*f.opacity*w;
            v.r*=fade;v.g*=fade;v.b*=fade;
        }
    }
    for(auto& row:f.rows){
    if(!row.count)continue;
    const int index=row.index;
    const bool returning=row.returning;
    const float u=clamp(row.progress/row.travel,0.f,1.f);
    const float* points=data+index*stride+4;
    const float scale=rowScale[index];
    const float level=index==0?1.f:.55f;
    if(!returning)row.timed=!index && f.pulse.timed;
    const bool struck=row.timed && f.pulse.lit(row.serial);
    const float width=points[-3];
    float density=clamp(sqrtf(3400.f/max(1,row.count)),.79f,1.63f);
    float fill=clamp(sqrtf(max(.1f,width)*2.03f),.53f,1.26f);
    for(int i=0;i<row.count;i++){
        Source& p=row.stars[i]; if(f.excluded[p.id]==2)continue; Vertex* v=world+3*p.id; ensureAtlas(v,p.id);
        float r=p.phase,q=p.drift,z=p.tint,s=(i+.5f)/row.count;
        int k=min(grains-1,int(s*grains));
        float x=scale*cell(k,points),y=baseline[index]+scale*ordinate(k,points)+arch(f,x);
        float life=sinf(6.283185f*r+f.phase*1.54f);
        float strand=sinf(5.1f*s+.65f*f.phase+float(p.id%5)*1.33f);
        if(returning){
            // Return to the current underlying trajectory, not a frozen start.
            float w=easeBloom((u-.115f*q-.07f*s)/(.79f+.012f*r));
            // For a very short line start close to the settled letter. Decay
            // first, so removing thousands of tiny points never reads as a flash.
            float softer=row.brief;
            w=blend(w,w*w*w,softer);
            auto target=origin(v);
            float ow=easeBloom((u-.65f)*2.86f);
            target.x=clamp(target.x,-3.75f,3.75f);target.y=clamp(target.y,-3.75f,3.75f);
            target.d=clamp(target.d,1.4f,9.f);
            // The sung words lift intact, then lose their outlines above the
            // advancing row. Dim the tails before curving back into the sky.
            w *= easeBloom((u-.24f)*1.32f);
            auto a=between(p.from,target,w);
            a.y+=(.152f+.046f*r)*easeBloom(u*1.64f)*(1.f-w);
            a.y+=w*(1.f-w)*(.66f*strand+.55f*(q-.5f))*(1.f-.78f*softer);
            a.x+=w*(1.f-w)*(.33f*life+.22f*(z-.5f))*(1.f-.78f*softer);
            float fall=1.f-.88f*easeBloom(u*2.04f)*(1.f-w);
            a.r*=fall;a.g*=fall;a.b*=fall;
            stamp(v,a,1.f-ow);
            p.live=ow<=0.f?a:project(v);
            p.live.x=clamp(p.live.x,-2.2f,2.2f);p.live.y=clamp(p.live.y,-2.f,2.f);
            p.live.d=clamp(p.live.d,.8f,12.f);
            continue;
        }
        const float tag=row.timed?controls[16+k]:0.f;
        p.word=int(tag);
        float overlap=easeBloom((row.travel-.09f)/.51f);
        // Phase the flow across the score. The leading grains find the
        // stroke while the trailing ones are still travelling in from afar.
        float delay=overlap*(.24f*s+.09f*r+.064f*q);
        float duration=1.f-overlap*(.31f+.21f*(1.f-s)+.075f*(z-.5f));
        float w=easeBloom((u-delay)/min(1.f-delay,duration));
        // Spend more of a short phrase on the stroke. Ease into the last few
        // millimetres with less light, rather than snapping all sites at once.
        float h=1.f-w;
        w=blend(w,1.f-h*h*h*h,row.brief);
        float wave=4.f*w*(1.f-w);
        auto l=f.at(x);
        float size=.00693f*scale*density*(.94f+.15f*q)*(.70f+.30f*fill)*(1.f+.21f*row.spread);
        // Preserve the lead/preview contrast when a brief cue meets a long one.
        // Taper only the flying grains, then settle at comparable luminance.
        float brightness=level*(.53f+.24f*z+.028f*life)*fill*(.90f+.18f*l.level)*(1.f-row.brief*(.04f+.38f*(1.f-easeBloom(u))));
        float warm=.27f+.27f*strand+.25f*q;
        Body to{x+.00059f*life,y+.00074f*sinf(3.f*z+f.phase+8.f*x),distanceAt(x)+.091f*(r-.5f),size,
            brightness*(.50f+.44f*l.r+.42f*warm),brightness*(.88f+.24f*l.g),
            brightness*(1.24f+.23f*l.b-.43f*warm)};
        if(row.sliding || u>=1.f) {
            // A continuing row carries the same stroke grain, even as it
            // comes closer, brightens and takes the lead.
            p.live=u>=1.f?to:between(p.from,to,easeBloom(u));
            if(row.timed) accent(f,p,struck,tag-p.word);
            else if(!index && u>.65f && f.pulse.plain==row.serial)quiver(f,p,s);
            stamp(v,p.live,1.f);
            continue;
        }
        auto a=between(p.from,to,w);
        // Offset the routes, not glyph opacity. Several coherent currents peel away
        // from different heights; short lines travel directly, with no extra surge.
        const float gain=wave*(.05f+.95f*overlap);
        float sign=(p.id%5)<2?-1.f:1.f;
        float lane=sinf(4.69f*x+f.phase*.68f+float(p.id%3)*2.0944f);
        float plume=(.012f+.13f*z*z*z);
        a.x+=gain*(.08f*strand+plume*(r-.5f)+.14f*(p.from.y-y));
        a.y+=gain*(sign*(.026f+plume)+.089f*lane+.041f*strand+.012f*(q-.5f)+.13f*(x-p.from.x));
        a.d+=gain*(.18f*strand+.27f*q);
        // Keep a narrow streaming crest between the moving clusters.
        float thread=wave*wave*overlap*(.27f+.65f*(1.f-z));
        a.y=blend(a.y,baseline[index]+arch(f,a.x)+.118f*lane+.019f*sign,thread);
        a.size=blend(a.size,size*(1.22f+.31f*z),wave*.84f);
        float travelLevel=level*(.24f+.31f*q+.46f*z*z)*(.28f+.72f*overlap)*(1.f-.54f*row.brief);
        a.r=blend(a.r,travelLevel*(.56f+.59f*warm),wave*.94f);
        a.g=blend(a.g,travelLevel*(.78f+.23f*l.g),wave*.94f);
        a.b=blend(a.b,travelLevel*(1.14f-.54f*warm),wave*.94f);
        p.live=a;
        if(row.timed && w>.60f)accent(f,p,struck,tag-p.word);
        stamp(v,p.live,easeBloom(w*6.f));
    }
    }
    carry(f,world,dt);
    return f.count;
}
}
