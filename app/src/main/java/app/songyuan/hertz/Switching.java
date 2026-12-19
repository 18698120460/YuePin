package app.songyuan.hertz;

import java.io.IOException;
import java.util.regex.*;

final class Switching {
    static final String FIXED="0/0";
    private static final String[] TYPES={"NONE","WITHIN_GROUPS","ACROSS_AND_WITHIN_GROUPS","RENDER_FRAME_RATE_ONLY"};
    private static final Pattern TYPE=Pattern.compile("(?m)^\\s*mModeSwitchingType: *SWITCHING_TYPE_([A-Z_]+)\\s*$");
    private static final Pattern RANGE=Pattern.compile("displayManagerPolicy=\\{[^\\r\\n]*?primaryRanges=\\{physical=\\[([0-9.]+) Hz, *([0-9.]+) Hz\\]");
    interface Port {
        String switching() throws Exception;
        void writeSwitch(String value) throws Exception;
        String displayModes() throws Exception;
        void settle() throws Exception;
    }

    // Preserve the secure key and the live director value separately, including a missing key.
    static String snapshot(String raw,String dump) throws IOException {
        Matcher m=TYPE.matcher(dump);
        if(validKey(raw)&&m.find()){
            String name=m.group(1);
            for(int i=0;i<TYPES.length;i++)if(TYPES[i].equals(name))return raw+"/"+i;
        }
        throw new IOException("Unknown switching type");
    }
    static boolean validKey(String raw){return raw!=null&&raw.matches("null|[0-3]");}
    static boolean valid(String s){return s!=null&&s.matches("(?:null/[0-3]|([0-3])/\\1)");}
    static String label(String s){
        if(!valid(s))return "未知";
        switch(s.charAt(s.length()-1)){
            case '0':return "关闭自动切档";
            case '1':return "组内自动切档";
            case '2':return "允许跨组切档";
            default:return "仅切换渲染帧率";
        }
    }
    static boolean atTarget(String dump,int hz){
        Matcher m=RANGE.matcher(dump);
        return m.find()&&Math.round(Float.parseFloat(m.group(1)))==hz&&
            Math.round(Float.parseFloat(m.group(2)))==hz&&RatePolicy.panel(dump)==hz;
    }
    private static void put(Port port,String key,String expected) throws Exception {
        port.writeSwitch(key);
        for(int i=0;i<3;i++){
            port.settle();
            if(expected.equals(port.switching()))return;
        }
        throw new IOException("Switching type not applied");
    }
    static void set(Port port,String desired) throws Exception {
        if(!valid(desired))throw new IOException("Invalid switching backup");
        String current=port.switching();
        if(desired.equals(current))return;
        String type=desired.substring(desired.length()-1);
        // Deleting the key alone leaves the previous in-memory type in effect.
        String explicit=type+"/"+type;
        if(!explicit.equals(current))put(port,type,explicit);
        if(desired.startsWith("null/"))put(port,"null",desired);
    }
    static void verify(Port port,int hz) throws Exception {
        for(int i=0;i<4;i++){
            port.settle();
            if(atTarget(port.displayModes(),hz)&&FIXED.equals(port.switching()))return;
        }
        throw new IOException("Fixed mode not confirmed");
    }
}
