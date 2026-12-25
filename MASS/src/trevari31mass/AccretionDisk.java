package trevari31mass;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;
import org.lwjgl.opengl.GL11;

/**
 * In-plane emission from a thin disk. The time for an orbit grows with r^1.5.
 * Cross-fading two short phases of flow prevents indefinite texture stretching.
 * All world distances are in units of the local black hole's physical radius.
 */
public final class AccretionDisk extends BaseCustomEntityPlugin {
    transient java.util.Collection<RingLight> ringLights;
    private transient PlanetAPI hole;
    private transient Appearance look;
    boolean diskless(){return look!=null && look.diskless();}
    boolean debug(){return look!=null && look.debug;}
    void select(RingZones zones){if(look!=null)look.update(zones);}
    void restore(){if(look!=null)look.restore();}
    private transient SpriteAPI image;
    private double clock;
    private static final int STEPS = 144;
    private static final float OUTER = 4.55f;
    private static final float[] X = new float[STEPS+1], Y = new float[STEPS+1];
    static {
        for (int i=0;i<=STEPS;i++) {
            double a = 2*Math.PI*(i%STEPS)/STEPS;
            X[i]=(float)Math.cos(a); Y[i]=(float)Math.sin(a);
        }
    }
    void follow(PlanetAPI p, double seconds) {
        hole = p;
        look = new Appearance(p);
        image = Global.getSettings().getSprite("trevari31_mass", "disk");
        tick(seconds);
    }
    void tick(double seconds) {
        clock = seconds;
        if (hole != null && !hole.isExpired()) {
            entity.setLocation(hole.getLocation().x, hole.getLocation().y);
        }
    }
    @Override public float getRenderRange() {
        return hole == null ? 5000f : (look!=null && look.lens?10f:OUTER) * hole.getRadius() + 100f;
    }
    private static float smooth(float x) {
        x=Math.max(0f,Math.min(1f,x));
        return x*x*(3-2*x);
    }
    @Override public void render(CampaignEngineLayers layer, ViewportAPI view) {
        if (hole==null || hole.isExpired() || look==null ||
            view.getAlphaMult()<=0 || !(hole.getRadius()>0)) return;
        final float cx=hole.getLocation().x, cy=hole.getLocation().y;
        final float r=hole.getRadius();
        final float alpha=Math.min(1f,view.getAlphaMult());
        if(layer==CampaignEngineLayers.TERRAIN_2){
            // Sample before PLANETS and RINGS, so the hole cannot lens
            // its own light and neither ships nor UI get distorted.
            if(look.lens)Optics.draw(cx,cy,r,alpha,diskless()?1:0);
            return;
        }
        if(layer!=CampaignEngineLayers.TERRAIN_4)return;
        // The engine can order entities within a layer either way. Finish the
        // pending before/after RINGS comparison before drawing any disk.
        // RingLight consumes its capture once, even if its own callback follows.
        if(ringLights!=null)for(RingLight light:ringLights)light.render(layer,view);
        if(diskless()){
            shadow(cx,cy,r,alpha);
            return;
        }
        if(image==null)return;
        final double phase=clock%10.0;
        // At t=0 the first sample has zero shear. The next sample takes over at t=5.
        double local=phase<5.0 ? phase : phase-10.0;
        double second=phase-5.0;
        float mix=smooth((float)Math.abs(local)*0.2f);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA,GL11.GL_ONE_MINUS_SRC_ALPHA);
            image.bindTexture();
            if(mix<1f) draw(cx,cy,r,alpha,local,mix,false);
            if(mix>0f) draw(cx,cy,r,alpha,second,mix,true);
        } finally {
            GL11.glPopAttrib();
        }
        if(look.bloom)Optics.draw(cx,cy,r,alpha,2);
    }
    // The native planet supplies the silhouette too. Cover foreground
    // ring light inside it, without tracing a luminous, unbroken rim.
    private void shadow(float cx,float cy,float r,float alpha){
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        try{
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDepthMask(false);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA,GL11.GL_ONE_MINUS_SRC_ALPHA);
            for(int j=0;j<2;j++){
                float a=j==0?0f:.988f*r,b=j==0?.988f*r:1.003f*r;
                GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
                try{
                    for(int i=0;i<=STEPS;i++){
                        GL11.glColor4f(0,0,0,alpha);
                        GL11.glVertex2f(cx+X[i]*a,cy+Y[i]*a);
                        GL11.glColor4f(0,0,0,j==0?alpha:0);
                        GL11.glVertex2f(cx+X[i]*b,cy+Y[i]*b);
                    }
                }finally{GL11.glEnd();}
            }
        }finally{GL11.glPopAttrib();}
    }
    private void draw(float cx,float cy,float radius,float alpha,double sample,float mix,boolean top) {
        // For each radius, rotate the UV basis once. Reuse the rim in the next strip.
        float prevR=0,prevU=0,prevV=0,prevA=0;
        for(int k=0;k<=44;k++){
            float d=k==0 ? 0 : 0.68f+(OUTER-0.68f)*(k-1)/43;
            double v=0.112/Math.pow(Math.max(1.0,d),1.5);
            double angle=clock*0.031 + (v-0.031)*sample;
            float u=(float)Math.cos(angle)*d*0.1f, v2=(float)Math.sin(angle)*d*0.1f;
            float fade=alpha*(1-smooth((d-2.70f)/(OUTER-2.70f)));
            float a=top ? fade*mix : fade*(1-mix)/Math.max(0.00001f,1-fade*mix);
            float rad=d*radius;
            if(k>0){
                GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
                for(int i=0;i<=STEPS;i++){
                    float x=X[i], y=Y[i];
                    GL11.glColor4f(1,1,1,prevA);
                    GL11.glTexCoord2f(.5f+prevU*x-prevV*y,.5f+prevV*x+prevU*y);
                    GL11.glVertex2f(cx+prevR*x,cy+prevR*y);
                    GL11.glColor4f(1,1,1,a);
                    GL11.glTexCoord2f(.5f+u*x-v2*y,.5f+v2*x+u*y);
                    GL11.glVertex2f(cx+rad*x,cy+rad*y);
                }
                GL11.glEnd();
            }
            prevR=rad; prevU=u; prevV=v2; prevA=a;
        }
    }
}
