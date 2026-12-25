package trevari31mass;

import com.fs.starfarer.api.campaign.*;

/** A temporary, signed animation clock. No orbit state is written to the save. */
final class OrbitalFlow {
    private SectorEntityToken reference;
    private double x,y;
    private int measured;
    private boolean haveSample,started;
    double seconds;
    private void sample(PlanetAPI p,SectorEntityToken focus,boolean paused,boolean debug){
        if(focus!=reference){
            reference=focus;
            measured=0;
            haveSample=false;
        }
        if(focus==null)return;
        try{
            if(focus.isExpired() || focus.getLocation()==null || p.getLocation()==null)return;
            double dx=(double)p.getLocation().x-focus.getLocation().x;
            double dy=(double)p.getLocation().y-focus.getLocation().y;
            double rr=dx*dx+dy*dy;
            if(!Double.isFinite(rr) || rr<1){haveSample=false;return;}
            if(haveSample && !paused){
                double cross=x*dy-y*dx, dot=x*dx+y*dy;
                // Accumulate very small angles, ignoring coordinate roundoff.
                // Skip jumps beyond a quarter-turn, e.g. scripted relocations.
                if(dot>0){
                    if(Math.abs(cross)<0.000005*dot)return;
                    // Increasing the disk's UV angle spins the visible texture
                    // clockwise in world space, opposite to the sample angle.
                    int sign=cross<0?1:-1;
                    boolean changed=measured!=sign;
                    measured=sign;
                    if(changed && debug)Appearance.log(p.getName()+" | orbit "+
                        (sign>0?"clockwise":"counterclockwise")+" | measured about companion or shared center");
                }
            }
            x=dx;y=dy;haveSample=true;
        }catch(RuntimeException | LinkageError e){haveSample=false;}
    }
    void update(PlanetAPI p,SectorEntityToken focus,double elapsed,double step,boolean paused,
                boolean ringReverse,boolean flip,boolean debug){
        sample(p,focus,paused,debug);
        int sign=measured!=0?measured:(ringReverse?-1:1);
        if(flip)sign=-sign;
        // Integrate only the new step when direction changes. Negating the
        // entire elapsed game time would snap the disk and its moving halo.
        if(!started){seconds=elapsed*sign*Options.speed;started=true;}
        else seconds+=step*sign*Options.speed;
    }
    // Use a positive ten-second phase to keep rotation continuous.
    // This origin is also within 0.000001 radians of a full turn at .031 rad/s.
    private static final double REVERSE_ORIGIN=144359020.0;
    double diskSeconds(){
        return seconds<0?(REVERSE_ORIGIN+seconds%REVERSE_ORIGIN)%REVERSE_ORIGIN:seconds;
    }
}
