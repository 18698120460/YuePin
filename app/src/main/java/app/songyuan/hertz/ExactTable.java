package app.songyuan.hertz;

import java.util.*;

/** Persistent system list. Unlike scene registrations, ownership survives a reboot. */
final class ExactTable {
    interface Port {
        String readExact() throws Exception;
        void writeExact(String value) throws Exception;
    }
    private final Port port;
    ExactTable(Port port){this.port=port;}
    private static final class Rows {
        final Map<String,String> tokens=new LinkedHashMap<>();
        final Map<String,Integer> rates=new TreeMap<>();
        final boolean trailing;
        Rows(String raw){
            if(raw==null||raw.length()>60000)throw new IllegalArgumentException();
            trailing=raw.endsWith(";");
            if(raw.equals("null")||raw.isEmpty())return;
            String text=trailing?raw.substring(0,raw.length()-1):raw;
            for(String token:text.split(";",-1)){
                String[] pair=token.split(",",-1);
                String name=pair[0].trim();
                if(pair.length!=2||!SceneTable.validName(name)||!pair[1].trim().matches("[0-9]{1,4}(\\.0+)?")
                    ||tokens.put(name,token)!=null)throw new IllegalArgumentException();
                rates.put(name,Integer.parseInt(pair[1].trim().split("\\.")[0]));
            }
        }
        String merge(Map<String,Integer> old,Map<String,Integer> pending,Map<String,Integer> wanted,boolean empty){
            for(String name:new ArrayList<>(tokens.keySet())){
                Integer rate=rates.get(name);
                if(rate.equals(old.get(name))||rate.equals(pending.get(name))){
                    if(!wanted.containsKey(name))tokens.remove(name);
                    else if(!rate.equals(wanted.get(name)))tokens.put(name,name+","+wanted.get(name));
                }
            }
            wanted.forEach((name,n)->tokens.putIfAbsent(name,name+","+n));
            if(tokens.isEmpty())return empty?"":"null";
            String out=String.join(";",tokens.values())+(trailing?";":"");
            if(out.length()>60000)throw new IllegalArgumentException();
            return out;
        }
    }
    static Map<String,Integer> live(String raw){return new Rows(raw).rates;}
    // The prefix distinguishes an originally empty key from an absent key.
    static Map<String,Integer> owned(String saved){
        if(saved.isEmpty())return Collections.emptyMap();
        if(!saved.startsWith("E|")&&!saved.startsWith("N|"))throw new IllegalArgumentException();
        Map<String,Integer> out=SceneTable.parse(saved.substring(2));
        if(out.isEmpty()||out.size()>SceneTable.LIMIT)throw new IllegalArgumentException();
        for(int n:out.values())if(!RatePolicy.validRate(n))throw new IllegalArgumentException();
        return out;
    }
    static String desired(String previous,String requests,String raw){
        if(requests.isEmpty())return "";
        String result=(previous.isEmpty()?raw.isEmpty()?"E|":"N|":previous.substring(0,2))+requests;
        owned(result);
        return result;
    }
    static boolean present(String saved,String raw){
        if(saved.isEmpty())return true;
        try{return live(raw).entrySet().containsAll(owned(saved).entrySet());}
        catch(RuntimeException e){return false;}
    }
    static boolean canSwitch(String state){
        return Switching.valid(state)&&(state.endsWith("/1")||state.endsWith("/2"));
    }
    private void replace(String before,String after)throws Exception{
        if(!before.equals(port.readExact()))throw new Exception("changed");
        port.writeExact(after);
        if(!after.equals(port.readExact()))throw new Exception("not saved");
    }
    String change(String previous,String desired,String scenes,SceneTable.Action apply){
        if(previous.isEmpty()&&desired.isEmpty())return apply.run();
        String before=null,after=null,result;
        try{
            Map<String,Integer> old=owned(previous),next=owned(desired);
            if(!SceneTable.entries(scenes).entrySet().containsAll(next.entrySet()))
                return "STOP:精确请求与应用上限不一致";
            before=port.readExact();
            Rows rows=new Rows(before);
            if(!desired.isEmpty()&&!desired.equals(desired(previous,SceneTable.encode(next),before)))
                return "STOP:精确请求表已变化，请重试";
            for(String pkg:next.keySet()){
                Integer n=rows.rates.get(pkg);
                if(n!=null&&!n.equals(old.get(pkg)))
                    return "STOP:已有其他来源的精确请求，请先撤销原记录\n"+pkg;
            }
            if(next.isEmpty()&&Collections.disjoint(rows.rates.entrySet(),old.entrySet()))return apply.run();
            after=rows.merge(old,Collections.emptyMap(),next,(previous.isEmpty()?desired:previous).startsWith("E|"));
            if(!before.equals(after))replace(before,after);
            result=apply.run();
            if("OK".equals(result))return result;
        }catch(Exception e){result="STOP:精确请求表不可用或已变化，请检查后重试";}
        if(after==null||after.equals(before))return result;
        try{
            String now=port.readExact();
            if(now.equals(before))return result;
            replace(after,before);
            return result;
        }catch(Exception e){return "KEEP:精确请求回滚未完成，请恢复原设置";}
    }
    String clear(String previous,String pending){
        if(previous.isEmpty()&&pending.isEmpty())return "OK";
        try{
            String raw=port.readExact();
            Rows rows=new Rows(raw);
            Map<String,Integer> old=owned(previous),next=owned(pending);
            if(Collections.disjoint(rows.rates.entrySet(),old.entrySet())&&
                    Collections.disjoint(rows.rates.entrySet(),next.entrySet()))return "OK";
            String clean=rows.merge(old,next,Collections.emptyMap(),(previous.isEmpty()?pending:previous).startsWith("E|"));
            replace(raw,clean);
            return "OK";
        }catch(Exception e){return "精确请求未完全撤销，备份已保留，请重试恢复";}
    }
}
