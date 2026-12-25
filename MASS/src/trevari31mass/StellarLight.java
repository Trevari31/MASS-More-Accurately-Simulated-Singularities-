package trevari31mass;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.impl.campaign.procgen.StarGenDataSpec;
import java.awt.Color;

/** Local reflection on top of the native black-hole light. Its reach is
 * independent of both distant purple correction and automatic selection. */
final class StellarLight {
    static final float FULL=5f, END=12f;
    Color warm=new Color(255,180,140), pale=new Color(255,240,200);
    StellarLight(){
        try{
            Object entry=Global.getSettings().getSpec(StarGenDataSpec.class,"star_orange",true);
            if(entry instanceof StarGenDataSpec){
                StarGenDataSpec spec=(StarGenDataSpec)entry;
                Color a=spec.getLightColorMin(),b=spec.getLightColorMax();
                if(a!=null && b!=null){warm=a;pale=b;}
            }
        }catch(RuntimeException | LinkageError ignored){
            // Use the vanilla 0.98a star_gen_data.csv endpoints above.
        }
    }
    // Used only without the pixel filter, on entirely local bands.
    Color fallback(Color old,float distance){
        float f=Math.min(1f,Math.max(0f,(distance-FULL)/(END-FULL)));
        f=f*f*(3f-2f*f);
        float peak=Math.max(old.getRed(),Math.max(old.getGreen(),old.getBlue()))/255f;
        Color base=old;
        int r=old.getRed(),g=old.getGreen(),b=old.getBlue();
        if(Math.min(r,b)>g+.08f*peak*255f){
            float level=(.2126f*r+.7152f*g+.0722f*b)/100f;
            Color a=BlackHoleLight.AMBER;
            base=new Color(Math.min(255,Math.round(a.getRed()*level)),Math.min(255,Math.round(a.getGreen()*level)),
                           Math.min(255,Math.round(a.getBlue()*level)),old.getAlpha());
        }
        return new Color(channel(base.getRed(),warm.getRed(),pale.getRed(),peak,f),
                         channel(base.getGreen(),warm.getGreen(),pale.getGreen(),peak,f),
                         channel(base.getBlue(),warm.getBlue(),pale.getBlue(),peak,f),old.getAlpha());
    }
    private static int channel(int old,int a,int b,float level,float fade){
        return Math.round(old*fade+(a+(b-a)*fade)*level*(1-fade));
    }
}
