package trevari31mass;

import com.fs.starfarer.api.Global;
import java.nio.IntBuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/** Reuse one GPU snapshot across both passes. No pixel readback to the CPU. */
final class Optics {
    static final String VERTEX =
        "#version 120\n"+
        "varying vec2 local;\n"+
        "void main(){ local=gl_MultiTexCoord0.xy; gl_Position=ftransform(); }\n";
    static final String FRAGMENT =
        "#version 120\n"+
        "// fx.x 0 = background lens behind disk, 1 = bare lens, 2 = compact bloom.\n"+
        "// local is measured in physical radii. No time term is used in the lens.\n"+
        "varying vec2 local;\n"+
        "uniform sampler2D scene;\n"+
        "uniform vec4 rect;\n"+
        "uniform vec3 fx;\n"+
        "uniform float powerLens, bloomGain;\n"+
        "float sq(float a){return a*a;}\n"+
        "vec2 rotate2(vec2 p,float a){float s=sin(a),c=cos(a);return vec2(c*p.x-s*p.y,s*p.x+c*p.y);}\n"+
        "float lum(vec3 c){return dot(c,vec3(.235,.655,.110));}\n"+
        "float inside(vec2 uv){\n"+
        "    vec2 d=min(uv,1.-uv)/rect.zw;\n"+
        "    return smoothstep(.75,6.,min(d.x,d.y));\n"+
        "}\n"+
        "vec3 readAt(vec2 uv){return texture2D(scene,uv).rgb;}\n"+
        "vec3 hot(vec2 u){\n"+
        "    vec3 c=readAt(u);\n"+
        "    return c*smoothstep(.34,.93,lum(c))*inside(u);\n"+
        "}\n"+
        "// A short scatter around highlights only. Preserve black, avoid any full-screen tint.\n"+
        "vec3 bloom(vec3 base,vec2 uv,float r,float size){\n"+
        "    vec2 w=rect.zw*max(1.,size*.095);\n"+
        "    vec2 a=vec2(w.x,0.),b=vec2(0.,w.y);\n"+
        "    vec3 h=.125*(hot(uv+a)+hot(uv-a)+hot(uv+b)+hot(uv-b));\n"+
        "    h+=.075*(hot(uv+a+b)+hot(uv-a-b)+hot(uv-a+b)+hot(uv+a-b));\n"+
        "    h+=.05*(hot(uv+2.*a)+hot(uv-2.*a)+hot(uv+2.*b)+hot(uv-2.*b));\n"+
        "    float mask=smoothstep(.994,1.056,r)*(1.-smoothstep(2.78,3.75,r));\n"+
        "    return base+(1.-base)*h*vec3(.138,.104,.064)*mask*bloomGain;\n"+
        "}\n"+
        "// Extract actual stellar highlights from the live frame. Unlike the preview\n"+
        "// atlas it has no separate star channel. Reject broad gradients and smooth\n"+
        "// nebulae by comparing each sample with its immediate surroundings.\n"+
        "vec3 grazingStars(vec2 center,vec2 dir,float d,float px,mat2 toScreen){\n"+
        "    float sigma=sqrt(sq(.0068)+sq(.51*px));\n"+
        "    if(d<-.5*px || d>.085+3.*sigma)return vec3(0.);\n"+
        "    float span=clamp(1.18/px,15.,.075/rect.w);\n"+
        "    vec2 ray=normalize(toScreen*rotate2(dir,powerLens*.29));\n"+
        "    vec2 side=vec2(-ray.y,ray.x);\n"+
        "    vec2 du=side*rect.zw*clamp(2.5+.013/px,2.5,5.);\n"+
        "    float energy=0.;\n"+
        "    vec3 chroma=vec3(0.);\n"+
        "    for(int i=0;i<36;i++){\n"+
        "        float x=(float(i)+.5)/18.-1.;\n"+
        "        vec2 s=center+ray*rect.zw*(x*span);\n"+
        "        vec3 src=readAt(s);\n"+
        "        float base=.5*(lum(readAt(s-du))+lum(readAt(s+du)));\n"+
        "        float star=max(0.,lum(src)-base-.012);\n"+
        "        float e=star*smoothstep(.012,.073,star)*(1.-smoothstep(.58,1.,abs(x)))*inside(s);\n"+
        "        e*=exp(-.5*sq((d-.030-.023*x)/sigma));\n"+
        "        energy+=e;\n"+
        "        chroma+=e*src/max(.008,max(src.r,max(src.g,src.b)));\n"+
        "    }\n"+
        "    vec3 tint=mix(chroma/max(.001,energy),vec3(1.,.752,.488),.63);\n"+
        "    return tint*(1.-exp(-energy*4.0))*min(1.,.016/sigma)*.49;\n"+
        "}\n"+
        "void main(){\n"+
        "    vec2 uv=(gl_FragCoord.xy-rect.xy)*rect.zw;\n"+
        "    vec2 dx=dFdx(local),dy=dFdy(local);\n"+
        "    float det=dx.x*dy.y-dx.y*dy.x;\n"+
        "    if(abs(det)<1.e-13)discard;\n"+
        "    mat2 toScreen=mat2(dy.y,-dx.y,-dy.x,dx.x)/det;\n"+
        "    float px=max(.000001,sqrt(abs(det)));\n"+
        "    float r=length(local);\n"+
        "    if(r>=fx.z || (fx.x>1.5 && r<=.994))discard;\n"+
        "    vec3 base=readAt(uv);\n"+
        "    vec3 result;\n"+
        "    if(fx.x>1.5)result=bloom(base,uv,r,1./px);\n"+
        "    else {\n"+
        "        float q=max(1.,r);\n"+
        "        float t=powerLens*(1.-smoothstep(4.,10.,q))/sq(q);\n"+
        "        vec2 src=rotate2(local*(1.-t*1.39),t*.265);\n"+
        "        vec2 lensUV=uv+(toScreen*(src-local))*rect.zw;\n"+
        "        vec3 sky=readAt(lensUV);\n"+
        "        vec2 dir=local/max(.0001,r);\n"+
        "        if(r<6. && r>.50){\n"+
        "            vec2 ray=rotate2(dir,t*.265);\n"+
        "            vec2 footprint=ray*(1.+t*1.39)-vec2(-ray.y,ray.x)*(1.-1.39*t)*2.*t*.265;\n"+
        "            vec2 stepUV=(toScreen*footprint)*rect.zw*px*.125;\n"+
        "            vec3 filtered=(readAt(lensUV-stepUV*3.)+readAt(lensUV-stepUV)\n"+
        "                         +readAt(lensUV+stepUV)+readAt(lensUV+stepUV*3.))*.25;\n"+
        "            sky=mix(sky,filtered,1.-smoothstep(3.2,6.,r));\n"+
        "        }\n"+
        "        sky=mix(base,sky,inside(lensUV));\n"+
        "        if(fx.x>.5 && r<6.9 && r>max(.1,1.-px)){\n"+
        "            float bend=smoothstep(.025,.65,powerLens/sq(q))*(1.-smoothstep(3.,5.8,r));\n"+
        "            float l=lum(sky),lit=smoothstep(.045,.16,l);\n"+
        "            vec3 warm=mix(vec3(1.36,.95,.59),vec3(1.08,1.,.89),smoothstep(.22,.66,l));\n"+
        "            vec3 graded=mix(sky,l*warm,lit*.80);\n"+
        "            sky=mix(sky,graded*(1.+.50*smoothstep(.008,.065,l)+.63*lit),bend);\n"+
        "            vec2 center=uv-(toScreen*local)*rect.zw;\n"+
        "            sky+=(1.-sky)*grazingStars(center,dir,r-1.,px,toScreen);\n"+
        "        }\n"+
        "        result=sky*smoothstep(-.5*px,.5*px,r-1.);\n"+
        "    }\n"+
        "    gl_FragColor=vec4(mix(base,clamp(result,0.,1.),fx.y),1.);\n"+
        "}\n";
    private static int program,fx,rect,scene,power,gain;
    private static boolean failed;
    private static final IntBuffer bounds=BufferUtils.createIntBuffer(16);
    private static int compile(int type,String code){
        int s=GL20.glCreateShader(type);
        if(s==0)throw new IllegalStateException("No shader support");
        GL20.glShaderSource(s,code);
        GL20.glCompileShader(s);
        if(GL20.glGetShaderi(s,GL20.GL_COMPILE_STATUS)==0){
            GL20.glDeleteShader(s);
            throw new IllegalStateException("Could not compile optics shader");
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
                throw new IllegalStateException("Could not link optics shader");
            }
            fx=GL20.glGetUniformLocation(program,"fx");
            rect=GL20.glGetUniformLocation(program,"rect");
            scene=GL20.glGetUniformLocation(program,"scene");
            power=GL20.glGetUniformLocation(program,"powerLens");
            gain=GL20.glGetUniformLocation(program,"bloomGain");
            if(fx<0 || rect<0 || scene<0 || power<0 || gain<0)throw new IllegalStateException("Missing optics uniforms");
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
    private static final Frame input=new Frame();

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
    static void draw(float cx,float cy,float radius,float alpha,int kind) {
        if(failed || alpha<=0)return;
        try{
            if(!viewport())return;
            if(program==0)init();
            int current=GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            int unit=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
            try{
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
                input.copy();
                if(input.texture==0)return;
                GL11.glDisable(GL11.GL_ALPHA_TEST);
                GL11.glDisable(GL11.GL_BLEND);
                GL11.glDisable(GL11.GL_CULL_FACE);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glDepthMask(false);
                GL11.glColorMask(true,true,true,false);
                GL20.glUseProgram(program);
                GL20.glUniform1i(scene,0);
                GL20.glUniform4f(rect,x0,y0,1f/w,1f/h);
                float outer=kind==2?3.75f:10f;
                GL20.glUniform1f(power,Options.strength);
                GL20.glUniform1f(gain,Options.bloom);
                GL20.glUniform3f(fx,kind,alpha,outer);
                float v=outer*radius;
                GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
                try{
                    GL11.glTexCoord2f(-outer,-outer);GL11.glVertex2f(cx-v,cy-v);
                    GL11.glTexCoord2f( outer,-outer);GL11.glVertex2f(cx+v,cy-v);
                    GL11.glTexCoord2f(-outer, outer);GL11.glVertex2f(cx-v,cy+v);
                    GL11.glTexCoord2f( outer, outer);GL11.glVertex2f(cx+v,cy+v);
                }finally{GL11.glEnd();}
            }finally{
                GL20.glUseProgram(current);
                GL13.glActiveTexture(unit);
                GL11.glPopAttrib();
            }
        }catch(RuntimeException | LinkageError e){
            failed=true;
            Appearance.log("Lensing and bloom disabled. Base visuals remain active. "+e);
        }
    }
}
