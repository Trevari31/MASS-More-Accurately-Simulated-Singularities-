package trevari31mass;

import com.fs.starfarer.api.Global;
import java.nio.IntBuffer;
import com.fs.starfarer.api.campaign.JumpPointAPI;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

/** Draw only inside the aperture measured after the stock jump pass.
 * The diskless lens samples the sky captured before Starsector draws any windows. */
final class PortalPass {
    static final String VERTEX =
        "#version 120\n"+
        "uniform sampler2D scene;\n"+
        "uniform vec3 screen;\n"+
        "uniform vec3 sizeInfo;\n"+
        "varying vec2 local;\n"+
        "varying vec2 center;\n"+
        "varying float opening;\n"+
        "float purple(vec2 p){\n"+
        "    vec3 c=texture2DLod(scene,p,0.0).rgb;\n"+
        "    return smoothstep(0.20,0.60,c.b)*smoothstep(0.10,0.36,c.r)*smoothstep(0.04,0.20,c.b-c.g);\n"+
        "}\n"+
        "float rim(vec2 pos,float r){\n"+
        "    vec3 d=vec3(r/screen.xy,0.0);\n"+
        "    return 0.25*(purple(pos+d.xz)+purple(pos-d.xz)+purple(pos+d.zy)+purple(pos-d.zy));\n"+
        "}\n"+
        "void main(){\n"+
        "    vec4 clip=ftransform();\n"+
        "    center=0.5+0.5*clip.xy/clip.w;\n"+
        "    float edge=sizeInfo.x;\n"+
        "    // Once calibrated, a portal no longer samples the live rim.\n"+
        "    if(edge<=0.0){\n"+
        "        float r=2.0,prev=0.0;\n"+
        "        for(int i=0;i<53;i++){\n"+
        "            if(r>260.0)break;\n"+
        "            if(rim(center,r)>0.45){\n"+
        "                for(int j=0;j<4;j++){\n"+
        "                    float m=0.5*(r+prev);\n"+
        "                    if(rim(center,m)>0.45)r=m;\n"+
        "                    else prev=m;\n"+
        "                }\n"+
        "                edge=0.5*(r+prev);\n"+
        "                break;\n"+
        "            }\n"+
        "            prev=r;\n"+
        "            r+=max(0.75,r*0.085);\n"+
        "        }\n"+
        "    }\n"+
        "    opening=edge;\n"+
        "    if(edge<3.0 || min(min(center.x,center.y),min(1.0-center.x,1.0-center.y))<0.0)opening=0.0;\n"+
        "    local=gl_MultiTexCoord0.xy*opening;\n"+
        "    clip.xy+=local*2.0*clip.w/screen.xy;\n"+
        "    gl_Position=clip;\n"+
        "}\n";
    static final String FRAGMENT =
        "#version 120\n"+
        "uniform sampler2D art;\n"+
        "uniform sampler2D scene;\n"+
        "uniform sampler2D sky;\n"+
        "uniform vec3 screen;\n"+
        "uniform vec3 sizeInfo;\n"+
        "uniform int quiet;\n"+
        "uniform vec4 motion;\n"+
        "varying vec2 local;\n"+
        "varying vec2 center;\n"+
        "varying float opening;\n"+
        "vec3 atAngle(vec2 z,float angle){\n"+
        "    float c=cos(angle),s=sin(angle);\n"+
        "    return texture2D(art,vec2(.5)+vec2(c*z.x-s*z.y,s*z.x+c*z.y)*.1).rgb;\n"+
        "}\n"+
        "vec3 disk(vec2 z){\n"+
        "    float r=length(z);\n"+
        "    float shear=.112/pow(max(1.0,r),1.5)-.031;\n"+
        "    vec3 c=mix(atAngle(z,motion.x+motion.y*shear),atAngle(z,motion.x+motion.z*shear),motion.w);\n"+
        "    float glow=smoothstep(.995,1.055,r)*(1.0-smoothstep(2.78,3.75,r))*smoothstep(.627,1.706,c.r+c.g);\n"+
        "    return min(vec3(1.0),c*vec3(1.055,1.008,.94)+(1.0-c)*glow*vec3(.12,.083,.05))*(1.0-smoothstep(2.7,4.55,r));\n"+
        "}\n"+
        "vec2 spin(vec2 p,float a){\n"+
        "    float c=cos(a),s=sin(a);\n"+
        "    return vec2(p.x*c-p.y*s,p.x*s+p.y*c);\n"+
        "}\n"+
        "// A faint, distant star layer for dark areas of hyperspace. It stays fixed\n"+
        "// in camera space at rest. Its only offset is a world-space displacement.\n"+
        "vec3 sparseStars(vec2 p,float pixel){\n"+
        "    vec2 grid=p*2.18;\n"+
        "    vec2 cell=floor(grid);\n"+
        "    vec3 seed=fract(vec3(cell.xyx)*vec3(.1031,.1030,.0973));\n"+
        "    seed+=dot(seed,seed.yzx+33.33);\n"+
        "    vec3 z=fract((seed.xxy+seed.yxx)*seed.zyx);\n"+
        "    vec2 delta=(fract(grid)-(.20+.60*z.xy))/2.18;\n"+
        "    float d2=dot(delta,delta);\n"+
        "    float core=.012+.010*z.z;\n"+
        "    float s=core*core+.08*pixel*pixel;\n"+
        "    float gain=1.35+1.55*smoothstep(.008,.042,pixel);\n"+
        "    float point=gain*(.24+.92*z.z*z.z)*core*core/s;\n"+
        "    float flux=point*(exp(-.5*d2/s)+.10*exp(-.08*d2/s));\n"+
        "    return flux*mix(vec3(.78,.86,1.),vec3(1.,.84,.64),z.y);\n"+
        "}\n"+
        "vec2 lensMap(vec2 pos){\n"+
        "    float r=length(pos);\n"+
        "    // Same 2.5 strength and angular deflection as the in-system bare lens.\n"+
        "    // Reduce the bend to zero at the lip of this much smaller opening.\n"+
        "    float q=max(1.,r/.49);\n"+
        "    float t=motion.z*(1.-smoothstep(.53,1.0,r))/(q*q);\n"+
        "    return spin(pos*(1.-1.39*t),.265*t);\n"+
        "}\n"+
        "vec3 rayColor(vec2 p,float opening){\n"+
        "    vec2 sampleUV=center+p*opening/screen.xy;\n"+
        "    vec2 margin=min(sampleUV,vec2(1.)-sampleUV)*screen.xy;\n"+
        "    float inside=smoothstep(.5,3.,min(margin.x,margin.y));\n"+
        "    // Never use the post-jump scene as lens input. That would bend the\n"+
        "    // original portrait, nearby portals or the animated purple rim.\n"+
        "    vec3 c=vec3(.013,.012,.035);\n"+
        "    if(sizeInfo.y>.5)c=mix(c,texture2D(sky,sampleUV).rgb,inside);\n"+
        "    float l=dot(c,vec3(.235,.655,.110));\n"+
        "    vec3 detail=sparseStars(p+motion.xy,1./opening);\n"+
        "    c+=vec3(.016,.024,.05)*(1.-smoothstep(.035,.20,l));\n"+
        "    vec3 tint=mix(c,l*vec3(1.13,1.02,.90),.35*smoothstep(.06,.26,l));\n"+
        "    return tint*(1.04+.54*smoothstep(.035,.28,l))+detail*(.92-.55*smoothstep(.12,.55,l));\n"+
        "}\n"+
        "vec3 bareLens(vec2 xy,float r,float opening){\n"+
        "    float pixel=1./opening;\n"+
        "    if(r<=.49-.55*pixel)return vec3(0.);\n"+
        "    vec2 radial=xy/max(.01,r)*pixel;\n"+
        "    vec2 tang=vec2(-radial.y,radial.x);\n"+
        "    // Integrate across the pixel footprint. A crossing star becomes an\n"+
        "    // arc, but empty sky cannot create a self-luminous ring.\n"+
        "    vec3 light=vec3(0.);\n"+
        "    for(int i=0;i<6;i++){\n"+
        "        float k=(float(i)+.5)/6.-.5;\n"+
        "        vec2 samplePoint=xy+radial*k+tang*(mod(float(i),2.)-.5)*.38;\n"+
        "        light+=rayColor(lensMap(samplePoint),opening);\n"+
        "    }\n"+
        "    return min(vec3(1.),light/6.)*smoothstep(.49-.55*pixel,.49+.55*pixel,r);\n"+
        "}\n"+
        "\n"+
        "void main(){\n"+
        "    vec2 xy=local/opening;\n"+
        "    float r=length(xy);\n"+
        "    vec2 px=fwidth(xy);\n"+
        "    if(r>=1.0)discard;\n"+
        "    vec3 c;\n"+
        "    if(quiet!=0)c=bareLens(xy,r,opening);\n"+
        "    else{\n"+
        "        vec2 z=xy*3.90;\n"+
        "        vec2 a=px*.975,b=vec2(a.x,-a.y);\n"+
        "        c=(disk(z+a)+disk(z-a)+disk(z+b)+disk(z-b))*.25;\n"+
        "    }\n"+
        "    gl_FragColor=vec4(c,screen.z*(1.0-smoothstep(.91,1.0,r)));\n"+
        "}\n";
    private static int program,art,scene,screen,quiet,sky,sizeInfo,motion,prevUnit,prev;
    private static final IntBuffer bounds=BufferUtils.createIntBuffer(16);
    private static int compile(int type,String code){
        int s=GL20.glCreateShader(type);
        if(s==0)throw new IllegalStateException("No shader support");
        GL20.glShaderSource(s,code);
        GL20.glCompileShader(s);
        if(GL20.glGetShaderi(s,GL20.GL_COMPILE_STATUS)==0){
            GL20.glDeleteShader(s);
            throw new IllegalStateException("Could not compile portal shader");
        }
        return s;
    }
    private static void init(){
        int vert=0,frag=0;
        try{
            vert=compile(GL20.GL_VERTEX_SHADER,VERTEX);
            frag=compile(GL20.GL_FRAGMENT_SHADER,FRAGMENT);
            program=GL20.glCreateProgram();
            GL20.glAttachShader(program,vert);
            GL20.glAttachShader(program,frag);
            GL20.glLinkProgram(program);
            if(GL20.glGetProgrami(program,GL20.GL_LINK_STATUS)==0){
                GL20.glDeleteProgram(program);program=0;
                throw new IllegalStateException("Could not link portal shader");
            }
            art=GL20.glGetUniformLocation(program,"art");
            scene=GL20.glGetUniformLocation(program,"scene");
            screen=GL20.glGetUniformLocation(program,"screen");
            quiet=GL20.glGetUniformLocation(program,"quiet");
            sky=GL20.glGetUniformLocation(program,"sky");
            sizeInfo=GL20.glGetUniformLocation(program,"sizeInfo");
            motion=GL20.glGetUniformLocation(program,"motion");
            if(sky<0||sizeInfo<0||motion<0||art<0||scene<0||screen<0||quiet<0)throw new IllegalStateException("Missing portal uniform");
        }finally{
            if(vert!=0)GL20.glDeleteShader(vert);
            if(frag!=0)GL20.glDeleteShader(frag);
        }
    }
    private static int x0,y0,w,h;
    private static final class Frame {
        int texture,width,height;
        void copy(){
            if(texture==0){
                texture=GL11.glGenTextures();
                if(texture==0)throw new IllegalStateException("No texture available");
            }
            GL11.glBindTexture(GL11.GL_TEXTURE_2D,texture);
            if(width!=w||height!=h){
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER,GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER,GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_S,GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_T,GL12.GL_CLAMP_TO_EDGE);
                GL11.glCopyTexImage2D(GL11.GL_TEXTURE_2D,0,GL11.GL_RGBA8,x0,y0,w,h,0);
                width=w;height=h;
            }else{
                GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,x0,y0,w,h);
            }
        }
    }
    private static boolean viewport(){
        try{
            ((java.nio.Buffer)bounds).clear();
            GL11.glGetInteger(GL11.GL_VIEWPORT,bounds);
            x0=bounds.get(0);y0=bounds.get(1);w=bounds.get(2);h=bounds.get(3);
        }catch(NoSuchMethodError missing){
            x0=0;y0=0;
            w=Math.round(Global.getSettings().getScreenWidthPixels());
            h=Math.round(Global.getSettings().getScreenHeightPixels());
        }
        return w>0 && h>0;
    }
    private static final Frame frame=new Frame(), background=new Frame();
    private static int bx,by;
    private static boolean paired;
    // A one-time measurement when a destination enters view. Use a world-space
    // aperture for the disk so purple highlights cannot pulse the disk size.
    private static final java.nio.ByteBuffer pixels=BufferUtils.createByteBuffer(384*384*4);
    private static final float[] edges=new float[12];
    private static int sampled;
    static float measure(java.nio.ByteBuffer data,int stride,float cx,float cy){
        int hits=0;
        float limit=Math.min(Math.min(cx,cy),stride-Math.max(cx,cy))-1;
        for(int i=0;i<12;i++){
            double angle=i*Math.PI/6;
            double dx=Math.cos(angle),dy=Math.sin(angle);
            for(float r=2;r<limit;r+=.5f){
                int k=4*((int)(cx+dx*r)+stride*(int)(cy+dy*r));
                int red=data.get(k)&255,green=data.get(k+1)&255,blue=data.get(k+2)&255;
                if(red>65 && blue>103 && blue>green+34){
                    edges[hits++]=r;
                    break;
                }
            }
        }
        if(hits<7)return 0;
        java.util.Arrays.sort(edges,0,hits);
        float median=.5f*(edges[hits/2]+edges[(hits-1)/2]);
        if(median<5)return 0;
        int consistent=0;
        for(int i=0;i<hits;i++)if(Math.abs(edges[i]-median)<=Math.max(2f,median*.16f))consistent++;
        if(consistent<7)return 0;
        return median;
    }
    private static boolean noMeasure;
    static void calibrate(float x,float y,PortalImages.Shown p,com.fs.starfarer.api.combat.ViewportAPI v){
        if(noMeasure)return;
        try{
            float sx=w/v.getVisibleWidth(),sy=h/v.getVisibleHeight();
            if(!Float.isFinite(sx) || !Float.isFinite(sy) || sx<=0 || sy<=0)return;
            if(p.retry>0){p.retry--;return;}
            if(sampled>0)return;
            float cx=(x-v.getLLX())*sx,cy=(y-v.getLLY())*sy;
            int half=Math.min(192,(int)Math.min(Math.min(cx,cy),Math.min(w-cx,h-cy))-1);
            half-=half%2;
            if(half<12)return;
            int left=Math.round(cx)-half,bottom=Math.round(cy)-half;
            ((java.nio.Buffer)pixels).clear();
            sampled++;
            GL11.glReadPixels(x0+left,y0+bottom,2*half,2*half,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,pixels);
            float edge=measure(pixels,2*half,cx-left,cy-bottom);
            if(edge>0)p.edgeWorld=edge/sx;
            else p.retry=6;
        }catch(RuntimeException | LinkageError unavailable){
            noMeasure=true;
            Appearance.log("Portal calibration unavailable. "+unavailable);
        }
    }
    static boolean begin(float amount,boolean captured,boolean early){
        if(!viewport())return false;
        if(program==0)init();
        prevUnit=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        prev=GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        boolean ready=false;
        try{
            if(early){
                GL13.glActiveTexture(GL13.GL_TEXTURE2);
                background.copy();
                bx=x0;by=y0;
                paired=false;
            }else{
                GL13.glActiveTexture(GL13.GL_TEXTURE1);
                frame.copy();
                sampled=0;
                paired=captured && bx==x0 && by==y0 && background.width==w && background.height==h;
                GL13.glActiveTexture(GL13.GL_TEXTURE2);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D,paired?background.texture:frame.texture);
            }
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glColorMask(true,true,true,false);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA,GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL20.glUseProgram(program);
            GL20.glUniform1i(art,0);
            GL20.glUniform1i(scene,1);
            GL20.glUniform1i(sky,2);
            GL20.glUniform3f(screen,w,h,amount);
            ready=true;
            return true;
        }finally{if(!ready)end();}
    }
    static void paint(JumpPointAPI point,PortalImages.Shown portrait,com.fs.starfarer.api.combat.ViewportAPI view){
        boolean dark=portrait.diskless();
        if(!dark)portrait.sprite.bindTexture();
        float x=point.getLocation().x,y=point.getLocation().y;
        float edge=portrait.edgeWorld*w/Math.max(1f,view.getVisibleWidth());
        GL20.glUniform3f(sizeInfo,edge,paired?1f:0f,1f);
        GL20.glUniform1i(quiet,dark?1:0);
        if(dark){
            // Coordinates in world units. There is deliberately no time term.
            // Zoom about a fixed camera center leaves the distant stars in place.
            float cx=view.getLLX()+.5f*view.getVisibleWidth();
            float cy=view.getLLY()+.5f*view.getVisibleHeight();
            GL20.glUniform4f(motion,(cx+.37f*x)/360f,(cy+.37f*y)/360f,portrait.lens?Options.strength:0f,0f);
        }else{
            double t=portrait.motion.diskSeconds();
            double phase=t%10.0;
            float local=(float)(phase<5.0?phase:phase-10.0);
            float mix=Math.abs(local)*.2f;
            GL20.glUniform4f(motion,(float)((t*.031)%(2*Math.PI)),local,(float)(phase-5),mix*mix*(3-2*mix));
        }
        GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
        try{
            GL11.glTexCoord2f(-1,-1);GL11.glVertex2f(x,y);
            GL11.glTexCoord2f( 1,-1);GL11.glVertex2f(x,y);
            GL11.glTexCoord2f(-1, 1);GL11.glVertex2f(x,y);
            GL11.glTexCoord2f( 1, 1);GL11.glVertex2f(x,y);
        }finally{GL11.glEnd();}
    }
    static void end(){
        GL20.glUseProgram(prev);
        GL13.glActiveTexture(prevUnit);
        GL11.glPopAttrib();
    }
}
