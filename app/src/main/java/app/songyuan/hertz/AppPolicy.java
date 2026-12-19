package app.songyuan.hertz;

import java.util.*;

/** A snapshot of PowerKeeper's in-memory lists. No package is assumed to render at the selected cap. */
final class AppPolicy {
    private static final String[] FIELDS={"mTopApps=","mVideoApps(60):","mCustomApps=",
        "mPrivGames=","mDefaultGameApp(60):","mIsCustom=","mIsCustomFpsSwitch=",
        "mIsWhiteFpsList=","mHighestFpsSwitch="};
    private final Map<String,Integer> top,custom,games;
    private final Set<String> videos,defaultGames;
    final boolean customMode,customSupported,videoPolicy;
    final int user;
    private final boolean white,highest;

    // Only the refresh policy rows cross the Shizuku boundary, never the activity service log.
    static String extract(String dump){
        StringBuilder b=new StringBuilder();
        for(String line:dump.split("\\r?\\n")){
            String s=line.trim();
            for(String key:FIELDS)if(s.startsWith("fpsconfig "+key)){
                b.append(s.substring(10)).append('\n');break;
            }
        }
        return b.toString();
    }
    private static String field(String data,String field){
        String found=null;
        for(String s:data.split("\n"))if(s.startsWith(field)){
            if(found!=null)throw new IllegalArgumentException();
            found=s.substring(field.length()).trim();
        }
        if(found==null)throw new IllegalArgumentException();
        return found;
    }
    private static String group(String data,int i){
        String raw=field(data,FIELDS[i]);
        if(!raw.startsWith("{")||!raw.endsWith("}"))throw new IllegalArgumentException();
        return raw.substring(1,raw.length()-1);
    }
    private static Set<String> names(String data,int i){
        String raw=group(data,i);
        Set<String> out=new HashSet<>();
        if(!raw.isEmpty())for(String pkg:raw.split(",\\s*",-1)){
            if(!SceneTable.validName(pkg))throw new IllegalArgumentException();
            out.add(pkg);
        }
        return out;
    }
    private static boolean flag(String data,int i){
        String s=field(data,FIELDS[i]);
        if(!s.equals("true")&&!s.equals("false"))throw new IllegalArgumentException();
        return Boolean.parseBoolean(s);
    }
    private AppPolicy(String data,int user,boolean decoderOnly){
        top=SceneTable.parse(group(data,0));
        videos=names(data,1);
        custom=SceneTable.parse(group(data,2));
        games=SceneTable.parse(group(data,3));
        defaultGames=names(data,4);
        customMode=flag(data,5);
        customSupported=flag(data,6);
        white=flag(data,7);highest=flag(data,8);
        this.user=user;
        videoPolicy=!decoderOnly&&!customMode&&!white;
    }
    static AppPolicy read(String[] snapshot){
        if(snapshot==null||snapshot.length!=3||snapshot[0]==null)return null;
        try{
            int user=RatePolicy.value(snapshot[1]);
            if(!RatePolicy.validRate(user))return null;
            return new AppPolicy(snapshot[0],user,Boolean.parseBoolean(snapshot[2]));
        }catch(RuntimeException invalid){return null;}
    }
    boolean game(String pkg){return games.containsKey(pkg)||defaultGames.contains(pkg);}
    boolean video(String pkg){return videoPolicy&&videos.contains(pkg);}
    int rule(String pkg){
        if(video(pkg))return 60;
        if(games.containsKey(pkg))return games.get(pkg);
        if(defaultGames.contains(pkg))return 60;
        if(white||highest)return -1;
        return top.getOrDefault(pkg,0);
    }
    boolean limited(String pkg){return rule(pkg)==60;}
    String summary(String pkg){
        int n=rule(pkg);
        if(n<0)return "系统策略未知";
        if(n==0)return "系统未列限帧";
        return (game(pkg)?"游戏":video(pkg)?"视频":"系统")+" "+n+" Hz";
    }
    String customLabel(String pkg){
        if(game(pkg)||"com.android.camera".equals(pkg))return "单独管理";
        if(!customSupported)return "未知";
        if(!custom.containsKey(pkg))return "允许高刷";
        return custom.get(pkg)==60?"关闭高刷":"单独设置";
    }
    static String applied(String name,String live,String registered){
        if(live==null)return "登记未知";
        Integer n=SceneTable.entries(live).get(name);
        if(n==null)return SceneTable.entries(registered).containsKey(name)?"登记已失效":"未登记";
        boolean mine=n.equals(SceneTable.owned(registered,live).get(name));
        return (mine?"跃频 ":"其他 ")+n+" Hz";
    }
}
