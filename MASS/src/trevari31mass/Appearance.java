package trevari31mass;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.PlanetSpecAPI;
import java.awt.Color;

/** State belongs to one temporary renderer, never to campaign memory. */
final class Appearance {
    private static final Color CLEAR = new Color(0,0,0,0);
    private final PlanetAPI star;
    private final int mode, limit;
    final boolean lens, bloom, debug;
    private boolean set, dark;
    private Color savedCorona, savedRim;
    Appearance(PlanetAPI p) {
        star=p;
        mode=Options.number("DiskMode",0);
        int n=Options.number("DiskLimit",12);
        limit=n>0?n:12;
        lens=Options.on("Lensing",true);
        bloom=Options.on("Bloom",true);
        debug=Options.on("Diagnostics",false);
    }
    boolean diskless(){return dark;}
    static void log(String message) {
        String line="M.A.S.S. [1.0.0] "+message;
        try { Global.getLogger(MassMod.class).info(line); }
        catch(RuntimeException | LinkageError e) { System.out.println(line); }
    }
    // The portal only reads the selection. It never mounts a disk or applies system lighting.
    boolean wouldBeDiskless(RingZones zones) {
        Float round=zones.dustEdges.get(star);
        Float spiral=zones.spiralEdges.get(star);
        boolean tagged=zones.accretion.contains(star);
        boolean centered=zones.centralSpirals.contains(star);
        // A tagged accretion disk or a center-reaching ring system
        // outranks the nominal distance of any other band around this star.
        Float shared=zones.sharedGap(star);
        boolean feeds=(shared!=null && shared<=limit) || tagged || centered || (spiral!=null && spiral<=limit)
                       || (round!=null && round<=limit);
        return mode==2 || (mode!=1 && !feeds);
    }
    void update(RingZones zones) {
        boolean next=wouldBeDiskless(zones);
        if(set && dark==next)return;
        if(next)mute();else restore();
        set=true;
        dark=next;
        if(debug){
            Float round=zones.dustEdges.get(star);
            Float spiral=zones.spiralEdges.get(star);
            boolean tagged=zones.accretion.contains(star);
            boolean centered=zones.centralSpirals.contains(star);
            Float shared=zones.sharedGap(star);
            String name="black hole";
            try { name=star.getName(); } catch(RuntimeException | LinkageError ignored){}
            String evidence=tagged?"accretion_disk tag":centered?"center-reaching ring terrain":"";
            if(shared!=null)evidence+=(evidence.isEmpty()?"":"; ")+"shared dust gap "+(Math.round(shared*100f)/100f)+" R"+(zones.sharedEdges.containsKey(star)?" (band)":" (terrain estimate)");
            if(spiral!=null)evidence+=(evidence.isEmpty()?"":"; ")+"spiral minimum "+(Math.round(spiral*100f)/100f)+" R";
            if(round!=null)evidence+=(evidence.isEmpty()?"":"; ")+"band edge "+(Math.round(round*100f)/100f)+" R";
            if(evidence.isEmpty())evidence="no eligible dust";
            if(zones.counted.containsKey(star))evidence+="; bands "+zones.counted.get(star);
            log(name+" | "+(dark?"diskless":"accretion disk")+" | "+evidence+" | "+
                (mode==1||mode==2?"forced":"limit "+limit+" R")+" | lens "+(lens?Options.strength+"x":"off"));
        }
    }
    private void mute(){
        try {
            PlanetSpecAPI s=star.getSpec();
            if(s==null)return;
            savedCorona=s.getCoronaColor();
            savedRim=s.getAtmosphereColor();
            if(savedCorona!=null)s.setCoronaColor(CLEAR);
            if(savedRim!=null)s.setAtmosphereColor(CLEAR);
            if(savedCorona!=null || savedRim!=null)star.applySpecChanges();
        } catch(RuntimeException | LinkageError e) {
            restore();
            log("Could not hide the native halo. "+e);
        }
    }
    void restore(){
        if(savedCorona==null && savedRim==null)return;
        try{
            PlanetSpecAPI s=star.getSpec();
            if(s==null)return;
            boolean changed=false;
            if(savedCorona!=null && CLEAR.equals(s.getCoronaColor())){
                s.setCoronaColor(savedCorona); changed=true;
            }
            if(savedRim!=null && CLEAR.equals(s.getAtmosphereColor())){
                s.setAtmosphereColor(savedRim); changed=true;
            }
            if(changed)star.applySpecChanges();
        }catch(RuntimeException | LinkageError e){log("Planet lighting restoration failed. "+e);}
        finally{savedCorona=null;savedRim=null;}
    }
}
