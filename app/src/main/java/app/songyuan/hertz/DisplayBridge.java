package app.songyuan.hertz;

import android.os.Build;
import android.os.IBinder;
import android.os.Parcel;
import android.view.Display;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

public final class DisplayBridge extends IDisplayBridge.Stub implements RatePolicy.Port, SceneTable.Port, ExactTable.Port {
    private final ExactTable exact=new ExactTable(this);
    private static final String EXACT_KEY="ext_force_refresh_rate_list";
    private final SceneTable scenes=new SceneTable(this);
    private final RatePolicy policy=new RatePolicy(this);
    public DisplayBridge() {}
    @Override public synchronized void destroy(){System.exit(0);}

    // All executable names, setting names and argument shapes are fixed here.
    private static String run(String... argv) throws Exception {
        Process p=new ProcessBuilder(argv).redirectErrorStream(true).start();
        FutureTask<String> output=new FutureTask<>(()->{
            try(InputStream in=p.getInputStream(); ByteArrayOutputStream buf=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];
                int len;
                while((len=in.read(b))!=-1){
                    if(buf.size()+len>4*1024*1024) throw new IOException();
                    buf.write(b,0,len);
                }
                return new String(buf.toByteArray(),StandardCharsets.UTF_8).trim();
            }
        });
        new Thread(output,"display-read").start();
        try {
            if(!p.waitFor(4,TimeUnit.SECONDS)) throw new IOException("Timeout");
            String s=output.get(2,TimeUnit.SECONDS);
            if(p.exitValue()!=0 || s.contains("Permission Denial")||s.contains("SecurityException"))throw new IOException();
            return s;
        }finally{p.destroy();output.cancel(true);}
    }
    @Override public String[] read() throws Exception {
        String[] out=new String[RatePolicy.KEYS.length];
        for(int i=0;i<out.length;i++){
            out[i]=readKey(i);
        }
        return out;
    }
    private String readKey(int i) throws Exception {
        String value=run("/system/bin/settings","get",RatePolicy.NS[i],RatePolicy.KEYS[i]);
        if(!RatePolicy.number(value)&&!((i==RatePolicy.PLUGIN_KEY||i==RatePolicy.FALLBACK_KEY)&&"-1".equals(value)))throw new IOException("Read failed");
        return value;
    }
    @Override public String plugin() throws Exception {return readKey(RatePolicy.PLUGIN_KEY);}
    @Override public void write(int index,String s) throws Exception {
        if(index==RatePolicy.FALLBACK_KEY){
            if(!NativeDynamic.validBase(s))throw new IllegalArgumentException();
        }else if(index==RatePolicy.PLUGIN_KEY){
            if(!RatePolicy.pluginIdle(s)&&!RatePolicy.pluginTarget(RatePolicy.value(s)))
                throw new IllegalArgumentException();
        }else if(index<0||(index>=4&&index!=RatePolicy.VIDEO_KEY)||!RatePolicy.number(s))throw new IllegalArgumentException();
        if("null".equals(s)) run("/system/bin/settings","delete",RatePolicy.NS[index],RatePolicy.KEYS[index]);
        else run("/system/bin/settings","put",RatePolicy.NS[index],RatePolicy.KEYS[index],s);
    }
    @Override public synchronized int[] panelRates(){
        try{
            int[] rates=Compatibility.parseModes(run("/system/bin/cmd","display","get-supported-modes","0"));
            if(rates!=null)return rates;
        }catch(Exception ignored){}
        // Older Android releases lack the shell command. Query the default display as shell.
        try{
            Class<?> api=Class.forName("android.hardware.display.DisplayManagerGlobal");
            Object manager=api.getMethod("getInstance").invoke(null);
            Display screen=(Display)api.getMethod("getRealDisplay",int.class).invoke(manager,Display.DEFAULT_DISPLAY);
            Display.Mode[] modes=screen.getSupportedModes();
            float[] rates=new float[modes.length];
            for(int i=0;i<modes.length;i++)rates[i]=modes[i].getRefreshRate();
            return Compatibility.modes(rates);
        }catch(Exception unavailable){return null;}
    }
    @Override public boolean supported(int hz){
        return Compatibility.has(panelRates(),hz);
    }
    @Override public int mirim() throws Exception {
        String s;
        try{s=run("/system/bin/dumpsys","scenariorecognition");}
        catch(IOException error){
            if(run("/system/bin/service","check","scenariorecognition").contains("not found"))
                return RatePolicy.NO_MIRIM;
            throw error;
        }
        if(s.contains("Can't find service: scenariorecognition"))return RatePolicy.NO_MIRIM;
        return RatePolicy.flags(s);
    }
    @Override public boolean nativePolicy(int user)throws Exception {
        return NativeDynamic.confirmed(run("/system/bin/dumpsys","scenariorecognition"),user);
    }
    @Override public synchronized boolean nativeActive(){
        try{return nativePolicy(0);}catch(Exception e){return false;}
    }
    @Override public void settle() throws Exception {Thread.sleep(400);}
    private static final String SWITCH_KEY="match_content_frame_rate";
    @Override public String switching() throws Exception {
        return Switching.snapshot(run("/system/bin/settings","get","secure",SWITCH_KEY),
                run("/system/bin/dumpsys","display"));
    }
    @Override public synchronized String switchingState(){
        try{return switching();}catch(Exception e){return null;}
    }
    @Override public void writeSwitch(String value) throws Exception {
        if(!Switching.validKey(value))throw new IllegalArgumentException();
        if("null".equals(value))run("/system/bin/settings","delete","secure",SWITCH_KEY);
        else run("/system/bin/settings","put","secure",SWITCH_KEY,value);
    }
    @Override public String displayModes() throws Exception {
        return run("/system/bin/dumpsys","SurfaceFlinger","--displays");
    }
    @Override public synchronized String[] snapshot(){
        try{return read();} catch(Exception e){return null;}
    }
    private IBinder display;
    private IBinder displayService() throws Exception {
        if(display==null||!display.pingBinder()){
            display=(IBinder)Class.forName("android.os.ServiceManager")
                .getMethod("getService",String.class).invoke(null,"display");
        }
        if(display==null||!"android.hardware.display.IDisplayManager".equals(display.getInterfaceDescriptor()))
            throw new IOException("Display service missing");
        return display;
    }
    @Override public String current() throws Exception {
        displayService();
        return SceneTable.snapshot(run("/system/bin/settings","get","global","boot_count"),
                run("/system/bin/dumpsys","display"));
    }
    @Override public synchronized String sceneState(){
        try{return current();}catch(Exception e){return null;}
    }
    @Override public String readExact() throws Exception {
        String raw=run("/system/bin/settings","get","system",EXACT_KEY);
        ExactTable.live(raw);
        return raw;
    }
    @Override public synchronized String exactState(){
        try{return readExact();}catch(Exception e){return null;}
    }
    @Override public void writeExact(String value)throws Exception {
        ExactTable.live(value);
        if("null".equals(value))run("/system/bin/settings","delete","system",EXACT_KEY);
        else run("/system/bin/settings","put","system",EXACT_KEY,value);
    }
    private String userRate()throws Exception {
        String secure=readKey(1);
        return "null".equals(secure)?readKey(RatePolicy.FALLBACK_KEY):secure;
    }
    @Override public synchronized String[] appPolicies(){
        try{
            String rate=userRate();
            String dump=run("/system/bin/dumpsys","activity","service",
                "com.miui.powerkeeper/.statemachine.PowerStateMachineService");
            if(!rate.equals(userRate()))return null;
            boolean decoderOnly=run("/system/bin/getprop","ro.vendor.video.decode.only").matches("(?i)1|true|y|yes|on");
            return new String[]{AppPolicy.extract(dump),rate,Boolean.toString(decoderOnly)};
        }catch(Exception e){return null;}
    }
    @Override public void setScene(String name,int hz) throws Exception {
        if(!SceneTable.validName(name)||(hz!=-1&&!RatePolicy.validRate(hz)))throw new IllegalArgumentException();
        IBinder d=displayService();
        Parcel p=Parcel.obtain(),r=Parcel.obtain();
        try{
            p.writeInterfaceToken("android.view.android.hardware.display.IDisplayManager");
            p.writeString(name);p.writeInt(hz);
            if(!d.transact(16777208,p,r,0))throw new IOException("Scene request rejected");
            if(r.dataAvail()>0)r.readException();
        }finally{p.recycle();r.recycle();}
    }
    @Override public synchronized String applyRate(int hz,String[] baseline,boolean managed,int mode,boolean ownsVideo,
                                      String pluginBase,int previousPlugin,String previous,String desired,
                                      boolean fixed,String switchBase,boolean ownsSwitch,String fallbackBase,boolean ownsFallback,
                                      String exactOld,String exactNext,boolean transitions){
        if(!Compatibility.xiaomi(Build.MANUFACTURER,Build.BRAND))
            return "STOP:仅支持小米、REDMI 和 POCO 设备";
        // Check before either per-app table can be changed, even when the UI has cached modes.
        try{
            String problem=Compatibility.problem(panelRates(),hz,mode,desired);
            if(problem!=null)return "STOP:"+problem;
            if(!RatePolicy.canUseFlags(mirim(),RatePolicy.effective(hz,mode)))
                return "STOP:系统缺少场景服务，请尝试旧版直写";
        }catch(Exception e){return "STOP:无法核对屏幕或场景状态，未修改设置";}
        if(!exactNext.isEmpty()){
            if(fixed||!ExactTable.canSwitch(ownsSwitch?switchBase:switchingState()))
                return "STOP:精确请求需要系统自动切档，请检查固定刷新率和系统切档方式";
        }
        return exact.change(exactOld,exactNext,desired,()->scenes.change(previous,desired,hz,
                ()->policy.apply(hz,baseline,managed,mode,ownsVideo,transitions,pluginBase,previousPlugin,
                        fixed,switchBase,ownsSwitch,fallbackBase,ownsFallback)));
    }
    @Override public synchronized String restore(String[] baseline,String pluginBase,int previousPlugin,int pendingPlugin,
                                                  String previous,String pending,String switchBase,String fallbackBase,
                                                  String exactOld,String exactPending){
        String result=policy.restore(baseline,pluginBase,previousPlugin,pendingPlugin,switchBase,fallbackBase);
        if(!"OK".equals(result))return result;
        String cleanup=exact.clear(exactOld,exactPending);
        String limits=scenes.clear(previous,pending);
        return "OK".equals(cleanup)?limits:cleanup;
    }
    @Override public synchronized int readPanel(){
        try{return RatePolicy.panel(displayModes());}
        catch(Exception e){return 0;}
    }
}
