package trevari31mass;

import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;

/** A moving pool of light. Band positions remain relative to their native focus. */
public final class RingLight extends BaseCustomEntityPlugin {
    private transient PlanetAPI source;
    private transient RingZones.Bounds mask;
    private transient StellarLight palette;
    private transient boolean captured;
    void attach(PlanetAPI hole,RingZones.Bounds bands,StellarLight light){
        source=hole;mask=bands;palette=light;follow();
    }
    void follow(){
        captured=false;
        if(source!=null && !source.isExpired())entity.setLocation(source.getLocation().x,source.getLocation().y);
    }
    @Override public float getRenderRange(){
        return source==null || mask==null?0:mask.extent(source)+100f;
    }
    @Override public void render(CampaignEngineLayers layer,ViewportAPI view){
        if(layer!=CampaignEngineLayers.TERRAIN_3 && layer!=CampaignEngineLayers.TERRAIN_4)return;
        boolean matched=captured;
        captured=false;
        if(source==null || source.isExpired() || source.getRadius()<=0 || view.getAlphaMult()<=0)return;
        try{
            if(layer==CampaignEngineLayers.TERRAIN_3){
                captured=RingColorPass.capture();
            }else if(matched){
                RingColorPass.draw(source.getLocation().x,source.getLocation().y,source.getRadius(),
                                   mask,palette,mask.extent(source),Math.min(1f,view.getAlphaMult()));
            }
        }catch(RuntimeException | LinkageError unavailable){
            source=null;
            try{RingColorPass.disable(unavailable);}catch(LinkageError ignored){}
        }
    }
}
