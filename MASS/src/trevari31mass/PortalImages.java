package trevari31mass;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.graphics.SpriteAPI;
import java.util.*;

/** Owns a single noninteractive foreground renderer while in hyperspace.
 * The renderer restores any temporary draw radius before gameplay resumes. */
final class PortalImages {
    static final class Shown {
        final PlanetAPI body;
        final SpriteAPI sprite;
        final String key;
        final OrbitalFlow motion=new OrbitalFlow();
        final boolean flip=Options.on("ReverseFlow",false);
        final boolean lens=Options.on("PortalLens",true);
        boolean diskless(){return "lens".equals(key);}
        SectorEntityToken focus;
        boolean reverse;
        float edgeWorld;
        float yellowRadius;
        private float measuredRadius,previous,applied;
        private boolean pending,readOnly;

        // Size the original JUMP_POINTS draw. Never replace its destination,
        // tunnel visual, artwork or animation. Matching anchors need no writes.
        void prepareRadius(JumpPointAPI point){
            float own=point.getRadius();
            if(pending || readOnly || !Float.isFinite(own) || own<=0 ||
                    yellowRadius<=0 || yellowRadius==own)return;
            previous=own;
            applied=yellowRadius;
            pending=true;
            try{
                point.setRadius(yellowRadius);
                applied=point.getRadius();
                if(applied==previous){pending=false;readOnly=true;}
            }catch(RuntimeException | LinkageError ex){
                readOnly=true;
                restoreRadius(point);
                Appearance.log("Native window retained. "+ex);
            }
        }
        void restoreRadius(JumpPointAPI point){
            if(!pending)return;
            try{
                // If a second mod set a different value leave that value alone.
                if(point.getRadius()==applied)point.setRadius(previous);
                pending=false;
            }catch(RuntimeException | LinkageError ex){
                readOnly=true;
                Appearance.log("Retrying jump radius restoration. "+ex);
            }
        }
        void observeRadius(JumpPointAPI point){
            float current=point.getRadius();
            if(current!=measuredRadius){
                measuredRadius=current;
                retry=0;
                edgeWorld=0;
            }
        }
        int retry;
        void update(double now,double dt){
            if("disk".equals(key))motion.update(body,focus,now,dt,dt==0,reverse,flip,false);
        }
        Shown(PlanetAPI p, SpriteAPI img,String k){body=p;sprite=img;key=k;}
    }
    private CustomCampaignEntityAPI anchor;
    private PortalLayer layer;
    private final Map<JumpPointAPI,Shown> active=new IdentityHashMap<JumpPointAPI,Shown>();
    private final Set<JumpPointAPI> seen=Collections.newSetFromMap(new IdentityHashMap<JumpPointAPI,Boolean>());
    private final Map<LocationAPI,OuterDust> surveys=new IdentityHashMap<LocationAPI,OuterDust>();
    private double time;
    private float yellowRadius;
    private final ArrayList<Float> yellowRadii=new ArrayList<Float>();
    // Use a real yellow-star anchor from the campaign. The middle sample
    // resists unusual radii and stays independent of fleet position or zoom.
    void sampleYellowStars(List<?> points){
        yellowRadius=0;
        yellowRadii.clear();
        if(points==null || !Options.on("MatchYellowStar",true))return;
        for(Object raw:points){
            if(!(raw instanceof JumpPointAPI))continue;
            JumpPointAPI point=(JumpPointAPI)raw;
            try{
                if(point.isExpired() || !point.isStarAnchor())continue;
                PlanetAPI body=JumpLight.displayedBody(point);
                if(body==null || !"star_yellow".equals(body.getTypeId()))continue;
                float r=point.getRadius();
                if(r>0 && Float.isFinite(r))yellowRadii.add(r);
            }catch(RuntimeException | LinkageError unsupported){
                // A nonstandard jump must not disable other windows.
            }
        }
        if(yellowRadii.isEmpty())return;
        Collections.sort(yellowRadii);
        yellowRadius=yellowRadii.get((yellowRadii.size()-1)/2);
    }
    void tick(double now){
        if(layer!=null)layer.resetFrame();
        double dt=Math.max(0,now-time);time=now;
        for(Shown s:active.values())s.update(now,dt);
    }
    private boolean warned;
    private void warn(Throwable t){
        if(!warned)Appearance.log("Jump preview unavailable. "+t);
        warned=true;
    }
    private OuterDust survey(LocationAPI system, PlanetAPI destination){
        OuterDust cached=surveys.get(system);
        if(cached!=null)return cached;
        Map<PlanetAPI,CustomCampaignEntityAPI> holes=new IdentityHashMap<PlanetAPI,CustomCampaignEntityAPI>();
        for(PlanetAPI star:StellarGroups.bodies(system)){
            if(!star.isExpired() && "black_hole".equals(star.getTypeId()) && star.isBlackHole())
                holes.put(star,null);
        }
        holes.put(destination,null);
        // Only read the terrain and bands. There are no renderers in this
        // remote system and no call to applyFallback, finish or update lighting.
        OuterDust dust=new OuterDust();
        dust.collect(system,holes,new HashSet<CustomCampaignEntityAPI>());
        surveys.put(system,dust);
        return dust;
    }
    private boolean mount(LocationAPI here,JumpPointAPI point){
        if(layer!=null && !anchor.isExpired())return true;
        detach();
        anchor=here.addCustomEntity(null,null,"trevari31_mass_portals","neutral");
        if(anchor==null)return false;
        anchor.setActiveLayers(CampaignEngineLayers.TERRAIN_5,CampaignEngineLayers.TERRAIN_6);
        anchor.addTag("non_clickable");
        anchor.addTag("no_entity_tooltip");
        anchor.setFixedLocation(point.getLocation().x,point.getLocation().y);
        if(!(anchor.getCustomPlugin() instanceof PortalLayer)){detach();return false;}
        layer=(PortalLayer)anchor.getCustomPlugin();
        layer.visible=active;
        return true;
    }
    boolean show(LocationAPI here,JumpPointAPI jp,PlanetAPI body){
        try{
            if(!here.isHyperspace() || jp.getLocation()==null || PortalLayer.failed)return false;
            LocationAPI system=body.getContainingLocation();
            if(system==null)system=jp.getDestinationStarSystem();
            if(system==null || system.isHyperspace())return false;
            Appearance selection=new Appearance(body);
            OuterDust scan=survey(system,body);
            String key=selection.wouldBeDiskless(scan.area)?"lens":"disk";
            float own=jp.getRadius();
            Shown old=active.get(jp);
            if(old==null || old.body!=body || !key.equals(old.key)){
                SpriteAPI img="disk".equals(key)?Global.getSettings().getSprite("trevari31_mass",key):null;
                if(("disk".equals(key) && img==null) || !mount(here,jp))return false;
                old=new Shown(body,img,key);
                active.put(jp,old);
                if(selection.debug)Appearance.log("Portal foreground | "+body.getName()+" | "+key+
                    " | native radius "+own+" | yellow star radius "+yellowRadius+" | samples "+yellowRadii.size());
            }else if(!mount(here,jp))return false;
            old.yellowRadius=yellowRadius;
            old.focus=scan.area.groups.motionFocus(body);
            Boolean direction=scan.direction.get(body);
            old.reverse=direction==null || direction;
            old.update(time,0);
            seen.add(jp);
            return true;
        }catch(RuntimeException | LinkageError ex){warn(ex);return false;}
    }
    private void detach(){
        if(layer!=null){layer.resetFrame();layer.visible=null;}
        layer=null;
        if(anchor!=null){
            try{
                LocationAPI where=anchor.getContainingLocation();
                if(where!=null)where.removeEntity(anchor);
            }catch(RuntimeException | LinkageError ex){warn(ex);}
            anchor=null;
        }
    }
    void finish(){
        active.keySet().retainAll(seen);
        surveys.clear();seen.clear();
        if(active.isEmpty())detach();
        else if(anchor!=null)try{
            SectorEntityToken player=Global.getSector().getPlayerFleet();
            if(player!=null && player.getLocation()!=null)
                anchor.setLocation(player.getLocation().x,player.getLocation().y);
        }catch(RuntimeException | LinkageError ex){warn(ex);}
    }
    void clear(){
        detach();active.clear();seen.clear();surveys.clear();
    }
}
