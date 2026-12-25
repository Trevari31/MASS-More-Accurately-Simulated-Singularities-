package trevari31mass;

import java.util.Map;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;

/** Starsector owns the tunnel and all rim effects. Draw only the aperture. */
public final class PortalLayer extends BaseCustomEntityPlugin {
    transient Map<JumpPointAPI,PortalImages.Shown> visible;
    private transient boolean captured;
    static boolean failed;
    @Override public float getRenderRange(){return 30000f;}
    private boolean canDraw(JumpPointAPI point,PortalImages.Shown shown,ViewportAPI view){
        if(point.isExpired() || shown.body.isExpired() || point.getLocation()==null)return false;
        SectorEntityToken actual=point.getDestinationVisualEntity();
        if(actual!=null && actual!=shown.body)return false;
        if(point.isDiscoverable() && !point.isVisibleToPlayerFleet())return false;
        return view.isNearViewport(point.getLocation(),Math.max(250f,4*Math.max(shown.yellowRadius,point.getRadius())));
    }

    // Also run on a skipped render pass, next campaign tick, save and detach.
    void resetFrame(){
        captured=false;
        if(visible!=null)for(Map.Entry<JumpPointAPI,PortalImages.Shown> entry:visible.entrySet())
            entry.getValue().restoreRadius(entry.getKey());
    }
    private void prepare(ViewportAPI view){
        boolean sky=false;
        for(Map.Entry<JumpPointAPI,PortalImages.Shown> item:visible.entrySet()){
            JumpPointAPI point=item.getKey();
            PortalImages.Shown shown=item.getValue();
            if(!canDraw(point,shown,view))continue;
            shown.prepareRadius(point);
            sky|=shown.diskless();
        }
        // This is a read-only sky capture. No backing plate or replacement rim.
        if(sky && PortalPass.begin(1f,false,true)){
            try{captured=true;}finally{PortalPass.end();}
        }
    }
    @Override public void render(CampaignEngineLayers layer,ViewportAPI view){
        if(layer!=CampaignEngineLayers.TERRAIN_5 && layer!=CampaignEngineLayers.TERRAIN_6)return;
        boolean early=layer==CampaignEngineLayers.TERRAIN_5;
        boolean matched=captured;
        try{
            // Record the radius the engine used, then restore before any GL work
            // or early return, including a paused view or a faded transition.
            try{
                if(!early && visible!=null)for(Map.Entry<JumpPointAPI,PortalImages.Shown> item:visible.entrySet())
                    item.getValue().observeRadius(item.getKey());
            }finally{resetFrame();}
            if(visible==null || view.getAlphaMult()<=0 || failed)return;
            if(early){prepare(view);return;}
            boolean bound=false;
            try{
                for(Map.Entry<JumpPointAPI,PortalImages.Shown> item:visible.entrySet()){
                    JumpPointAPI point=item.getKey();
                    PortalImages.Shown shown=item.getValue();
                    if(!canDraw(point,shown,view))continue;
                    if(!bound){
                        if(!PortalPass.begin(Math.min(1f,view.getAlphaMult()),matched,false))return;
                        bound=true;
                        for(Map.Entry<JumpPointAPI,PortalImages.Shown> entry:visible.entrySet()){
                            PortalImages.Shown p=entry.getValue();
                            JumpPointAPI jp=entry.getKey();
                            if(p.edgeWorld<=0 && canDraw(jp,p,view))
                                PortalPass.calibrate(jp.getLocation().x,jp.getLocation().y,p,view);
                        }
                    }
                    PortalPass.paint(point,shown,view);
                }
            }finally{if(bound)PortalPass.end();}
        }catch(RuntimeException | LinkageError ex){
            resetFrame();
            failed=true;
            Appearance.log("Foreground unavailable. Using legacy preview. "+ex);
        }
    }
}
