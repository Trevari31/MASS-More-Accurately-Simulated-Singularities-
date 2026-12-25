package trevari31mass;

import com.fs.starfarer.api.campaign.*;
import java.util.*;

/** Associate a non-planet focus with the close pair that actually orbits it. */
final class StellarGroups {
    private final Map<SectorEntityToken,List<PlanetAPI>> members =
        new IdentityHashMap<SectorEntityToken,List<PlanetAPI>>();
    private final Map<PlanetAPI,SectorEntityToken> centers=new IdentityHashMap<PlanetAPI,SectorEntityToken>();
    void clear(){members.clear();centers.clear();}
    SectorEntityToken centerOf(PlanetAPI p){return centers.get(p);}
    SectorEntityToken motionFocus(PlanetAPI p){
        SectorEntityToken f=centers.get(p);
        if(f!=null)return f;
        // In custom systems one star may orbit its companion directly.
        f=orbit(p);
        try{
            if(f instanceof PlanetAPI && f!=p && (f.isStar() || ((PlanetAPI)f).isBlackHole()))return f;
        }catch(RuntimeException | LinkageError ignored){}
        return null;
    }
    static List<PlanetAPI> bodies(LocationAPI location){
        List<PlanetAPI> result=new ArrayList<PlanetAPI>();
        Set<PlanetAPI> seen=Collections.newSetFromMap(new IdentityHashMap<PlanetAPI,Boolean>());
        List<PlanetAPI> listed=location.getPlanets();
        if(listed!=null)for(PlanetAPI p:listed)if(p!=null && seen.add(p))result.add(p);
        if(location instanceof StarSystemAPI){
            StarSystemAPI sys=(StarSystemAPI)location;
            for(int n=0;n<3;n++){
                PlanetAPI p=star(sys,n);
                if(p!=null && seen.add(p))result.add(p);
            }
        }
        return result;
    }
    private static PlanetAPI star(StarSystemAPI sys,int n){
        try{return n==0?sys.getStar():n==1?sys.getSecondary():sys.getTertiary();}
        catch(RuntimeException | LinkageError e){return null;}
    }
    private static SectorEntityToken orbit(PlanetAPI p){
        try{return p.getOrbitFocus();}catch(RuntimeException | LinkageError e){return null;}
    }
    void find(LocationAPI location,Map<PlanetAPI,CustomCampaignEntityAPI> holes){
        clear();
        if(!(location instanceof StarSystemAPI) || holes.isEmpty())return;
        StarSystemAPI sys=(StarSystemAPI)location;
        PlanetAPI first=star(sys,0),second=star(sys,1),third=star(sys,2);
        SectorEntityToken center=null;
        String type="";
        try{center=sys.getCenter();}catch(RuntimeException | LinkageError ignored){}
        try{if(sys.getType()!=null)type=sys.getType().name();}catch(RuntimeException | LinkageError ignored){}
        // A wide companion can have its own accretion disk. Its orbit still
        // supplies a direction, even though it never inherits a shared band.
        if(first!=null && second!=null){
            for(PlanetAPI p:holes.keySet()){
                if(p!=first && p!=second && p!=third)continue;
                SectorEntityToken f=orbit(p);
                if(f!=null && f!=p && !(f instanceof PlanetAPI))centers.put(p,f);
            }
        }
        if("BINARY_FAR".equals(type) || "TRINARY_2FAR".equals(type))return;
        boolean three="TRINARY_2CLOSE".equals(type);
        boolean mixed="TRINARY_1CLOSE_1FAR".equals(type);
        boolean close=three || mixed || "BINARY_CLOSE".equals(type);
        Map<SectorEntityToken,List<PlanetAPI>> stars=new IdentityHashMap<SectorEntityToken,List<PlanetAPI>>();
        for(PlanetAPI p:bodies(location)){
            if(p.isExpired() || (mixed && p==third))continue;
            boolean named=p==first || p==second || p==third;
            if(!named && !holes.containsKey(p)){
                try{if(!p.isStar())continue;}catch(RuntimeException | LinkageError e){continue;}
            }
            SectorEntityToken f=orbit(p);
            if(f==null && close && (p==first || p==second || (three && p==third)))f=center;
            // A planet's own rings and the separate orbits of a wide binary
            // must never be inherited by the other star.
            if(f==null || f instanceof PlanetAPI || f.isExpired())continue;
            List<PlanetAPI> group=stars.get(f);
            if(group==null){group=new ArrayList<PlanetAPI>();stars.put(f,group);}
            group.add(p);
        }
        for(Map.Entry<SectorEntityToken,List<PlanetAPI>> e:stars.entrySet()){
            if(e.getValue().size()<2)continue;
            List<PlanetAPI> targets=new ArrayList<PlanetAPI>();
            for(PlanetAPI p:e.getValue())if(holes.containsKey(p)){targets.add(p);centers.put(p,e.getKey());}
            if(!targets.isEmpty())members.put(e.getKey(),targets);
        }
    }
    List<PlanetAPI> holesAt(SectorEntityToken focus){return members.get(focus);}
}
