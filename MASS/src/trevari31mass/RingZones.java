package trevari31mass;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.impl.campaign.terrain.BaseRingTerrain;
import com.fs.starfarer.api.impl.campaign.terrain.RingSystemTerrainPlugin;
import java.util.*;

/** Match ring terrain and individual bands to an actual black hole in the current location. */
final class RingZones {
    // Radii here are in the emitting hole's units, measured about each band's
    // own center. Keep detached bands separate so the space between stays clear.
    static final class Span {
        final SectorEntityToken center;
        float inner,outer;
        boolean dust;
        Span(SectorEntityToken center,float inner,float outer){
            this.center=center;this.inner=inner;this.outer=outer;
        }
    }
    static final class Bounds {
        final List<Span> spans=new ArrayList<Span>();
        final List<Span> excluded=new ArrayList<Span>();
        float extent(PlanetAPI source){
            float reach=0;
            for(Span band:spans){
                float d=offset(source,band.center);
                if(Float.isFinite(d))reach=Math.max(reach,d+band.outer*source.getRadius());
            }
            return reach;
        }
        void add(SectorEntityToken center,float lo,float hi,boolean isDust){
            for(int i=spans.size()-1;i>=0;i--){
                Span a=spans.get(i);
                if(a.dust!=isDust || a.center!=center || a.outer<lo || hi<a.inner)continue;
                lo=Math.min(lo,a.inner); hi=Math.max(hi,a.outer);spans.remove(i);
            }
            Span next=new Span(center,lo,hi);
            next.dust=isDust;
            // Later batches read the same unmodified frame. Dust takes precedence.
            if(isDust)spans.add(next);else spans.add(0,next);
        }
    }
    final Map<PlanetAPI,Bounds> zones=new IdentityHashMap<PlanetAPI,Bounds>();
    private final Map<PlanetAPI,Bounds> terrainZones=new IdentityHashMap<PlanetAPI,Bounds>();
    final StellarGroups groups=new StellarGroups();
    final Map<PlanetAPI,Float> sharedEdges=new IdentityHashMap<PlanetAPI,Float>();
    private final Map<PlanetAPI,Float> terrainEdges=new IdentityHashMap<PlanetAPI,Float>();
    Float sharedGap(PlanetAPI p){
        Float d=sharedEdges.get(p);
        return d!=null?d:terrainEdges.get(p);
    }
    static float offset(PlanetAPI p,SectorEntityToken anchor){
        if(anchor==p)return 0;
        if(anchor==null)return Float.NaN;
        if(p.getLocation()!=null && anchor.getLocation()!=null){
            float dist=(float)Math.hypot((double)p.getLocation().x-anchor.getLocation().x,
                                         (double)p.getLocation().y-anchor.getLocation().y);
            if(dist>0 && Float.isFinite(dist))return dist;
        }
        try{
            float radius=p.getCircularOrbitRadius();
            if(radius>0 && Float.isFinite(radius))return radius;
        }catch(RuntimeException | LinkageError ignored){}
        return Float.NaN;
    }
    // Shortest distance to the annulus, including orbits outside the band.
    private void gap(Map<PlanetAPI,Float> dst,PlanetAPI p,float lo,float hi){
        float r=offset(p,groups.centerOf(p));
        if(!Float.isFinite(r) || !Float.isFinite(hi) || hi<=0 || lo>hi)return;
        float d=Math.max(0f,Math.max(lo-r,r-hi));
        // A circular orbit calculated from float coordinates can straddle
        // the exact cutoff by a few ulps.
        nearest(dst,p,Math.round(d*100f)/100f);
    }
    final Map<PlanetAPI,Integer> counted=new IdentityHashMap<PlanetAPI,Integer>();
    // Distances below are measured in local black-hole radii. The screen
    // filter's expanded bounds intentionally have no role in mode selection.
    final Map<PlanetAPI,Float> dustEdges=new IdentityHashMap<PlanetAPI,Float>();
    final Map<PlanetAPI,Float> spiralEdges=new IdentityHashMap<PlanetAPI,Float>();
    final Set<PlanetAPI> accretion=Collections.newSetFromMap(new IdentityHashMap<PlanetAPI,Boolean>());
    final Set<PlanetAPI> centralSpirals=Collections.newSetFromMap(new IdentityHashMap<PlanetAPI,Boolean>());
    private static void nearest(Map<PlanetAPI,Float> map,PlanetAPI p,float distance){
        if(!(p.getRadius()>0f) || !Float.isFinite(p.getRadius()))return;
        float edge=distance/p.getRadius();
        if(!Float.isFinite(edge) || edge<0)return;
        Float old=map.get(p);
        if(old==null || edge<old)map.put(p,edge);
    }
    void measure(PlanetAPI p,RingBandAPI band,String key,float center,boolean shared){
        if(!"rings_dust0".equals(key) && !"rings_ice0".equals(key))return;
        float width=band.getBandWidthInEngine();
        if(!Float.isFinite(width) || width<=0 || (!shared && center+width*.5f<=p.getRadius()))return;
        Integer n=counted.get(p);
        counted.put(p,n==null?1:n+1);
        float edge=Math.max(0f,center-width*.5f);
        if(shared){
            // A zero spiral floor refers to the pair's center, not the hole.
            // Measure the strip itself, clipped by any stricter inner floor.
            try{
                if(band.isSpiral()){
                    float min=band.getMinSpiralRadius();
                    if(Float.isFinite(min) && min>edge)edge=min;
                }
            }catch(RuntimeException | LinkageError ignored){}
            gap(sharedEdges,p,edge,center+width*.5f);
            return;
        }
        // A spiral's configured minimum describes its permitted inward reach.
        // The nominal strip alone describes an ordinary circular band.
        try{
            if(band.isSpiral()){
                float floor=band.getMinSpiralRadius();
                if(Float.isFinite(floor) && floor>=0){
                    nearest(spiralEdges,p,floor);
                    return;
                }
            }
        }catch(RuntimeException | LinkageError ignored){}
        nearest(dustEdges,p,edge);
    }
    void clear(){
        zones.clear(); terrainZones.clear(); groups.clear(); sharedEdges.clear(); terrainEdges.clear(); counted.clear(); dustEdges.clear(); spiralEdges.clear();
        accretion.clear(); centralSpirals.clear();
    }
    static PlanetAPI owner(SectorEntityToken focus,Map<PlanetAPI,CustomCampaignEntityAPI> holes){
        if(focus==null)return null;
        if(focus instanceof PlanetAPI)return holes.containsKey(focus)?(PlanetAPI)focus:null;
        // A central anchor is valid only if coincident. Never follow a planet's
        // orbit up to the star when deciding who owns that planet's rings.
        if(focus.getLocation()==null)return null;
        PlanetAPI result=null;
        for(PlanetAPI p:holes.keySet()){
            if(p.getLocation()==null)continue;
            double distance=Math.hypot(p.getLocation().x-focus.getLocation().x,
                                       p.getLocation().y-focus.getLocation().y);
            if(!Double.isFinite(distance) || distance>Math.max(1f,p.getRadius()*.02f))continue;
            if(result!=null)return null;
            result=p;
        }
        return result;
    }
    List<PlanetAPI> targets(SectorEntityToken focus,Map<PlanetAPI,CustomCampaignEntityAPI> holes){
        List<PlanetAPI> group=groups.holesAt(focus);
        if(group!=null)return group;
        PlanetAPI p=owner(focus,holes);
        if(p==null)return Collections.emptyList();
        return Collections.singletonList(p);
    }
    void include(SectorEntityToken center,PlanetAPI p,float mid,float width,boolean terrain,float spiralMin){
        include(center,p,mid,width,terrain,spiralMin,Float.isFinite(spiralMin));
    }
    void include(SectorEntityToken center,PlanetAPI p,float mid,float width,boolean terrain,float spiralMin,boolean dust){
        if(center==null || p==null || !(p.getRadius()>0) || !Float.isFinite(p.getRadius()) ||
           !Float.isFinite(mid) || !Float.isFinite(width) || mid<=0 || width<=0)return;
        float r=p.getRadius(),lo=Math.max(0,mid-.5f*width),hi=mid+.5f*width;
        if(Float.isFinite(spiralMin) && spiralMin>=0){
            // Cover the rendered spiral, including distant strands. Only
            // measure() decides whether a shared orbit can supply a disk.
            lo=spiralMin;
        }
        if(terrain && center==p && lo==0)hi+=256;
        float d=offset(p,center);
        if(!Float.isFinite(d) || !Float.isFinite(hi) || hi<lo || hi+d<=r*2.7f)return;
        Map<PlanetAPI,Bounds> dst=terrain?terrainZones:zones;
        Bounds b=dst.get(p);
        if(b==null){b=new Bounds();dst.put(p,b);}
        b.add(center,Math.max(0f,lo/r-.12f),hi/r+.12f,dust);
    }
    void finish(Map<PlanetAPI,CustomCampaignEntityAPI> holes){
        for(Map.Entry<PlanetAPI,Bounds> item:terrainZones.entrySet()){
            PlanetAPI p=item.getKey();
            for(Span s:item.getValue().spans){
                if(s.center==p ? (dustEdges.containsKey(p)||spiralEdges.containsKey(p))
                               : sharedEdges.containsKey(p))continue;
                Bounds b=zones.get(p);
                if(b==null){b=new Bounds();zones.put(p,b);}
                b.add(s.center,s.inner,s.outer,s.dust);
            }
        }
        List<Span> dark=new ArrayList<Span>();
        for(Iterator<PlanetAPI> i=zones.keySet().iterator();i.hasNext();){
            PlanetAPI p=i.next();
            CustomCampaignEntityAPI d=holes.get(p);
            if(d==null || !(d.getCustomPlugin() instanceof AccretionDisk) ||
               ((AccretionDisk)d.getCustomPlugin()).diskless()){
                // A ring around the entire pair can reflect its lit member.
                // Protect any local band belonging only to the dark hole.
                for(Span s:zones.get(p).spans)if(s.center==p)
                    dark.add(new Span(p,s.inner*p.getRadius(),s.outer*p.getRadius()));
                i.remove();
            }
        }
        for(Map.Entry<PlanetAPI,Bounds> entry:zones.entrySet()){
            PlanetAPI lit=entry.getKey();
            Bounds dst=entry.getValue();
            float r=lit.getRadius(),extent=dst.extent(lit);
            for(Span s:dark){
                float distance=offset(lit,s.center);
                if(distance-s.outer>extent || s.inner-distance>extent)continue;
                dst.excluded.add(new Span(s.center,s.inner/r,s.outer/r));
            }
        }
    }
    void scan(LocationAPI place,Map<PlanetAPI,CustomCampaignEntityAPI> holes,Set<Object> entities){
        clear();
        try{groups.find(place,holes);}catch(RuntimeException | LinkageError ignored){groups.clear();}
        Set<Object> terrain=Collections.newSetFromMap(new IdentityHashMap<Object,Boolean>());
        Set<Object> tagged=Collections.newSetFromMap(new IdentityHashMap<Object,Boolean>());
        try{
            List<?> copy=place.getTerrainCopy();
            if(copy!=null)terrain.addAll(copy);
        }catch(RuntimeException | LinkageError ignored){}
        try{
            List<?> tags=place.getEntitiesWithTag("accretion_disk");
            if(tags!=null){terrain.addAll(tags);tagged.addAll(tags);}
        }catch(RuntimeException | LinkageError ignored){}
        // Some locations expose the terrain only in the general entity list.
        for(Object candidate:entities)if(candidate instanceof CampaignTerrainAPI)terrain.add(candidate);
        for(Object raw:terrain){
            if(!(raw instanceof SectorEntityToken))continue;
            SectorEntityToken t=(SectorEntityToken)raw;
            try{
                if(t.isExpired())continue;
                boolean ring=tagged.contains(t);
                if(!ring){
                    try{if(t.hasTag("accretion_disk")){tagged.add(t);ring=true;}}
                    catch(RuntimeException | LinkageError ignored){}
                }
                SectorEntityToken focus=null;
                try{focus=t.getOrbitFocus();}catch(RuntimeException | LinkageError ignored){}
                float mid=0,width=0;
                boolean systemRing=false;
                if(t instanceof CampaignTerrainAPI){
                    CampaignTerrainAPI a=(CampaignTerrainAPI)t;
                    try{
                        String id=a.getType();
                        ring|="ring".equals(id) || "ring_system".equals(id);
                    }catch(RuntimeException | LinkageError ignored){}
                    // A tag remains usable when a custom terrain plugin does
                    // not expose the stock RingParams structure.
                    try{
                        CampaignTerrainPlugin plugin=a.getPlugin();
                        systemRing=plugin instanceof RingSystemTerrainPlugin;
                        ring|=systemRing;
                        if(ring && plugin instanceof BaseRingTerrain){
                            BaseRingTerrain.RingParams params=((BaseRingTerrain)plugin).getRingParams();
                            if(params!=null){
                                if(params.relatedEntity!=null)focus=params.relatedEntity;
                                mid=params.middleRadius;width=params.bandWidthInEngine;
                            }
                        }
                    }catch(RuntimeException | LinkageError ignored){}
                }
                if(!ring)continue;
                SectorEntityToken ref=focus==null?t:focus;
                boolean shared=groups.holesAt(ref)!=null;
                boolean reaches=systemRing && Float.isFinite(mid) && Float.isFinite(width)
                        && mid>0 && width>0 && mid-width*.5f<=10f;
                for(PlanetAPI p:targets(ref,holes)){
                    boolean explicitlyTagged=tagged.contains(t);
                    if(shared){
                        if(!(explicitlyTagged || systemRing) || !Float.isFinite(mid) ||
                           !Float.isFinite(width) || mid<=0 || width<=0)continue;
                        float lo=Math.max(0,mid-width*.5f),hi=mid+width*.5f;
                        if(lo<=10 && (explicitlyTagged || reaches)){
                            // Stock aggregate terrain spans 0..D. The twelve
                            // 256-wide visible strips step inward by 0.35 widths.
                            lo=Math.max(0,hi-11f*256f*.35f);
                            hi+=256;
                        }
                        gap(terrainEdges,p,lo,hi);
                        include(ref,p,(lo+hi)*.5f,hi-lo,true,Float.NaN,explicitlyTagged || reaches);
                        continue;
                    }
                    if(explicitlyTagged)accretion.add(p);
                    if(reaches && mid+width*.5f>p.getRadius())centralSpirals.add(p);
                    float reach=explicitlyTagged || reaches?0f:Float.NaN;
                    if(mid>0 && width>0)include(p,p,mid,width,true,reach);
                    else if(explicitlyTagged && t.getRadius()>0)
                        include(p,p,t.getRadius()*.5f,t.getRadius(),true,reach);
                }
            }catch(RuntimeException | LinkageError ignored){}
        }
    }
}
