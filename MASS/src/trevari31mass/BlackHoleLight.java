package trevari31mass;

import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.impl.campaign.procgen.StarGenDataSpec;
import java.awt.Color;
import java.util.*;

/**
 * Replace the stock black-hole component of campaign lighting only while
 * the corresponding disk is present. Nothing here changes generation data.
 */
final class BlackHoleLight {
    // Vanilla star_gen_data.csv uses one fixed value for both endpoints.
    static final Color VIOLET=new Color(125,90,125);
    // Disk halo (255,157,63) scaled to vanilla's approximate Rec.709 luma.
    static final Color AMBER=new Color(149,92,37);

    private static final class Change {
        final Color before,after;
        Change(Color before,Color after){this.before=before;this.after=after;}
    }
    private final Map<PlanetAPI,Change> overrides=new IdentityHashMap<PlanetAPI,Change>();
    private final Set<PlanetAPI> released=Collections.newSetFromMap(new IdentityHashMap<PlanetAPI,Boolean>());
    private StarSystemAPI system;
    private Change ambient;
    private boolean relinquished,warned,debug;
    private Color stockLight=VIOLET, diskLight=AMBER;
    private void readPalette(){
        stockLight=VIOLET;diskLight=AMBER;
        try{
            Object spec=Global.getSettings().getSpec(StarGenDataSpec.class,"black_hole",true);
            if(!(spec instanceof StarGenDataSpec))return;
            Color lo=((StarGenDataSpec)spec).getLightColorMin();
            Color hi=((StarGenDataSpec)spec).getLightColorMax();
            if(lo==null || !lo.equals(hi) || lo.equals(VIOLET) ||
               Math.min(lo.getRed(),lo.getBlue())<=lo.getGreen())return;
            // Read a fixed purple endpoint from the actual installed version.
            // Avoid substituting a new random color for a variable light.
            stockLight=lo;
            float luma=.2126f*lo.getRed()+.7152f*lo.getGreen()+.0722f*lo.getBlue();
            diskLight=new Color(Math.min(255,Math.round(1.49f*luma)),
                                Math.round(.92f*luma),Math.round(.37f*luma));
        }catch(RuntimeException | LinkageError ignored){}
    }
    private static String rgb(Color c){
        return c==null?"inherited":c.getRed()+","+c.getGreen()+","+c.getBlue();
    }
    private void warn(Throwable e){
        if(!warned)Appearance.log("Native light unavailable, keeping the ring shader. "+e);
        warned=true;
    }
    private static boolean active(PlanetAPI p,Map<PlanetAPI,CustomCampaignEntityAPI> holes){
        if(p==null || p.isExpired())return false;
        CustomCampaignEntityAPI d=holes.get(p);
        return d!=null && d.getCustomPlugin() instanceof AccretionDisk && !((AccretionDisk)d.getCustomPlugin()).diskless();
    }
    private static int shift(int original,int delta,float share){
        return Math.max(0,Math.min(255,Math.round(original+delta*share)));
    }
    private Color replace(Color base,float share){
        return new Color(shift(base.getRed(),diskLight.getRed()-stockLight.getRed(),share),
                         shift(base.getGreen(),diskLight.getGreen()-stockLight.getGreen(),share),
                         shift(base.getBlue(),diskLight.getBlue()-stockLight.getBlue(),share),base.getAlpha());
    }
    private boolean stock(Color c){
        return c!=null && (c.getRGB()&0xffffff)==(stockLight.getRGB()&0xffffff);
    }
    private void writeSystem(float share,boolean mixed){
        if(system==null || relinquished)return;
        Color current=system.getLightColor();
        if(ambient!=null && !ambient.after.equals(current)){
            // Another mod has taken ownership. Do not compound or undo it.
            ambient=null;relinquished=true;return;
        }
        Color base=ambient==null?current:ambient.before;
        if(base==null)return;
        // Only ordinary generated blends can contain a fractional component.
        // Hand-authored light colors are never inferred from their hue.
        if(share>0 && !stock(base)){
            if(!mixed || !system.isProcgen())share=0;
            else{
                // A generated mix must leave a physically possible RGB for
                // the other stars. Avoid painting unrelated custom lights.
                int[] total={base.getRed(),base.getGreen(),base.getBlue()};
                int[] hole={stockLight.getRed(),stockLight.getGreen(),stockLight.getBlue()};
                for(int i=0;i<3;i++){
                    float remaining=total[i]-share*hole[i];
                    if(remaining < -2 || remaining > 255*(1-share)+2){share=0;break;}
                }
            }
        }
        Color target=share>0?replace(base,share):base;
        if(target.equals(current))return;
        if(share>0)ambient=new Change(base,target);
        system.setLightColor(target);
        if(debug)Appearance.log("System light "+rgb(current)+" -> "+rgb(target)+" | active share "+share);
        if(share==0)ambient=null;
    }
    private void writeStar(PlanetAPI p,boolean on,boolean isolate){
        if(released.contains(p))return;
        Color current=p.getLightColorOverrideIfStar();
        Change c=overrides.get(p);
        if(c!=null && !c.after.equals(current)){
            overrides.remove(p);released.add(p);return;
        }
        Color base=c==null?current:c.before;
        // Wide secondaries have their own stock light. When close holes
        // disagree about disk mode, isolate the lit one from the dark one.
        boolean apply=on && (stock(base) || (base==null && isolate));
        if(apply && c==null){
            Color amber=base==null?diskLight:replace(base,1f);
            overrides.put(p,new Change(base,amber));
            p.setLightColorOverrideIfStar(amber);
            if(debug)Appearance.log(p.getName()+" | star light "+rgb(base)+" -> "+rgb(amber));
        }else if(!apply && c!=null){
            p.setLightColorOverrideIfStar(c.before);overrides.remove(p);
        }
    }
    void update(LocationAPI location,Map<PlanetAPI,CustomCampaignEntityAPI> holes){
        if(!(location instanceof StarSystemAPI))return;
        if(system!=location){
            system=(StarSystemAPI)location;
            readPalette();
            debug=false;
            for(CustomCampaignEntityAPI d:holes.values())
                if(d.getCustomPlugin() instanceof AccretionDisk && ((AccretionDisk)d.getCustomPlugin()).debug())debug=true;
        }
        Set<PlanetAPI> isolate=Collections.newSetFromMap(new IdentityHashMap<PlanetAPI,Boolean>());
        try{
            PlanetAPI a=system.getStar(),b=system.getSecondary(),c=system.getTertiary();
            String type=system.getType()==null?"":system.getType().name();
            boolean triple="TRINARY_2CLOSE".equals(type);
            boolean pair="BINARY_CLOSE".equals(type)||"TRINARY_1CLOSE_1FAR".equals(type);
            // Same two successive 50% blends as StarSystemGenerator. The
            // other stars' original random color draws are retained exactly.
            PlanetAPI[] stars=triple?new PlanetAPI[]{a,b,c}:pair?new PlanetAPI[]{a,b}:new PlanetAPI[]{a};
            float[] weights=triple?new float[]{.25f,.25f,.5f}:pair?new float[]{.5f,.5f}:new float[]{1f};
            // Rogue black holes can live in a non-star-centered system.
            if(a==null && b==null && c==null && holes.size()==1){
                stars=new PlanetAPI[]{holes.keySet().iterator().next()};weights=new float[]{1f};
            }
            float share=0;
            boolean dark=false;
            int members=0;
            for(int i=0;i<stars.length;i++){
                PlanetAPI p=stars[i];
                if(p==null || !holes.containsKey(p))continue;
                members++;
                if(active(p,holes))share+=weights[i];else dark=true;
            }
            if(dark && share>0){
                for(PlanetAPI p:stars)if(active(p,holes))isolate.add(p);
                share=0;
            }
            // A nonstandard secondary without a native override may also
            // inherit the primary light. Never wash out its diskless rings.
            if(share>0)for(PlanetAPI p:holes.keySet()){
                if(active(p,holes) || Arrays.asList(stars).contains(p))continue;
                Change old=overrides.get(p);
                if((old==null?p.getLightColorOverrideIfStar():old.before)==null){
                    for(PlanetAPI lit:stars)if(active(lit,holes))isolate.add(lit);
                    share=0;break;
                }
            }
            writeSystem(share,members>0 && members<stars.length);
        }catch(RuntimeException | LinkageError e){warn(e);}
        for(PlanetAPI p:holes.keySet()){
            try{writeStar(p,active(p,holes),isolate.contains(p));}
            catch(RuntimeException | LinkageError e){warn(e);}
        }
    }
    void clear(){
        for(Map.Entry<PlanetAPI,Change> e:overrides.entrySet()){
            try{
                PlanetAPI p=e.getKey();Change c=e.getValue();
                if(c.after.equals(p.getLightColorOverrideIfStar()))p.setLightColorOverrideIfStar(c.before);
            }catch(RuntimeException | LinkageError ex){warn(ex);}
        }
        overrides.clear();released.clear();
        try{
            if(ambient!=null && system!=null && ambient.after.equals(system.getLightColor()))
                system.setLightColor(ambient.before);
        }catch(RuntimeException | LinkageError ex){warn(ex);}
        system=null;ambient=null;relinquished=false;
    }
}
