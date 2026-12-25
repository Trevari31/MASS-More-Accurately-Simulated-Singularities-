package trevari31mass;

import com.fs.starfarer.api.Global;
import java.nio.IntBuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/** Compare the scene immediately before and after RINGS. Never grade a single frame. */
final class RingColorPass {
    static final String VERTEX =
        "#version 120\n"+
        "varying vec2 local;\n"+
        "void main(){ local=gl_MultiTexCoord0.xy; gl_Position=ftransform(); }\n";
    // Preserve the native band coverage and distinguish accreting dust from distant rocky bands.
    static final String FRAGMENT =
        "#version 120\n"+
        "uniform sampler2D backdrop;\n"+
        "uniform sampler2D stage;\n"+
        "uniform vec4 rect;\n"+
        "uniform vec3 zone;\n"+
        "uniform vec3 warm;\n"+
        "uniform vec3 pale;\n"+
        "uniform vec3 reflected;\n"+
        "uniform vec4 spans[8];\n"+
        "uniform vec4 excludeBand[8];\n"+
        "varying vec2 local;\n"+
        "void main(){\n"+
        "    float d=length(local);\n"+
        "    if(d<=1.85)discard;\n"+
        "    vec2 p=(gl_FragCoord.xy-rect.xy)*rect.zw;\n"+
        "    vec3 bg=texture2D(backdrop,p).rgb*255.0;\n"+
        "    vec3 c=texture2D(stage,p).rgb*255.0;\n"+
        "    vec3 q=c-bg;\n"+
        "    float peak=max(q.r,max(q.g,q.b));\n"+
        "    if(peak<0.55)discard;\n"+
        "    // Replace only the purple component left in the rendered ring light.\n"+
        "    // Distant rocky belts only need correction for the stock purple component.\n"+
        "    float violet=smoothstep(0.012,0.12,(min(q.r,q.b)-q.g)/peak);\n"+
        "    float dustMask=0.0;\n"+
        "    float mask=0.0;\n"+
        "    for(int i=0;i<8;i++){\n"+
        "        vec4 band=spans[i];\n"+
        "        if(band.w==0.0)break;\n"+
        "        float r=length(local-band.xy);\n"+
        "        float inner=band.z<=0.0?1.0:smoothstep(band.z,band.z+0.12,r);\n"+
        "        float edge=abs(band.w);\n"+
        "        float coverage=inner*(1.0-smoothstep(edge-0.12,edge,r));\n"+
        "        if(band.w<0.0)dustMask=max(dustMask,coverage);\n"+
        "        mask=max(mask,coverage);\n"+
        "    }\n"+
        "    if(mask<=0.0 || (dustMask<=0.0 && d>=zone.y && violet<=0.0))discard;\n"+
        "    for(int i=0;i<8;i++){\n"+
        "        vec4 band=excludeBand[i];\n"+
        "        if(band.w<=0.0)break;\n"+
        "        float r=length(local-band.xy);\n"+
        "        if(r>=band.z && r<=band.w)discard;\n"+
        "    }\n"+
        "    vec3 old=max(q,vec3(0.0));\n"+
        "    float luma=dot(old,vec3(0.2126,0.7152,0.0722));\n"+
        "    vec3 base=mix(old,reflected*luma,violet);\n"+
        "    float fade=smoothstep(zone.x,zone.y,d);\n"+
        "    float cool=1.0-smoothstep(0.32,0.50,(q.r-q.b)/peak);\n"+
        "    vec3 target=mix(base,mix(warm,pale,fade)*peak,(1.0-fade)*cool);\n"+
        "    // Preserve contrast and fade the material correction at each ice/dust boundary.\n"+
        "    float coverage=dustMask/max(mask,0.0001);\n"+
        "    float alreadyWarm=smoothstep(0.56,0.76,(old.r-old.b)/peak);\n"+
        "    vec3 amber=vec3(1.72,0.87,0.32)*max(luma,peak*0.66);\n"+
        "    target=mix(target,amber,0.94*coverage*(1.0-alreadyWarm));\n"+
        "    float weight=mask*zone.z*smoothstep(1.85,2.70,d);\n"+
        "    weight*=1.0-smoothstep(134.0,224.0,peak);\n"+
        "    gl_FragColor=vec4(clamp(c+(target-old)*weight,0.0,255.0)/255.0,1.0);\n"+
        "}\n";
    private static int program,zone,rect,stage,backdrop;
    private static int warm,pale,reflected;
    private static final int[] spans=new int[8],excluded=new int[8];
    private static boolean failed;
    static boolean failed(){return failed;}
    private static final IntBuffer bounds=BufferUtils.createIntBuffer(16);
    private static int compile(int type,String code){
        int s=GL20.glCreateShader(type);
        if(s==0)throw new IllegalStateException("No shader support");
        GL20.glShaderSource(s,code);
        GL20.glCompileShader(s);
        if(GL20.glGetShaderi(s,GL20.GL_COMPILE_STATUS)==0){
            GL20.glDeleteShader(s);
            throw new IllegalStateException("Could not compile ring shader");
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
                throw new IllegalStateException("Could not link ring shader");
            }
            rect=GL20.glGetUniformLocation(program,"rect");
            zone=GL20.glGetUniformLocation(program,"zone");
            stage=GL20.glGetUniformLocation(program,"stage");
            backdrop=GL20.glGetUniformLocation(program,"backdrop");
            warm=GL20.glGetUniformLocation(program,"warm");
            pale=GL20.glGetUniformLocation(program,"pale");
            reflected=GL20.glGetUniformLocation(program,"reflected");
            for(int i=0;i<spans.length;i++){
                spans[i]=GL20.glGetUniformLocation(program,"spans["+i+"]");
                excluded[i]=GL20.glGetUniformLocation(program,"excludeBand["+i+"]");
                if(spans[i]<0 || excluded[i]<0 || reflected<0)throw new IllegalStateException("Missing band mask uniform");
            }
        }finally{
            if(vert!=0)GL20.glDeleteShader(vert);
            if(frag!=0)GL20.glDeleteShader(frag);
        }
    }
    // One reusable pair per OpenGL context. All holes in this viewport see the
    // same pre-ring scene. Each RingLight independently requires a fresh pair.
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
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER,GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER,GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_S,GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_T,GL12.GL_CLAMP_TO_EDGE);
                GL11.glCopyTexImage2D(GL11.GL_TEXTURE_2D,0,GL11.GL_RGBA8,x0,y0,w,h,0);
                width=w;height=h;
            }else{
                GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,x0,y0,w,h);
            }
        }
    }
    private static final Frame before=new Frame(),after=new Frame();
    private static int bx,by;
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
    static boolean capture(){
        if(failed || !viewport())return false;
        if(program==0)init();
        int prevUnit=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        try{
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            before.copy();
            bx=x0;by=y0;
            return true;
        }finally{
            GL13.glActiveTexture(prevUnit);
            GL11.glPopAttrib();
        }
    }
    static void draw(float x,float y,float radius,RingZones.Bounds bounds,StellarLight light,float extent,float amount){
        if(failed || program==0 || !(extent>0) || !Float.isFinite(extent) ||
            bounds.excluded.size()>excluded.length || !viewport() || x0!=bx || y0!=by ||
            w!=before.width || h!=before.height)return;
        int prev=GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevUnit=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        try{
            GL13.glActiveTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D,before.texture);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            after.copy();
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glColorMask(true,true,true,false);
            GL20.glUseProgram(program);
            GL20.glUniform1i(stage,0);
            GL20.glUniform1i(backdrop,1);
            GL20.glUniform4f(rect,x0,y0,1f/w,1f/h);
            GL20.glUniform3f(warm,light.warm.getRed()/255f,light.warm.getGreen()/255f,light.warm.getBlue()/255f);
            GL20.glUniform3f(pale,light.pale.getRed()/255f,light.pale.getGreen()/255f,light.pale.getBlue()/255f);
            java.awt.Color a=BlackHoleLight.AMBER;
            GL20.glUniform3f(reflected,a.getRed()/100f,a.getGreen()/100f,a.getBlue()/100f);
            GL20.glUniform3f(zone,StellarLight.FULL,StellarLight.END,amount);
            float outer=extent/radius;
            for(int i=0;i<excluded.length;i++){
                if(i>=bounds.excluded.size()){
                    GL20.glUniform4f(excluded[i],0,0,0,0);
                    break;
                }
                RingZones.Span guard=bounds.excluded.get(i);
                GL20.glUniform4f(excluded[i],(guard.center.getLocation().x-x)/radius,
                    (guard.center.getLocation().y-y)/radius,guard.inner,guard.outer);
            }
            for(int j=0;j<bounds.spans.size();j+=spans.length){
                for(int i=0;i<spans.length;i++){
                    if(i+j>=bounds.spans.size()){
                        GL20.glUniform4f(spans[i],0,0,0,0);
                        break;
                    }
                    RingZones.Span band=bounds.spans.get(i+j);
                    // Negative outer radius marks dust and ice. Zero terminates this batch.
                    GL20.glUniform4f(spans[i],(band.center.getLocation().x-x)/radius,
                        (band.center.getLocation().y-y)/radius,band.inner,band.dust?-band.outer:band.outer);
                }
                GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
                try{
                    GL11.glTexCoord2f(-outer,-outer);GL11.glVertex2f(x-extent,y-extent);
                    GL11.glTexCoord2f( outer,-outer);GL11.glVertex2f(x+extent,y-extent);
                    GL11.glTexCoord2f(-outer, outer);GL11.glVertex2f(x-extent,y+extent);
                    GL11.glTexCoord2f( outer, outer);GL11.glVertex2f(x+extent,y+extent);
                }finally{GL11.glEnd();}
            }
        }finally{
            GL20.glUseProgram(prev);
            GL13.glActiveTexture(prevUnit);
            GL11.glPopAttrib();
        }
    }
    static void disable(Throwable error){
        if(!failed)System.out.println("M.A.S.S. 1.0.0 - native ring tint only. "+error);
        failed=true;
    }
}
