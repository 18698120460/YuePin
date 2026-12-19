package app.songyuan.hertz;

import java.util.*;
import java.util.regex.*;

final class SceneTable {
    static final String DEFAULTS="com.ss.android.ugc.aweme=0,tv.danmaku.bili=0";
    static final int LIMIT=128;
    private static final Pattern ROW=Pattern.compile("(?m)^\\s*mRefreshRatePackages:\\s*\\{([^}\\r\\n]*)\\}\\s*$");
    static boolean validName(String name){
        return name.length()<=255&&name.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+");
    }
    static String encode(Map<String,Integer> entries){
        StringJoiner out=new StringJoiner(",");
        new TreeMap<>(entries).forEach((k,v)->out.add(k+"="+v));
        return out.toString();
    }
    static Map<String,Integer> parse(String raw){
        Map<String,Integer> out=new TreeMap<>();
        if(!raw.isEmpty())for(String item:raw.split(",",-1)){
            String[] kv=item.trim().split("=",-1);
            if(kv.length!=2||!validName(kv[0])||!kv[1].matches("[0-9]{1,4}(\\.0+)?"))
                throw new IllegalArgumentException("格式异常");
            int n=Integer.parseInt(kv[1].split("\\.")[0]);
            if(out.put(kv[0],n)!=null)throw new IllegalArgumentException("重复记录");
        }
        return out;
    }
    static String snapshot(String boot,String dump){
        Matcher m=ROW.matcher(dump);
        if(!boot.matches("[0-9]+")||!m.find())throw new IllegalArgumentException("系统未提供应用表");
        String result=boot+"|"+encode(parse(m.group(1)));
        if(m.find())throw new IllegalArgumentException("多个应用表");
        return result;
    }
    static String boot(String snap){
        int i=snap.indexOf('|');
        if(i<1||!snap.substring(0,i).matches("[0-9]+"))throw new IllegalArgumentException();
        return snap.substring(0,i+1);
    }
    static Map<String,Integer> entries(String snap){
        if(snap.isEmpty())return new TreeMap<>();
        return parse(snap.substring(boot(snap).length()));
    }
    static String desired(String current,String choices,int cap){
        Map<String,Integer> out=parse(choices);
        if(out.isEmpty()||out.size()>LIMIT||!RatePolicy.pluginTarget(cap))throw new IllegalArgumentException();
        out.replaceAll((key,n)->{
            if(n!=0&&!RatePolicy.validRate(n))throw new IllegalArgumentException();
            return n==0?cap:Math.min(n,cap);
        });
        return boot(current)+encode(out);
    }
    static boolean present(String stored,String current){
        return stored.isEmpty()||(current!=null&&boot(current).equals(boot(stored))&&
            entries(current).entrySet().containsAll(entries(stored).entrySet()));
    }
    static Map<String,Integer> owned(String stored,String current){
        if(stored.isEmpty()||!boot(stored).equals(boot(current)))return new TreeMap<>();
        Map<String,Integer> out=entries(stored);
        if(out.size()>LIMIT)throw new IllegalArgumentException();
        for(int n:out.values())if(!RatePolicy.validRate(n))throw new IllegalArgumentException();
        return out;
    }
    static String conflict(String previous,String desired,String current){
        Map<String,Integer> old=owned(previous,current),live=entries(current);
        for(String name:entries(desired).keySet()){
            if(live.containsKey(name)&&!live.get(name).equals(old.get(name)))
                return "已有其他来源的设置，请移出名单或先撤销原记录\n"+name;
        }
        return null;
    }

    interface Port {
        String current() throws Exception;
        void setScene(String name,int hz) throws Exception;
    }
    interface Action {String run();}
    private final Port port;
    SceneTable(Port port){this.port=port;}

    // Modify owned entries only. A changed or unrelated system row must survive cleanup.
    String change(String previous,String desired,int cap,Action global){
        if(previous.isEmpty()&&desired.isEmpty())return global.run();
        Map<String,Integer> before=new TreeMap<>(),after=new TreeMap<>();
        List<String> changes=new ArrayList<>();
        String result;
        try{
            String now=port.current();
            if(!desired.isEmpty()&&(!boot(now).equals(boot(desired))||!RatePolicy.pluginTarget(cap)))
                return "STOP:请重新读取应用表";
            Map<String,Integer> old=owned(previous,now),next=owned(desired,now),live=entries(now);
            for(int n:next.values())if(n>cap)return "STOP:应用上限无效";
            String why=conflict(previous,desired,now);
            if(why!=null)return "STOP:"+why;
            Set<String> keys=new TreeSet<>(old.keySet());keys.addAll(next.keySet());
            for(String k:keys){
                if(!next.containsKey(k)&&!Objects.equals(old.get(k),live.get(k)))continue;
                int from=live.getOrDefault(k,-1),to=next.getOrDefault(k,-1);
                if(from==to)continue;
                changes.add(k);before.put(k,from);after.put(k,to);
                port.setScene(k,to);
            }
            Map<String,Integer> read=entries(port.current());
            for(String k:changes)if(!after.get(k).equals(read.getOrDefault(k,-1)))throw new Exception();
            if(!read.entrySet().containsAll(next.entrySet()))throw new Exception();
            result=global.run();
            if("OK".equals(result))return result;
        }catch(Exception e){
            result="STOP:系统未接受应用刷新率，请重新连接 Shizuku 后重试";
        }
        if(changes.isEmpty())return result;
        try{
            Map<String,Integer> live=entries(port.current());
            Collections.reverse(changes);
            for(String k:changes)if(after.get(k).equals(live.getOrDefault(k,-1)))port.setScene(k,before.get(k));
            live=entries(port.current());
            for(String k:changes)if(!before.get(k).equals(live.getOrDefault(k,-1)))throw new Exception();
            return result;
        }catch(Exception e){return "KEEP:应用记录回滚未完成，请恢复原设置";}
    }

    String clear(String previous,String pending){
        if(previous.isEmpty()&&pending.isEmpty())return "OK";
        try{
            String now=port.current();
            Map<String,Integer> old=owned(previous,now),next=owned(pending,now),live=entries(now);
            Set<String> keys=new TreeSet<>(old.keySet());keys.addAll(next.keySet());
            for(String k:keys){
                Integer n=live.get(k);
                if(n!=null&&(n.equals(old.get(k))||n.equals(next.get(k))))port.setScene(k,-1);
            }
            if(keys.isEmpty())return "OK";
            live=entries(port.current());
            for(String k:keys){
                Integer n=live.get(k);
                if(n!=null&&(n.equals(old.get(k))||n.equals(next.get(k))))throw new Exception();
            }
            return "OK";
        }catch(Exception e){return "应用记录未能完全撤销，备份已保留，请重试恢复";}
    }
}
