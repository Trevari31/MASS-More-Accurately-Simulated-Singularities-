package trevari31mass;

import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;
import org.lwjgl.opengl.GL11;

/** The stock halo mask, drawn additively above the accretion disk and below fleets. */
public final class RimLight extends BaseCustomEntityPlugin {
    transient AccretionDisk source;
    private transient PlanetAPI hole;
    private transient SpriteAPI mask;
    private double clock;
    private boolean disabled;
    private static final int STEPS=144;
    private static final float[] X=new float[STEPS+1],Y=new float[STEPS+1];
    private static final float[] RADII={.965f,1.015f,1.10f,1.24f,1.50f,1.86f,2.35f,3.05f,3.9f};
    private static final float[] GAIN={0,.40f,.97f,1f,.88f,.68f,.49f,.23f,0};
    private final float[] light=new float[STEPS+1];
    static {
        for(int i=0;i<=STEPS;i++){
            double theta=(i%STEPS)*(2*Math.PI/STEPS);
            X[i]=(float)Math.cos(theta);
            Y[i]=(float)Math.sin(theta);
        }
    }
    void follow(PlanetAPI body,SpriteAPI halo,double seconds){
        hole=body;mask=halo;tick(seconds);
    }
    void tick(double seconds){
        clock=seconds;
        if(hole!=null && !hole.isExpired())
            entity.setLocation(hole.getLocation().x,hole.getLocation().y);
    }
    @Override public float getRenderRange(){
        return hole==null?5000f:hole.getRadius()*4f+100;
    }
    @Override public void render(CampaignEngineLayers layer,ViewportAPI view){
        if(source!=null && source.diskless())return;
        if(disabled || layer!=CampaignEngineLayers.TERRAIN_5 || hole==null || hole.isExpired()
           || mask==null || view.getAlphaMult()<=0 || hole.getRadius()<=0)return;
        float radius=hole.getRadius(),cx=hole.getLocation().x,cy=hole.getLocation().y;
        // Move the uneven illumination over the texture without moving the inner edge.
        double phase=clock*.42, pulse=1+.075*Math.sin(clock*1.6);
        float strength=Math.min(1,view.getAlphaMult())*.245f*(float)pulse*Options.halo;
        for(int i=0;i<STEPS;i++){
            double angle=2*Math.PI*i/STEPS;
            light[i]=strength*(float)(.69+.22*Math.cos(angle+phase)+.16*Math.cos(2*(angle+phase)-.9)
                        +.10*Math.sin(3*angle+clock*.85));
        }
        light[STEPS]=light[0];
        try{
            GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
            try{
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glDisable(GL11.GL_CULL_FACE);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glDisable(GL11.GL_ALPHA_TEST);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA,GL11.GL_ONE);
                mask.bindTexture();
                for(int j=1;j<RADII.length;j++){
                    GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
                    try{
                        for(int i=0;i<=STEPS;i++){
                            vertex(i,j-1,cx,cy,radius);
                            vertex(i,j,cx,cy,radius);
                        }
                    }finally{GL11.glEnd();}
                }
            }finally{GL11.glPopAttrib();}
        }catch(RuntimeException | LinkageError ex){
            disabled=true;
            System.out.println("M.A.S.S. 1.0.0 - optional glow disabled. "+ex);
        }
    }
    private void vertex(int i,int j,float cx,float cy,float radius){
        float x=X[i]*RADII[j],y=Y[i]*RADII[j];
        GL11.glColor4f(1f,.57f,.20f,light[i]*GAIN[j]);
        GL11.glTexCoord2f(.5f+x/9.9f,.5f+y/9.9f);
        GL11.glVertex2f(cx+radius*x,cy+radius*y);
    }
}
