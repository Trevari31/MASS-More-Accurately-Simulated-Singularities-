package trevari31mass;

import java.util.*;
import lunalib.lunaSettings.LunaSettings;
import lunalib.lunaSettings.LunaSettingsListener;

/** Only loaded after ModManager reports LunaLib enabled. No campaign references
 * are held by the app-wide listener. Rendering is refreshed on the next tick. */
final class LunaBridge {
    private static boolean listening;
    static Map<String,Object> read(){
        if(!listening){
            LunaSettings.addSettingsListener(new Changes());
            listening=true;
        }
        Map<String,Object> out=new HashMap<String,Object>();
        for(String k:Options.FLAGS)
            out.put(k,LunaSettings.getBoolean(Options.ID,Options.PREFIX+k));
        for(String k:Options.SLIDERS)
            out.put(k,LunaSettings.getDouble(Options.ID,Options.PREFIX+k));
        Integer limit=LunaSettings.getInt(Options.ID,Options.PREFIX+"DiskLimit");
        if(limit!=null)out.put("DiskLimit",Math.max(1,Math.min(36,limit)));
        String choice=LunaSettings.getString(Options.ID,Options.PREFIX+"DiskMode");
        if("Automatic".equals(choice))out.put("DiskMode",0);
        else if("Disk".equals(choice))out.put("DiskMode",1);
        else if("Diskless".equals(choice))out.put("DiskMode",2);
        return out;
    }
    private static final class Changes implements LunaSettingsListener {
        @Override public void settingsChanged(String modID){
            if(Options.ID.equals(modID))Options.markChanged();
        }
    }
}
