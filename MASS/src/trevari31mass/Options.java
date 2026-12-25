package trevari31mass;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.ModManagerAPI;
import java.util.*;

/** LunaLib is optional. Read it on campaign load and after a menu save.
 * The standalone settings.json remains the fallback for missing entries. */
final class Options {
    static final String ID="trevari31_mass";
    static final String PREFIX="trevari31Mass";
    static final String[] FLAGS={"ReverseFlow","Halo","RingFilter","JumpLight","Lensing",
            "Bloom","Diagnostics","PortalImages","SoftenOverlap","MatchYellowStar","AmberLighting","PortalLens"};
    static final String[] SLIDERS={"DiskSpeed","LensStrength","BloomStrength","HaloStrength",
            "MapScale","StarscapeScale","IconBrightness"};
    private static Map<String,Object> values=Collections.emptyMap();
    private static volatile boolean changed;
    static float speed=1, strength=2.5f, bloom=1, halo=1, map=1, starscape=1, brightness=1;
    static void markChanged(){changed=true;}
    static boolean pending(){return changed;}
    static void reload(){
        changed=false;
        values=Collections.emptyMap();
        try{
            ModManagerAPI manager=Global.getSettings().getModManager();
            if(manager!=null && manager.isModEnabled("lunalib"))values=LunaBridge.read();
        }catch(RuntimeException | LinkageError unavailable){
            Appearance.log("Using standalone settings. "+unavailable);
        }
        speed=slider("DiskSpeed",1,0,3);
        strength=slider("LensStrength",2.5f,.5f,5);
        bloom=slider("BloomStrength",1,.1f,2);
        halo=slider("HaloStrength",1,.1f,2);
        map=slider("MapScale",1,.5f,1.5f);
        starscape=slider("StarscapeScale",1,.5f,1.5f);
        brightness=slider("IconBrightness",1,.35f,1);
    }
    static boolean on(String name,boolean fallback){
        Object v=values.get(name);
        if(v instanceof Boolean)return (Boolean)v;
        try{return Global.getSettings().optBoolean(PREFIX+name,fallback);}
        catch(RuntimeException | LinkageError e){return fallback;}
    }
    static int number(String name,int fallback){
        Object v=values.get(name);
        if(v instanceof Integer)return (Integer)v;
        try{return Global.getSettings().getInt(PREFIX+name);}
        catch(RuntimeException | LinkageError e){return fallback;}
    }
    private static float slider(String name,float def,float min,float max){
        Object v=values.get(name);
        try{
            float x=v instanceof Number?((Number)v).floatValue():Global.getSettings().getFloat(PREFIX+name);
            return Float.isFinite(x)?Math.max(min,Math.min(max,x)):def;
        }catch(RuntimeException | LinkageError e){return def;}
    }
}
