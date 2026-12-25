package trevari31mass;

import java.awt.Color;
import java.util.*;
import com.fs.starfarer.api.campaign.*;

/** Identify native bands. The primary lighting pass keeps their original sprites,
 * artwork and orbits. Only overlapping secondary strips get an alpha adjustment. */
final class OuterDust {
    final Map<PlanetAPI,Boolean> direction=new IdentityHashMap<PlanetAPI,Boolean>();
    final RingZones area=new RingZones();
    private final Map<RingBandAPI,PlanetAPI> candidates=new IdentityHashMap<RingBandAPI,PlanetAPI>();
    private static final class Change {
        final Color original;
        Color applied;
        Change(Color old){original=old;}
    }
    private final Map<RingBandAPI,Change> changes=new IdentityHashMap<RingBandAPI,Change>();
    private boolean warned;
    private void report(Throwable ex){
        if(!warned)Appearance.log("Optional ring data unavailable. "+ex);
        warned=true;
    }
    private static String standard(String raw){
        if(raw==null)return null;
        String k=raw.replace('\\','/').toLowerCase(Locale.ROOT);
        k=k.substring(k.lastIndexOf('/')+1);
        if(k.endsWith(".png"))k=k.substring(0,k.length()-4);
        if(k.startsWith("misc:"))k=k.substring(5);
        if(k.equals("rings_dust0")||k.equals("rings_ice0")||k.equals("rings_special0")
                ||k.equals("rings_asteroids0")||k.equals("rings_asteroid0"))return k;
        return null;
    }
    private String sheet(RingBandAPI b){
        try {
            String key=standard(b.getSpriteKey());
            if(key!=null)return key;
        } catch(RuntimeException | LinkageError ex){report(ex);}
        return standard(b.getKey());
    }
    void collect(LocationAPI place,Map<PlanetAPI,CustomCampaignEntityAPI> holes,
                 Set<CustomCampaignEntityAPI> backwards){
        backwards.clear();candidates.clear();direction.clear();
        Set<Object> found=Collections.newSetFromMap(new IdentityHashMap<Object,Boolean>());
        try{
            List<?> bands=place.getEntities(RingBandAPI.class);
            if(bands!=null)found.addAll(bands);
        }catch(RuntimeException | LinkageError ex){report(ex);}
        try{
            List<?> all=place.getAllEntities();
            if(all!=null)found.addAll(all);
        }catch(RuntimeException | LinkageError ex){report(ex);}
        area.scan(place,holes,found);
        Map<PlanetAPI,Float> first=new IdentityHashMap<PlanetAPI,Float>();
        for(Object obj:found){
            if(!(obj instanceof RingBandAPI))continue;
            RingBandAPI band=(RingBandAPI)obj;
            try{
                SectorEntityToken ref=null;
                try{ref=band.getFocus();}catch(RuntimeException | LinkageError ignored){}
                if(ref==null)ref=band.getOrbitFocus();
                List<PlanetAPI> targets=area.targets(ref,holes);
                if(targets.isEmpty() || band.isExpired())continue;
                boolean shared=area.groups.holesAt(ref)!=null;
                String key=sheet(band);
                boolean dust="rings_dust0".equals(key) || "rings_ice0".equals(key);
                if(shared && key==null)continue;
                Color old=band.getColor();
                if(old==null || old.getAlpha()==0)continue;
                boolean violet=old.getRed()>old.getGreen()+3 && old.getBlue()>old.getGreen()+3;
                if(key==null && !changes.containsKey(band) && !(violet && band.isSpiral()))continue;
                float mid=band.getMiddleRadius(),width=band.getBandWidthInEngine();
                if(!Float.isFinite(mid) || mid<=0 || !Float.isFinite(width) || width<=0)continue;
                float reach=Float.NaN;
                if(dust)try{
                    if(band.isSpiral())reach=band.getMinSpiralRadius();
                }catch(RuntimeException | LinkageError ignored){}
                for(PlanetAPI p:targets){
                    float r=p.getRadius();
                    if(!(r>0) || !Float.isFinite(r))continue;
                    area.measure(p,band,key,mid,shared);
                    if(!shared && mid+.5f*width<=2.7f*r)continue;
                    area.include(shared?ref:p,p,mid,width,false,reach,dust);
                    // Shared asteroid/special bands can receive light but
                    // never determine accretion or the direction of rotation.
                    if(shared && !dust)continue;
                    if(!shared)candidates.put(band,p);
                    try{
                        CustomCampaignEntityAPI target=holes.get(p);
                        float days=band.getOrbitDays();
                        if(!Float.isFinite(days) || days==0 || (first.containsKey(p)&&first.get(p)<=mid))continue;
                        first.put(p,mid);
                        direction.put(p,days<0);
                        if(target==null)continue;
                        if(days<0)backwards.add(target);else backwards.remove(target);
                    }catch(RuntimeException | LinkageError ex){report(ex);}
                }
            }catch(RuntimeException | LinkageError ex){report(ex);}
        }
    }
    private static SectorEntityToken center(RingBandAPI b){
        SectorEntityToken p=b.getFocus();
        return p!=null?p:b.getOrbitFocus();
    }
    // Match the two stock generation patterns. Do not touch the twelve
    // intentional spiral strips, actual asteroid entities, or other planets.
    private float opacity(RingBandAPI b,PlanetAPI owner){
        if(b.isSpiral() || !"misc".equals(b.getSpriteCategory()))return 1f;
        String key=sheet(b);
        if(key==null)return 1f;
        float days=b.getOrbitDays(),width=b.getBandWidthInEngine();
        if(Math.abs(width-256f)>.1f || !Float.isFinite(days) || days==0)return 1f;
        boolean rock=key.startsWith("rings_asteroid");
        float result=1f;
        for(Map.Entry<RingBandAPI,PlanetAPI> e:candidates.entrySet()){
            RingBandAPI other=e.getKey();
            if(other==b || e.getValue()!=owner || other.isSpiral() ||
               !"misc".equals(other.getSpriteCategory()) || center(b)!=center(other) ||
               Math.abs(width-other.getBandWidthInEngine())>.1f)continue;
            String type=sheet(other);
            if(type==null || rock!=type.startsWith("rings_asteroid"))continue;
            float ratio=days/other.getOrbitDays();
            if(!Float.isFinite(ratio) || ratio<=1f)continue;
            float gap=other.getMiddleRadius()-b.getMiddleRadius();
            if(Math.abs(gap)<.5f && Math.abs(ratio-7f/6f)<.005f)return .16f;
            // On native asteroid sheets the slower, inner strip is offset.
            if(rock && gap>0 && gap<width*.7f && Math.abs(ratio-1.05f)<.003f)
                result=Math.min(result,.48f);
        }
        return result;
    }
    private Color fallback(StellarLight light,Color original,RingBandAPI b,PlanetAPI p){
        boolean close=b.getMiddleRadius()+b.getBandWidthInEngine()*.5f<StellarLight.END*p.getRadius();
        Color value=light.fallback(original,close?b.getMiddleRadius()/p.getRadius():StellarLight.END);
        String type=sheet(b);
        if(("rings_dust0".equals(type)||"rings_ice0".equals(type)) && value.getRed()-value.getBlue()<30){
            int peak=Math.max(value.getRed(),Math.max(value.getGreen(),value.getBlue()));
            value=new Color(peak,Math.round(.64f*peak),Math.round(.30f*peak),original.getAlpha());
        }
        return value;
    }
    void applyFallback(boolean use,StellarLight light){
        boolean soften=false;
        try{soften=Options.on("SoftenOverlap",false);}
        catch(RuntimeException | LinkageError ignored){}
        for(Iterator<Map.Entry<RingBandAPI,Change>> it=changes.entrySet().iterator();it.hasNext();){
            Map.Entry<RingBandAPI,Change> entry=it.next();
            if(area.zones.containsKey(candidates.get(entry.getKey())))continue;
            restore(entry.getKey(),entry.getValue());it.remove();
        }
        for(Map.Entry<RingBandAPI,PlanetAPI> entry:candidates.entrySet()){
            RingBandAPI b=entry.getKey();
            PlanetAPI p=entry.getValue();
            if(!area.zones.containsKey(p))continue;
            try{
                Color now=b.getColor();
                Change c=changes.get(b);
                if(c!=null && !now.equals(c.original) && !now.equals(c.applied))continue;
                Color original=c==null?now:c.original;
                float weight=soften?opacity(b,p):1f;
                Color value=use?fallback(light,original,b,p):original;
                if(weight<1f)value=new Color(value.getRed(),value.getGreen(),value.getBlue(),
                            Math.max(1,Math.round(original.getAlpha()*weight)));
                if(original.equals(value)){
                    if(c!=null){restore(b,c);changes.remove(b);}
                    continue;
                }
                if(c==null){
                    c=new Change(original);changes.put(b,c);
                    if(weight<1f && Options.on("Diagnostics",false))
                        Appearance.log("Overlapping "+sheet(b)+" at "+b.getMiddleRadius()+" | secondary opacity "+weight);
                }
                c.applied=value;
                if(!now.equals(value))b.setColor(value);
            }catch(RuntimeException | LinkageError ex){report(ex);}
        }
    }
    private void restore(RingBandAPI b,Change c){
        try{if(c.applied!=null && c.applied.equals(b.getColor()))b.setColor(c.original);}
        catch(RuntimeException | LinkageError ex){report(ex);}
    }
    void restore(){
        for(Map.Entry<RingBandAPI,Change> e:changes.entrySet())restore(e.getKey(),e.getValue());
        changes.clear();candidates.clear();area.clear();
    }
}
