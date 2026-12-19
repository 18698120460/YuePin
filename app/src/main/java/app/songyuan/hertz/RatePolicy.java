package app.songyuan.hertz;

import java.util.Arrays;
import java.util.regex.*;

final class RatePolicy {
    static final String[] KEYS = {"external_display_connected", "user_refresh_rate",
        "peak_refresh_rate","miui_refresh_rate","min_refresh_rate","is_smart_fps",
        "thermal_limit_refresh_rate","low_power","video_iris_status","plugin_refresh_rate","user_refresh_rate"};
    static final String[] NS = {"system","secure","system","secure","system","system","system","global","system","system","system"};
    static final int VIDEO_KEY=8, PLUGIN_KEY=9, FALLBACK_KEY=10;
    static final int DIRECT=0, VIDEO=1, EXTERNAL=2, NATIVE=3;
    static final int NO_MIRIM=-1;
    static boolean canUseFlags(int flags,int mode){return flags!=NO_MIRIM||mode==DIRECT;}
    private boolean flagsMatch(int mode)throws Exception{
        int flags=shell.mirim();
        return flags==NO_MIRIM?mode==DIRECT:flags==NativeDynamic.flagsFor(mode);
    }
    static final String[] MODES={"旧版直写","视频状态","模拟外屏","原生动态"};
    static int effective(int hz,int mode){return hz>120?mode:DIRECT;}
    static boolean matches(String[] state,int cap,int mode,boolean transitions){
        return state!=null&&state.length==KEYS.length&&
            (mode==NATIVE?("null".equals(state[1])&&Integer.toString(cap).equals(state[FALLBACK_KEY])):value(state[1])==cap)&&
            value(state[2])==cap&&(transitions?pluginAt(state[PLUGIN_KEY],cap):value(state[3])==cap)&&idle(state[5])&&
            (mode==EXTERNAL?"1".equals(state[0]):idle(state[0]))&&
            (mode==VIDEO?"1".equals(state[VIDEO_KEY]):idle(state[VIDEO_KEY]));
    }
    static boolean idle(String s){return "0".equals(s)||"null".equals(s);}
    static boolean pluginIdle(String s){return idle(s)||"-1".equals(s);}
    static boolean pluginTarget(int hz){return hz>60&&validRate(hz);}
    static boolean pluginAt(String s,int hz){return pluginTarget(hz)&&Integer.toString(hz).equals(s);}
    private static boolean safePlugin(String s,int previous,int pending){
        return pluginIdle(s)||pluginAt(s,previous)||pluginAt(s,pending);
    }
    private static final String OCCUPIED="系统正在使用插件上限，请先退出抖音或视频播放后重试";
    static String transitionProblem(boolean enabled,int target,String current,int previous,String backup){
        if(!enabled&&previous==0)return null;
        if(enabled&&!pluginTarget(target))return "过渡动画高刷需要选择 90 Hz 或更高档位";
        if(previous!=0&&(!pluginTarget(previous)||!pluginIdle(backup)))return "插件备份无效，请保留应用数据";
        return safePlugin(current,previous,0)?null:OCCUPIED;
    }
    static int flags(String dump) throws java.io.IOException {
        String[] labels={"frameInsertingForVideo","externalDisplayConnected"};
        int result=0;
        for(int i=0;i<labels.length;i++){
            Matcher m=Pattern.compile("(?m)^\\s*"+labels[i]+": *(true|false)\\s*$").matcher(dump);
            if(!m.find())throw new java.io.IOException("Missing MiRIM state");
            if("true".equals(m.group(1)))result|=1<<i;
        }
        return result;
    }
    static final int[] RATES = {60,90,120,144,165,185};
    interface Port extends Switching.Port {
        String[] read() throws Exception;
        String plugin() throws Exception;
        void write(int key,String value) throws Exception;
        boolean supported(int target) throws Exception;
        int mirim() throws Exception;
        boolean nativePolicy(int user) throws Exception;
        void settle() throws Exception;
    }
    private final Port shell;
    RatePolicy(Port p){ shell=p; }

    static boolean validRate(int hz) { for(int i:RATES) if (i==hz) return true; return false; }
    static boolean number(String s) {
        return s!=null && (s.equals("null")||s.matches("[0-9]{1,3}(\\.0{1,6})?"));
    }
    static int value(String s){ return number(s)&&!"null".equals(s)?Math.round(Float.parseFloat(s)):-1; }
    static boolean validBackup(String[] s){
        if(s==null||(s.length!=VIDEO_KEY&&s.length!=VIDEO_KEY+1)||!idle(s[0])) return false;
        if(s.length>VIDEO_KEY&&!idle(s[VIDEO_KEY]))return false;
        for(String n:s) if(!number(n)) return false;
        return true;
    }
    // before_v1 remains an eight-field backup. Only append a separately saved
    // video flag when we actually own it or are about to enter video mode.
    static String[] baseline(String[] legacy,String video){
        if(!validBackup(legacy)||legacy.length!=VIDEO_KEY)return null;
        if(video==null)return legacy;
        if(!idle(video))return null;
        String[] all=Arrays.copyOf(legacy,VIDEO_KEY+1);
        all[VIDEO_KEY]=video;
        return all;
    }
    static String reason(String[] state,boolean managed,int target,int mode,boolean ownsVideo){
        if(state==null||state.length!=KEYS.length)return "读取设置失败";
        if(!validRate(target)) return "不支持此档位";
        if(mode<DIRECT||mode>=MODES.length)return "不支持此方案";
        if(!managed && !idle(state[0])) return "检测到外屏标记，请先断开投屏或还原之前的 ADB 设置";
        if(!idle(state[VIDEO_KEY])&&!(ownsVideo&&"1".equals(state[VIDEO_KEY])))
            return "视频插帧状态已被占用，请先退出视频播放";
        if(!idle(state[5])) return "请先在系统刷新率设置中选择「自定义」和最高档位";
        if("null".equals(state[5])&&"null".equals(state[1])&&"null".equals(state[3])&&"null".equals(state[FALLBACK_KEY]))
            return "未读到小米刷新率设置，请先在系统中选择自定义刷新率";
        if(value(state[6])>0||value(state[7])>0) return "温控或省电限制生效中，请稍后重试";
        if(value(state[4])>60) return "系统最低刷新率超过 60 Hz，请先取消锁帧";
        return null;
    }
    static int panel(String dump){
        Matcher m=Pattern.compile("(?m)^\\s*activeMode=\\{[^\\r\\n]*?vsyncRate=([0-9.]+) Hz").matcher(dump);
        return m.find()?Math.round(Float.parseFloat(m.group(1))):0;
    }
    private boolean restoreAll(String[] original,String pluginValue,int previous,int pending,String switchBase,
                               String fallback,boolean resumeNative) {
        boolean done=true;
        if(switchBase!=null)try{Switching.set(shell,switchBase);}catch(Exception e){done=false;}
        boolean video=original.length>VIDEO_KEY;
        if(video)try{shell.write(VIDEO_KEY,original[VIDEO_KEY]);}catch(Exception e){done=false;}
        try {shell.write(0,original[0]);} catch(Exception ex){done=false;}
        // A rollback to native mode has to restore MiRIM's in-memory state as well as the keys.
        if(resumeNative){
            try{NativeDynamic.enter(shell,fallback);}catch(Exception e){done=false;}
        }else{
            if(fallback!=null&&"null".equals(original[1]))
                try{shell.write(FALLBACK_KEY,fallback);}catch(Exception e){done=false;}
            try{shell.write(1,original[1]);}catch(Exception e){done=false;}
            if(fallback!=null&&!"null".equals(original[1]))
                try{shell.write(FALLBACK_KEY,fallback);}catch(Exception e){done=false;}
        }
        for (int i=2;i<4;i++) {
            try {shell.write(i,original[i]);} catch(Exception ex){done=false;}
        }
        if(pluginValue!=null)try{
            String current=shell.plugin();
            if(!safePlugin(current,previous,pending))done=false;
            else if(!pluginValue.equals(current))shell.write(PLUGIN_KEY,pluginValue);
        }catch(Exception ex){done=false;}
        try {
            shell.settle();
            String[] after=shell.read();
            if(switchBase!=null&&!switchBase.equals(shell.switching()))done=false;
            if(fallback!=null&&!fallback.equals(after[FALLBACK_KEY]))done=false;
            if(resumeNative&&!shell.nativePolicy(0))done=false;
            if(pluginValue!=null&&!pluginValue.equals(after[PLUGIN_KEY]))done=false;
            // MIUI can change its scene vote as soon as the foreground window changes.
            for(int i=0;i<3;i++) if(value(after[i])!=value(original[i])) done=false;
            int vote=value(after[3]);
            if(vote!=value(original[3]) && vote!=60 && vote!=value(original[1])) done=false;
            int flags=shell.mirim();
            if(flags==NO_MIRIM)return done&&(!video||original[VIDEO_KEY].equals(after[VIDEO_KEY]));
            if(video&&(!original[VIDEO_KEY].equals(after[VIDEO_KEY])||
                    ((flags&VIDEO)!=0)!="1".equals(original[VIDEO_KEY])))return false;
            return done && ((flags&EXTERNAL)!=0)=="1".equals(original[0]);
        }catch(Exception ex){return false;}
    }
    String restore(String[] original,String pluginBase,int previous,int pending){
        return restore(original,pluginBase,previous,pending,null);
    }
    String restore(String[] original,String pluginBase,int previous,int pending,String switchBase){
        return restore(original,pluginBase,previous,pending,switchBase,null);
    }
    String restore(String[] original,String pluginBase,int previous,int pending,String switchBase,String fallbackBase){
        if(fallbackBase!=null&&!NativeDynamic.validBase(fallbackBase))return "旧版用户值备份异常，请保留应用数据";
        if(switchBase!=null&&!Switching.valid(switchBase))return "切档备份异常，请保留应用数据";
        if(!validBackup(original)||(pluginBase!=null&&(!pluginIdle(pluginBase)||
                (!pluginTarget(previous)&&!pluginTarget(pending)))))return "备份无效，请勿清除应用数据";
        if(pluginBase!=null)try{
            if(!safePlugin(shell.plugin(),previous,pending))return OCCUPIED;
        }catch(Exception e){return "无法读取插件上限，备份仍保留";}
        return restoreAll(original,pluginBase,previous,pending,switchBase,fallbackBase,false)?"OK":"未能确认全部还原，备份仍保留。请检查 Shizuku 后重试";
    }
    String apply(int target,String[] original,boolean managed,int selected,boolean ownsVideo,
                 boolean transitions,String pluginBase,int previous){
        return apply(target,original,managed,selected,ownsVideo,transitions,pluginBase,previous,false,null,false);
    }
    String apply(int target,String[] original,boolean managed,int selected,boolean ownsVideo,
                 boolean transitions,String pluginBase,int previous,boolean fixed,String switchBase,boolean ownsSwitch){
        return apply(target,original,managed,selected,ownsVideo,transitions,pluginBase,previous,fixed,switchBase,ownsSwitch,null,false);
    }
    String apply(int target,String[] original,boolean managed,int selected,boolean ownsVideo,
                 boolean transitions,String pluginBase,int previous,boolean fixed,String switchBase,boolean ownsSwitch,
                 String fallbackBase,boolean ownsFallback){
        String[] before;
        String switchBefore=null;
        boolean touchSwitch=fixed||ownsSwitch;
        if((touchSwitch?!Switching.valid(switchBase):switchBase!=null)||(!managed&&ownsSwitch))
            return "STOP:切档备份无效，请重新读取";
        int mode=effective(target,selected);
        boolean nativeMode=mode==NATIVE;
        boolean touchFallback=nativeMode||ownsFallback;
        if((touchFallback?!NativeDynamic.validBase(fallbackBase):fallbackBase!=null)||(!managed&&ownsFallback))
            return "STOP:旧版用户值备份无效";
        boolean resumeNative=false;
        boolean touchVideo=mode==VIDEO||ownsVideo;
        boolean touchPlugin=transitions||previous!=0;
        if(!validBackup(original)||touchVideo!=(original.length>VIDEO_KEY)||(!managed&&(ownsVideo||previous!=0))||
                (transitions&&!pluginTarget(target))||(previous!=0&&!pluginTarget(previous))||
                (touchPlugin?!pluginIdle(pluginBase):pluginBase!=null))
            return "STOP:备份无效";
        try {
            before=shell.read();
            String why=reason(before,managed,target,selected,ownsVideo);
            if(why!=null) return "STOP:"+why;
            if(touchPlugin&&!safePlugin(before[PLUGIN_KEY],previous,0))return "STOP:"+OCCUPIED;
            if(transitions&&previous==0&&!pluginBase.equals(before[PLUGIN_KEY]))return "STOP:插件上限已变化，请重试";
            if(mode==VIDEO&&!ownsVideo&&!original[VIDEO_KEY].equals(before[VIDEO_KEY]))
                return "STOP:视频状态已变化，请重试";
            if(!managed && !Arrays.equals(Arrays.copyOf(before,3),Arrays.copyOf(original,3)))
                return "STOP:设置已变化，请刷新后重试";
            if(!shell.supported(target)) return "STOP:未能确认内屏支持 "+target+" Hz，请重新读取";
            if(touchFallback){
                if(!NativeDynamic.validBase(before[FALLBACK_KEY])||(!ownsFallback&&!fallbackBase.equals(before[FALLBACK_KEY])))
                    return "STOP:旧版用户值已变化，请重新读取";
                resumeNative=ownsFallback&&"null".equals(before[1])&&value(before[FALLBACK_KEY])>120
                        &&validRate(value(before[FALLBACK_KEY]))&&shell.nativePolicy(0);
            }
            if(touchSwitch){
                switchBefore=shell.switching();
                if(!Switching.valid(switchBefore)||(!ownsSwitch&&!switchBase.equals(switchBefore)))
                    return "STOP:系统切档方式已变化，请重新读取";
            }
        }catch(Exception ex){return "STOP:读取屏幕模式失败，未修改设置";}
        boolean wrotePlugin=false,touchedSwitch=false;
        try {
            String ext=mode==EXTERNAL?"1":original[0];
            String video=mode==VIDEO?"1":ownsVideo?original[VIDEO_KEY]:before[VIDEO_KEY];
            if(ownsVideo&&mode!=VIDEO&&!video.equals(before[VIDEO_KEY]))shell.write(VIDEO_KEY,video);
            if(!ext.equals(before[0])) shell.write(0,ext);
            if(mode==VIDEO&&!video.equals(before[VIDEO_KEY]))shell.write(VIDEO_KEY,video);
            shell.settle();
            if(!flagsMatch(mode))throw new Exception("MiRIM 状态不符");
            if(nativeMode){
                if(!resumeNative||!Integer.toString(target).equals(before[FALLBACK_KEY]))
                    NativeDynamic.enter(shell,Integer.toString(target));
            }else{
                shell.write(1,Integer.toString(target));
                if(ownsFallback)shell.write(FALLBACK_KEY,fallbackBase);
            }
            for(int i=2;i<4;i++) shell.write(i,""+target);
            // The display director clips this value against the current user cap.
            String desired=transitions?String.valueOf(target):pluginBase;
            if(touchPlugin){
                String current=shell.plugin();
                if(!current.equals(before[PLUGIN_KEY]))throw new Exception("插件上限已变化");
                if(!desired.equals(current)){
                    wrotePlugin=true;
                    shell.write(PLUGIN_KEY,desired);
                }
            }
            if(touchSwitch){
                touchedSwitch=true;
                Switching.set(shell,fixed?Switching.FIXED:switchBase);
                if(fixed)Switching.verify(shell,target);
            }
            shell.settle();
            String[] now=shell.read();
            if(touchSwitch&&!(fixed?Switching.FIXED:switchBase).equals(shell.switching()))
                throw new Exception("系统切档方式已变化");
            if(!matches(now,target,mode,transitions)||!flagsMatch(mode)||
                (nativeMode&&!shell.nativePolicy(0))||(!nativeMode&&ownsFallback&&!fallbackBase.equals(now[FALLBACK_KEY]))||
                (touchPlugin&&!desired.equals(now[PLUGIN_KEY]))||value(now[6])>0||value(now[7])>0)
                throw new Exception("系统未保留所选档位");
            return "OK";
        }catch(Exception e){
            if(restoreAll(Arrays.copyOf(before,touchVideo?VIDEO_KEY+1:VIDEO_KEY),
                    wrotePlugin?before[PLUGIN_KEY]:null,previous,transitions?target:0,touchedSwitch?switchBefore:null,
                    touchFallback?before[FALLBACK_KEY]:null,resumeNative)){
                if(fixed&&touchedSwitch)return "BACK:未能确认固定 "+target+" Hz，已回到操作前的设置";
                return nativeMode?"BACK:未能确认原生动态，已回到操作前的设置":"BACK:切换未生效，已回到操作前的设置";
            }
            return "KEEP:切换中断，请点「恢复原设置」重试";
        }
    }
}
