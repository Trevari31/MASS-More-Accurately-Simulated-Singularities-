package trevari31mass;

import com.fs.starfarer.api.*;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.graphics.SpriteAPI;
import java.util.*;

/** Only the currently viewed system gets temporary, noninteractive disk visuals. */
public final class MassMod extends BaseModPlugin {
    private transient Watch watch;

    @Override public void onGameLoad(boolean newGame) {
        if (watch != null) watch.stop();
        Options.reload();
        watch = new Watch();
        Global.getSector().addTransientScript(watch);
    }
    @Override public void beforeGameSave() {
        if (watch != null) { watch.saving = true; watch.clear(); watch.icons.restore(); }
    }
    @Override public void afterGameSave() { if (watch != null) watch.saving = false; }
    @Override public void onGameSaveFailed() { afterGameSave(); }

    private static final class Watch implements EveryFrameScript {
        private LocationAPI active;
        private final MapIcons icons=new MapIcons();
        private final List<CustomCampaignEntityAPI> disks = new ArrayList<CustomCampaignEntityAPI>();
        private final OuterDust dust=new OuterDust();
        private final BlackHoleLight illumination=new BlackHoleLight();
        private final JumpLight jumpLight=new JumpLight();
        private final Map<PlanetAPI,CustomCampaignEntityAPI> holes=new IdentityHashMap<PlanetAPI,CustomCampaignEntityAPI>();
        private final Map<PlanetAPI,RingLight> filters=new IdentityHashMap<PlanetAPI,RingLight>();
        private final Map<PlanetAPI,RimLight> rims=new IdentityHashMap<PlanetAPI,RimLight>();
        private final Map<PlanetAPI,OrbitalFlow> flows=new IdentityHashMap<PlanetAPI,OrbitalFlow>();
        private LocationAPI clockLocation;
        private StellarLight palette;
        private boolean useFilter;
        private double nextCheck;
        private final Set<CustomCampaignEntityAPI> backwards=Collections.newSetFromMap(
              new IdentityHashMap<CustomCampaignEntityAPI,Boolean>());
        private boolean flip;
        private boolean saving, stopped;
        private double time;
        public boolean isDone() { return stopped; }
        public boolean runWhilePaused() { return true; }
        void stop() { stopped = true; clear(); icons.restore(); flows.clear();clockLocation=null; }
        void clear() {
            jumpLight.clear();
            for(CustomCampaignEntityAPI d:holes.values()){
                if(d.getCustomPlugin() instanceof AccretionDisk)((AccretionDisk)d.getCustomPlugin()).restore();
            }
            dust.restore();
            illumination.clear();
            holes.clear();
            filters.clear();
            rims.clear();
            backwards.clear();
            if (active != null) for (CustomCampaignEntityAPI d : disks) {
                if (d.getContainingLocation() == active) active.removeEntity(d);
            }
            disks.clear();
            active = null;
        }
        private void addLights(LocationAPI here,Map<PlanetAPI,CustomCampaignEntityAPI> holes) {
            if(!Options.on("Halo",true))return;
            SpriteAPI halo=Global.getSettings().getSprite("trevari31_mass","halo");
            if(halo==null)return;
            for(Map.Entry<PlanetAPI,CustomCampaignEntityAPI> entry:holes.entrySet()){
                PlanetAPI p=entry.getKey();
                CustomCampaignEntityAPI light=here.addCustomEntity(null,null,"trevari31_mass_halo","neutral");
                if(light==null)continue;
                disks.add(light);
                light.setFixedLocation(p.getLocation().x,p.getLocation().y);
                light.setActiveLayers(CampaignEngineLayers.TERRAIN_5);
                light.addTag("non_clickable");
                light.addTag("no_entity_tooltip");
                if(light.getCustomPlugin() instanceof RimLight){
                    RimLight rim=(RimLight)light.getCustomPlugin();
                    rims.put(p,rim);
                    rim.source=(AccretionDisk)entry.getValue().getCustomPlugin();
                    rim.follow(p,halo,time);
                }
            }
        }
        private void mount(LocationAPI here) {
            active = here;
            if (here == null || here.isHyperspace()) return;
            for (PlanetAPI p : StellarGroups.bodies(here)) {
                if (!"black_hole".equals(p.getTypeId()) || !p.isBlackHole() || p.isExpired()) continue;
                CustomCampaignEntityAPI d = here.addCustomEntity(null, null, "trevari31_mass_disk", "neutral");
                disks.add(d);
                d.setFixedLocation(p.getLocation().x, p.getLocation().y);
                d.setActiveLayers(CampaignEngineLayers.TERRAIN_2,CampaignEngineLayers.TERRAIN_4);
                d.addTag("non_clickable");
                d.addTag("no_entity_tooltip");
                if (d.getCustomPlugin() instanceof AccretionDisk) {
                    ((AccretionDisk)d.getCustomPlugin()).ringLights=filters.values();
                    ((AccretionDisk)d.getCustomPlugin()).follow(p, time);
                    holes.put(p,d);
                    if(!flows.containsKey(p))flows.put(p,new OrbitalFlow());
                }
            }
            if (holes.isEmpty()) return;
            // The original disk is already running. A missing band or optional
            // setting cannot prevent that renderer from mounting or ticking.
            palette=new StellarLight();
            useFilter=true;
            try {useFilter=Options.on("RingFilter",true);}
            catch(RuntimeException | LinkageError ignored){}
            refreshRings(here);
            flip=false;
            try {
                flip=Options.on("ReverseFlow",false);
            } catch(RuntimeException | LinkageError unavailable) { /* use the default direction */ }
            try{ addLights(here,holes); }
            catch(RuntimeException | LinkageError unavailable){
                System.out.println("M.A.S.S. 1.0.0 - disk active, glow unavailable. "+unavailable);
            }
        }
        private void refreshRings(LocationAPI here){
            nextCheck=time+1.5;
            try{
                dust.collect(here,holes,backwards);
                for(CustomCampaignEntityAPI d:holes.values()){
                    if(d.getCustomPlugin() instanceof AccretionDisk)((AccretionDisk)d.getCustomPlugin()).select(dust.area);
                }
                if(!Options.on("AmberLighting",true)){
                    illumination.clear();
                    dust.area.finish(holes);
                    // Honor the independent overlap option without applying amber tint.
                    dust.applyFallback(false,palette);
                    return;
                }
                illumination.update(here,holes);
                dust.area.finish(holes);
                if(RingColorPass.failed())useFilter=false;
                dust.applyFallback(!useFilter,palette);
                if(!useFilter){
                    for(RingLight light:filters.values())light.attach(null,null,null);
                    return;
                }
                for(Map.Entry<PlanetAPI,RingLight> e:filters.entrySet()){
                    if(!dust.area.zones.containsKey(e.getKey()))e.getValue().attach(null,null,null);
                }
                for(Map.Entry<PlanetAPI,RingZones.Bounds> e:dust.area.zones.entrySet()){
                    PlanetAPI p=e.getKey();
                    RingZones.Bounds zone=e.getValue();
                    RingLight plugin=filters.get(p);
                    if(plugin==null){
                        CustomCampaignEntityAPI light=here.addCustomEntity(null,null,"trevari31_mass_rings","neutral");
                        if(light==null){useFilter=false;return;}
                        disks.add(light);
                        light.setFixedLocation(p.getLocation().x,p.getLocation().y);
                        light.setActiveLayers(CampaignEngineLayers.TERRAIN_3,CampaignEngineLayers.TERRAIN_4);
                        light.addTag("non_clickable");
                        light.addTag("no_entity_tooltip");
                        if(!(light.getCustomPlugin() instanceof RingLight)){useFilter=false;return;}
                        plugin=(RingLight)light.getCustomPlugin();
                        filters.put(p,plugin);
                    }
                    plugin.attach(p,zone,palette);
                }
            }catch(RuntimeException | LinkageError ex){
                useFilter=false;
                System.out.println("M.A.S.S. 1.0.0 - retaining disk with partial ring data. "+ex);
            }
        }
        public void advance(float amount) {
            if (saving || stopped) return;
            // Never create or detach campaign entities inside the settings UI callback.
            if(Options.pending()){
                clear();
                icons.restore();
                Options.reload();
            }
            icons.apply();
            SectorAPI s = Global.getSector();
            boolean paused=s.isPaused();
            double step=paused?0:Math.max(0f,amount);
            time+=step;
            LocationAPI here = s.getCurrentLocation();
            // A save remounts the renderers. Retain phase in this system only.
            if(here!=clockLocation){flows.clear();clockLocation=here;}
            if (here != active) {
                clear();
                mount(here);
            }
            if(here!=null && here.isHyperspace()){
                jumpLight.update(here,time);
                return;
            }
            if(!holes.isEmpty() && time>=nextCheck)refreshRings(here);
            for(Map.Entry<PlanetAPI,CustomCampaignEntityAPI> e:holes.entrySet()){
                PlanetAPI p=e.getKey();
                AccretionDisk disk=(AccretionDisk)e.getValue().getCustomPlugin();
                OrbitalFlow flow=flows.get(p);
                flow.update(p,dust.area.groups.motionFocus(p),time,step,paused,
                            backwards.contains(e.getValue()),flip,disk.debug());
                disk.tick(flow.diskSeconds());
                RimLight rim=rims.get(p);
                if(rim!=null)rim.tick(flow.seconds);
            }
            for(RingLight light:filters.values())light.follow();
        }
    }
}
