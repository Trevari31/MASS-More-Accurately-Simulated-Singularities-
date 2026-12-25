package trevari31mass;

import java.awt.Color;
import java.util.*;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;

/** Multiply each black hole's existing icon settings. Never edit sprites or
 * write UI preferences to a save. Leave subsequent third-party edits alone. */
final class MapIcons {
    private static final class Entry {
        final float map,sky,newMap,newSky;
        final Color color,tint;
        Entry(PlanetSpecAPI spec){
            map=spec.getScaleMultMapIcon();
            sky=spec.getScaleMultStarscapeIcon();
            color=spec.getIconColor();
            newMap=map*Options.map;
            newSky=sky*Options.starscape;
            float k=Options.brightness;
            tint=color==null?null:new Color(Math.round(k*color.getRed()),Math.round(k*color.getGreen()),
                    Math.round(k*color.getBlue()),color.getAlpha());
        }
        void update(PlanetSpecAPI s,boolean restore){
            if(map!=newMap && (!restore || s.getScaleMultMapIcon()==newMap))
                s.setScaleMultMapIcon(restore?map:newMap);
            if(sky!=newSky && (!restore || s.getScaleMultStarscapeIcon()==newSky))
                s.setScaleMultStarscapeIcon(restore?sky:newSky);
            if(tint!=null && !tint.equals(color) && (!restore || tint.equals(s.getIconColor())))
                s.setIconColor(restore?color:tint);
        }
    }
    private final Map<PlanetSpecAPI,Entry> edits=new IdentityHashMap<PlanetSpecAPI,Entry>();
    private final Set<PlanetAPI> bodies=Collections.newSetFromMap(new IdentityHashMap<PlanetAPI,Boolean>());
    private boolean ready;
    private void refresh(PlanetAPI body){
        try{if(!body.isExpired())body.applySpecChanges();}
        catch(RuntimeException | LinkageError e){Appearance.log("Icon refresh unavailable. "+e);}
    }
    private void change(PlanetSpecAPI spec){
        if(spec==null || edits.containsKey(spec))return;
        Entry e=new Entry(spec);
        edits.put(spec,e);
        e.update(spec,false);
    }
    void apply(){
        if(ready)return;
        ready=true;
        if(Options.map==1 && Options.starscape==1 && Options.brightness==1)return;
        try{
            for(StarSystemAPI sys:Global.getSector().getStarSystems()){
                if(sys==null)continue;
                for(PlanetAPI p:StellarGroups.bodies(sys)){
                    try{
                        if(!p.isExpired() && "black_hole".equals(p.getTypeId()) && p.isBlackHole()){
                            PlanetSpecAPI spec=p.getSpec();
                            if(spec!=null && bodies.add(p)){
                                change(spec);
                                refresh(p);
                            }
                        }
                    }catch(RuntimeException | LinkageError e){Appearance.log("Icon skipped. "+e);}
                }
            }
            for(PlanetSpecAPI spec:Global.getSettings().getAllPlanetSpecs())
                if(spec!=null && "black_hole".equals(spec.getPlanetType()))change(spec);
        }catch(RuntimeException | LinkageError unsupported){
            Appearance.log("Some map icon controls could not be applied. "+unsupported);
        }
    }
    void restore(){
        for(Map.Entry<PlanetSpecAPI,Entry> item:edits.entrySet()){
            try{item.getValue().update(item.getKey(),true);}
            catch(RuntimeException | LinkageError e){Appearance.log("Map icon restoration failed. "+e);}
        }
        for(PlanetAPI p:bodies)refresh(p);
        bodies.clear();edits.clear();ready=false;
    }
}
