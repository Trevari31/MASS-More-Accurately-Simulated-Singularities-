package trevari31mass;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;
import java.awt.Color;
import java.util.*;

/** Temporary lighting for the planet actually displayed inside a hyperspace wormhole. */
final class JumpLight {
    private static final Color CORONA=new Color(255,157,63,255);
    private static final Color RIM=new Color(255,203,117,255);
    private final PortalImages images=new PortalImages();
    private static final float RANGE=12000f;
    private final Map<PlanetAPI,Saved> active=new IdentityHashMap<PlanetAPI,Saved>();
    private double nextScan;
    private boolean warned;
    private static final class Saved {
        final Color corona,rim;
        Saved(PlanetSpecAPI spec){
            corona=spec.getCoronaColor();
            rim=spec.getAtmosphereColor();
        }
    }
    private void warn(Throwable error){
        if(!warned)System.out.println("M.A.S.S. 1.0.0 - optional jump lighting unavailable. "+error);
        warned=true;
    }
    static PlanetAPI displayedBody(JumpPointAPI point){
        // The displayed entity takes priority over the primary star in multi-star systems.
        SectorEntityToken shown=point.getDestinationVisualEntity();
        if(shown==null)shown=point.getRelatedPlanet();
        if(shown==null && point.isStarAnchor()){
            StarSystemAPI system=point.getDestinationStarSystem();
            if(system!=null)shown=system.getStar();
        }
        if(!(shown instanceof PlanetAPI) || shown.isExpired())return null;
        return (PlanetAPI)shown;
    }
    private void restore(PlanetAPI p,Saved saved){
        try{
            PlanetSpecAPI spec=p.getSpec();
            if(spec==null)return;
            boolean changed=false;
            // Respect a later change by another mod, independently for each field.
            if((CORONA).equals(spec.getCoronaColor())){
                spec.setCoronaColor(saved.corona);
                changed=true;
            }
            if((RIM).equals(spec.getAtmosphereColor())){
                spec.setAtmosphereColor(saved.rim);
                changed=true;
            }
            if(changed)p.applySpecChanges();
        }catch(RuntimeException | LinkageError ex){warn(ex);}
    }
    private void preview(PlanetAPI p,boolean portrait){
        Saved before=active.get(p);
        if(before!=null){
            if(!portrait)return;
            restore(p,before);active.remove(p);
        }
        if(portrait)return; // The new layer needs no planet edits.
        PlanetSpecAPI spec=p.getSpec();
        if(spec==null)return;
        Saved original=new Saved(spec);
        if(original.corona==null || original.rim==null)return;
        active.put(p,original);
        try{
            // Legacy preview only when the optional renderer is unavailable.
            spec.setCoronaColor(CORONA);
            spec.setAtmosphereColor(RIM);
            p.applySpecChanges();
        }catch(RuntimeException | LinkageError ex){
            restore(p,original);
            active.remove(p);
            warn(ex);
        }
    }
    void clear(){
        images.clear();
        for(Map.Entry<PlanetAPI,Saved> e:active.entrySet())restore(e.getKey(),e.getValue());
        active.clear();
        nextScan=0;
    }
    void update(LocationAPI here,double time){
        images.tick(time);
        if(time<nextScan)return;
        nextScan=time+0.75;
        try{
            if(!Options.on("JumpLight",true)){
                clear();
                return;
            }
            SectorEntityToken player=Global.getSector().getPlayerFleet();
            List<?> points=here.getJumpPoints();
            if(points==null || points.isEmpty())points=here.getEntities(JumpPointAPI.class);
            boolean useImages=Options.on("PortalImages",true);
            if(useImages)images.sampleYellowStars(points);
            Map<PlanetAPI,Boolean> nearby=new IdentityHashMap<PlanetAPI,Boolean>();
            if(points!=null)for(Object raw:points){
                if(!(raw instanceof JumpPointAPI))continue;
                try{
                    JumpPointAPI point=(JumpPointAPI)raw;
                    if(point.isExpired())continue;
                    if(player!=null && player.getLocation()!=null && point.getLocation()!=null){
                        float dx=player.getLocation().x-point.getLocation().x;
                        float dy=player.getLocation().y-point.getLocation().y;
                        if(dx*dx+dy*dy>RANGE*RANGE)continue;
                    }
                    PlanetAPI p=displayedBody(point);
                    if(p==null || !"black_hole".equals(p.getTypeId()) || !p.isBlackHole())continue;
                    boolean shown=useImages && images.show(here,point,p);
                    if(shown || !nearby.containsKey(p))nearby.put(p,shown);
                }catch(RuntimeException | LinkageError ex){warn(ex);}
            }
            for(Map.Entry<PlanetAPI,Boolean> pair:nearby.entrySet()){
                try{preview(pair.getKey(),pair.getValue());}
                catch(RuntimeException | LinkageError ex){warn(ex);}
            }
            Iterator<Map.Entry<PlanetAPI,Saved>> it=active.entrySet().iterator();
            while(it.hasNext()){
                Map.Entry<PlanetAPI,Saved> e=it.next();
                if(nearby.containsKey(e.getKey()))continue;
                restore(e.getKey(),e.getValue());
                it.remove();
            }
        }catch(RuntimeException | LinkageError ex){warn(ex);}
        finally{images.finish();}
    }
}
