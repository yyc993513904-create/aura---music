#pragma once
// Post-lighting pass on the submitted world surface. The word mesh, acoustic
// analysis, momentum solver and the field feeding the next frame are read-only.
// All dimensions are in Lyric's 1.90 m reference plane, not display pixels.
namespace InkShelter {
struct Cover {
    static constexpr int W=100,Ht=48;
    static constexpr float px=30.f;
    float g[Ht][W];
    bool fill(const Lyric::Field& f){
        bool any=false;
        for(const auto& row:f.rows) {
            if(!row.count)continue;
            float t=clamp(row.progress/max(row.travel,.0001f),0.f,1.f);
            // Settled ink remains sheltered while scrolling. Dispersing dust
            // never cuts a moving hole in the background.
            float w=row.returning?1.f-easeBloom((t-.05f)*1.58f):
                    row.sliding?1.f:easeBloom((t-.42f)*1.82f);
            if(w<=.001f)continue;
            for(int i=0;i<row.count;i+=3) {
                const auto& p=row.stars[i];
                const auto& a=row.returning?p.from:p.live;
                float x=px*a.x+W*.5f;
                float y=px*(a.y+(row.returning?.163f*easeBloom(t*1.64f):0.f))+Ht*.5f;
                if(!(x>=1&&x<W-2&&y>=1&&y<Ht-2))continue;
                int j=int(x),k=int(y);x-=j;y-=k;
                g[k][j]+=w*(1.f-x)*(1.f-y);g[k][j+1]+=w*x*(1.f-y);
                g[k+1][j]+=w*(1.f-x)*y;g[k+1][j+1]+=w*x*y;any=true;
            }
        }
        if(!any)return false;
        // Three tent-like passes soften the field, so the envelope is
        // continuous over spaces and doesn't reveal the sampling grid.
        float tmp[Ht][W];
        for(int pass=0;pass<3;pass++){
            for(int y=0;y<Ht;y++){
                float v=0;
                for(int x=-3;x<W;x++){
                    if(x+3<W)v+=g[y][x+3];
                    if(x>=4)v-=g[y][x-4];
                    if(x>=0)tmp[y][x]=v*(1.f/7.f);
                }
            }
            for(int x=0;x<W;x++){
                float v=0;
                for(int y=-2;y<Ht;y++){
                    if(y+2<Ht)v+=tmp[y+2][x];
                    if(y>=3)v-=tmp[y-3][x];
                    if(y>=0)g[y][x]=max(0.f,v*.2f);
                }
            }
        }
        return true;
    }
    float at(float x,float y)const{
        x=x*px+W*.5f;y=y*px+Ht*.5f;
        if(!(x>=0&&x<W-1&&y>=0&&y<Ht-1))return 0.f;
        int j=int(x),k=int(y);x-=j;y-=k;
        float d=(g[k][j]*(1.f-x)+g[k][j+1]*x)*(1.f-y)
             +(g[k+1][j]*(1.f-x)+g[k+1][j+1]*x)*y;
        return d/(d+.29f);
    }
    inline float ink(const Vertex& v)const {
        if(v.z>-.68f)return 0.f;
        const float q=-1.90f/v.z;
        return at(q*v.x,q*(v.y-1.65f)+.09f);
    }
};
inline void wash(Vertex& v,float gain){
    v.r=float(v.r)*gain;v.g=float(v.g)*gain;v.b=float(v.b)*gain;
}
inline void apply(const Lyric::Field& f,Vertex* mesh){
    if(!f.count)return;
    Cover ink{};
    if(!ink.fill(f))return;
    constexpr int lights=N*3+4*H;
    constexpr int sheets=lights+STARS*4;
    static_assert(sheets+12*40*7+EXTRA==BASE_TOTAL);
    // Consult the edge midpoints as well as the corners on these coarse
    // surfaces. Otherwise a long triangle sweeps across a character fully lit.
    for(int i=0;i<8*40*7;++i){
        Vertex& v=mesh[sheets+i];
        if(v.z>-.68f||v.a<=.0001f)continue;
        const float q=-1.90f/v.z;
        float x=q*v.x,y=q*(v.y-1.65f)+.09f;
        if(abs(x)>1.88f||abs(y)>1.10f)continue;
        float a=ink.at(x,y);
        auto edge=[&](int offset){
            const auto& b=mesh[sheets+i+offset];
            if(b.z>-.68f)return;
            const float t=-.95f/b.z;
            a=max(a,.65f*ink.at(.5f*x+t*b.x,.5f*y+t*(b.y-1.65f)+.045f));
        };
        if(i%7>0)edge(-1);
        if(i%7<6)edge(1);
        if(i/7%40>0)edge(-7);
        if(i/7%40<39)edge(7);
        if(a<=.001f)continue;
        // A smooth highlight shoulder leaves translucent low light in place.
        // Scale all colour channels equally to retain the album palette.
        const float lum=max(0.f,.23f*float(v.r)+.63f*float(v.g)+.14f*float(v.b));
        const float gain=(1.f-.713f*a)/(1.f+1.91f*a*a*a*lum/(1.f+.44f*lum));
        wash(v,gain);
    }
    // Keep the granular texture of the cloud and the luminous tails of
    // outgoing lyric stars. The first STARS entries here are sky specks.
    for(int i=DUST;i<DUST+8*32;++i){
        auto* v=mesh+lights+i*4;
        if(v[0].a<=.001f)continue;
        float t=.5f*(ink.ink(v[0])+ink.ink(v[3]));
        if(t>.001f)for(int j=0;j<4;j++)wash(v[j],1.f-.58f*t);
    }
}
}
