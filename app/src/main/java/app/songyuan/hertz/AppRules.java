package app.songyuan.hertz;

import java.util.*;

/** Draft only. Legacy choices are caps, including 0 for the current home target. */
final class AppRules {
    static final int SYSTEM=0, LIMIT=1, EXACT=2;
    final Map<String,Integer> caps;
    final Set<String> exact;
    AppRules(String draft){
        int split=draft.indexOf('|');
        caps=SceneTable.parse(split<0?draft:draft.substring(0,split));
        Map<String,Integer> requested=SceneTable.parse(split<0?"":draft.substring(split+1));
        if(caps.size()>SceneTable.LIMIT||!caps.entrySet().containsAll(requested.entrySet()))
            throw new IllegalArgumentException();
        for(int hz:caps.values())if(hz!=0&&!RatePolicy.validRate(hz))throw new IllegalArgumentException();
        if(requested.containsValue(0))throw new IllegalArgumentException();
        exact=new TreeSet<>(requested.keySet());
    }
    int mode(String pkg){return exact.contains(pkg)?EXACT:caps.containsKey(pkg)?LIMIT:SYSTEM;}
    void set(String pkg,int mode,int hz){
        if(mode==SYSTEM){caps.remove(pkg);exact.remove(pkg);return;}
        if((mode!=LIMIT&&mode!=EXACT)||!SceneTable.validName(pkg)||
                (!RatePolicy.validRate(hz)&&!(mode==LIMIT&&hz==0)))throw new IllegalArgumentException();
        if(!caps.containsKey(pkg)&&caps.size()>=SceneTable.LIMIT)throw new IllegalArgumentException();
        caps.put(pkg,hz);
        if(mode==EXACT)exact.add(pkg);else exact.remove(pkg);
    }
    String limits(){return SceneTable.encode(caps);}
    String requests(){
        Map<String,Integer> out=new TreeMap<>();
        for(String name:exact)out.put(name,caps.get(name));
        return SceneTable.encode(out);
    }
    String encode(){return limits()+(exact.isEmpty()?"":"|"+requests());}
    String problem(int target,boolean fixed){
        if(exact.isEmpty())return null;
        if(fixed)return "精确请求需要自动切档，请先关闭「固定刷新率」";
        for(String pkg:exact)if(caps.get(pkg)>target)
            return "精确请求 "+caps.get(pkg)+" Hz 超过主页上限，请提高上限或调整该应用\n"+pkg;
        return null;
    }
}
