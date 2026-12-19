package app.songyuan.hertz;

import android.app.Application;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.widget.Toast;
import java.util.concurrent.*;
import rikka.shizuku.Shizuku;

public final class PhoneApp extends Application {
    final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile IDisplayBridge bridge;
    private Shizuku.UserServiceArgs args;
    private SharedPreferences file;
    private static final String ORIGINAL="before_v1";
    private static final String VIDEO_BASE="video_before";
    private static final String SWITCH_BASE="switch_before";
    private static final String FALLBACK_BASE="system_user_before";
    boolean nativeActive;
    private static final String PLUGIN_BASE="plugin_before", PLUGIN_ACTIVE="plugin_active", PLUGIN_PENDING="plugin_pending";
    // Only 1.2 used plugin_active as the app-list switch. 1.9 keeps ownership independent.
    private static final String TRANSITION_HZ="transition_hz";
    private static final String SCENES="scene_active", PENDING="scene_pending", CHOICES="scene_choices";
    private static final String EXACT="exact_active", EXACT_PENDING="exact_pending", EXACT_CHOICES="exact_choices";
    String live,switchState,exactLive;
    boolean fixed(){return file.contains(SWITCH_BASE);}
    String registered(){return file.getString(SCENES,"");}
    String exactRegistered(){return file.getString(EXACT,"");}
    String choices(){
        String exact=file.getString(EXACT_CHOICES,"");
        return file.getString(CHOICES,SceneTable.DEFAULTS)+(exact.isEmpty()?"":"|"+exact);
    }
    boolean legacy(){return file.getInt(PLUGIN_ACTIVE,0)>0;}
    int transitionHz(){return file.getInt(TRANSITION_HZ,0);}
    boolean transitions(){return transitionHz()>0;}
    boolean transitionChanged(){
        return transitions()&&state!=null&&!RatePolicy.pluginAt(state[RatePolicy.PLUGIN_KEY],transitionHz());
    }
    private boolean binding;
    boolean busy;
    int panel,requested,mode;
    int[] rates;
    String alert;
    int checkTarget;
    String[] state;
    String hint="正在检查 Shizuku";
    Runnable observer;
    boolean saved(){return file.contains(ORIGINAL);}
    boolean unlocked(){return !registered().isEmpty()||legacy();}
    boolean interrupted(){return file.contains(PLUGIN_PENDING)||file.contains(PENDING)||file.contains(EXACT_PENDING);}
    String[] original(){return file.getString(ORIGINAL,"").split(",",-1);}
    int lastMode(){
        int m=file.getInt("mode",requested>120?RatePolicy.EXTERNAL:RatePolicy.VIDEO);
        return m>=0&&m<RatePolicy.MODES.length?m:RatePolicy.DIRECT;
    }
    String[] baseline(){return RatePolicy.baseline(original(),file.getString(VIDEO_BASE,null));}
    boolean ready(){return bridge!=null && bridge.asBinder().pingBinder();}
    boolean running(){return Shizuku.pingBinder();}
    boolean authorized(){
        try{return running() && Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED;}
        catch(Exception e){return false;}
    }
    private void notifyView(){ if(observer!=null)observer.run(); }
    void message(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private final ServiceConnection connection=new ServiceConnection(){
        @Override public void onServiceConnected(ComponentName name,IBinder binder){
            binding=false;
            bridge=IDisplayBridge.Stub.asInterface(binder);
            hint="已连接";
            refresh();
        }
        @Override public void onServiceDisconnected(ComponentName name){disconnect();}
    };
    private void disconnect(){
        bridge=null;binding=false;state=null;panel=0;rates=null;checkTarget=0;
        hint=running()?"连接中断，点按重试":"请先启动 Shizuku";
        notifyView();
    }
    @Override public void onCreate(){
        super.onCreate();
        file=getSharedPreferences("display",MODE_PRIVATE);
        requested=file.getInt("requested",0);
        mode=lastMode();
        args=new Shizuku.UserServiceArgs(new ComponentName(this,DisplayBridge.class))
                .processNameSuffix("display").daemon(false).debuggable(false).version(BuildConfig.VERSION_CODE);
        Shizuku.addBinderReceivedListenerSticky(()->ui.post(this::connect));
        Shizuku.addBinderDeadListener(()->ui.post(this::disconnect));
        Shizuku.addRequestPermissionResultListener((code,result)->ui.post(()->{
            if(code!=185)return;
            if(result==PackageManager.PERMISSION_GRANTED)connect();
            else {hint="未授权，请在 Shizuku 中允许跃频";notifyView();}
        }));
    }
    void connect(){
        if(busy||binding)return;
        if(!authorized()){
            bridge=null; panel=0; state=null;rates=null;checkTarget=0;
            hint=running()?"授权后才能读取和调整刷新率":"请先启动 Shizuku";
            notifyView();return;
        }
        if(ready()){refresh();return;}
        binding=true;
        hint="正在连接显示服务";
        notifyView();
        try{
            Shizuku.bindUserService(args,connection);
            ui.postDelayed(()->{
                if(binding){binding=false; hint="连接超时，点按重试";notifyView();}
            },7500);
        }catch(Exception e){disconnect();}
    }
    void authorize(){
        try{
            if(authorized()){connect();return;}
            if(running()&&!Shizuku.shouldShowRequestPermissionRationale()){
                Shizuku.requestPermission(185);return;
            }
            Intent manager=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
            if(manager!=null)startActivity(manager.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            else message("请安装并启动 Shizuku，再返回跃频。");
        }catch(Exception e){message("请打开 Shizuku，在已授权应用里允许跃频。");}
    }
    void refresh(){run(0,mode,false,"",false,false);}
    void change(int target,int choice,boolean unlock,String choices,boolean fixed,boolean transitions){
        run(target,choice,unlock,choices,fixed,transitions);
    }
    private void run(int target,int choice,boolean unlock,String choices,boolean fixed,boolean transitions){
        if(busy||!ready())return;
        busy=true;
        hint=target==0?"读取中":target<0?"正在恢复":"正在应用";
        notifyView();
        IDisplayBridge service=bridge;
        worker.execute(()->{
            String feedback="";
            String[] fresh=null; int actual=0;String table=null,switching=null,exactTable=null;
            boolean nativeOk=false,success=false;
            int[] modes=null;
            try{
                if(target==0)modes=service.panelRates();
                String existing=registered();
                String exactOld=exactRegistered();
                String pluginBase=file.getString(PLUGIN_BASE,null);
                String switchBase=file.getString(SWITCH_BASE,null);
                boolean ownsSwitch=switchBase!=null;
                String fallbackBase=file.getString(FALLBACK_BASE,null);
                boolean ownsFallback=fallbackBase!=null;
                int previous=file.getInt(TRANSITION_HZ,file.getInt(PLUGIN_ACTIVE,0));
                if(target<0){
                    if(!saved()) throw new IllegalStateException();
                    String result=service.restore(baseline(),pluginBase,previous,file.getInt(PLUGIN_PENDING,0),existing,file.getString(PENDING,""),switchBase,fallbackBase,
                            exactOld,file.getString(EXACT_PENDING,""));
                    if("OK".equals(result)){
                        if(!file.edit().remove(ORIGINAL).remove("requested").remove(VIDEO_BASE).remove("mode").remove(SWITCH_BASE)
                                .remove(FALLBACK_BASE).remove(PLUGIN_BASE).remove(PLUGIN_ACTIVE).remove(PLUGIN_PENDING).remove(SCENES).remove(PENDING)
                                .remove(EXACT).remove(EXACT_PENDING).remove(TRANSITION_HZ).commit())throw new IllegalStateException();
                        feedback="已恢复原设置";
                        success=true;
                    }else feedback=result;
                }else if(target>0){
                    boolean managed=saved();
                    boolean ownsVideo=file.contains(VIDEO_BASE);
                    int next=RatePolicy.effective(target,choice);
                    String[] snapshot=service.snapshot();
                    if(snapshot==null)throw new IllegalStateException();
                    String reason=RatePolicy.reason(snapshot,managed,target,choice,ownsVideo);
                    if(interrupted())reason="上次操作中断，请先恢复原设置";
                    if(reason==null)reason=RatePolicy.transitionProblem(transitions,target,snapshot[RatePolicy.PLUGIN_KEY],previous,pluginBase);
                    if(reason==null&&transitions&&previous==0)pluginBase=snapshot[RatePolicy.PLUGIN_KEY];
                    if(reason==null&&next==RatePolicy.NATIVE&&!ownsFallback){
                        fallbackBase=snapshot[RatePolicy.FALLBACK_KEY];
                        if(!NativeDynamic.validBase(fallbackBase))reason="无法备份旧版用户值，请重新读取";
                    }
                    if(reason==null&&fixed&&!ownsSwitch){
                        switchBase=service.switchingState();
                        if(!Switching.valid(switchBase))reason="无法确认系统切档方式，请重新读取";
                    }
                    AppRules rules=new AppRules(choices);
                    String desired="",exactNext="";
                    if(reason==null&&unlock)reason=rules.problem(target,fixed);
                    if(reason==null&&(unlock||!existing.isEmpty())){
                        String current=service.sceneState();
                        if(current==null)reason="系统应用表不可用，请检查 Shizuku。可关闭「解除应用限帧」后重试";
                        else if(unlock){
                            desired=SceneTable.desired(current,rules.limits(),target);
                            reason=SceneTable.conflict(existing,desired,current);
                            if(reason==null&&!rules.exact.isEmpty()){
                                String raw=service.exactState();
                                if(raw==null)reason="精确请求表不可用，请检查 Shizuku 和系统版本";
                                else exactNext=ExactTable.desired(exactOld,rules.requests(),raw);
                            }
                        }
                    }
                    if(reason!=null)feedback=reason;
                    else{
                        SharedPreferences.Editor backup=file.edit();
                        if(!managed){
                            String[] first=java.util.Arrays.copyOf(snapshot,RatePolicy.VIDEO_KEY);
                            if(!RatePolicy.validBackup(first))throw new IllegalStateException();
                            backup.putString(ORIGINAL,String.join(",",first));
                        }
                        if(!ownsVideo&&next==RatePolicy.VIDEO)backup.putString(VIDEO_BASE,snapshot[RatePolicy.VIDEO_KEY]);
                        if(fixed&&!ownsSwitch)backup.putString(SWITCH_BASE,switchBase);
                        if(next==RatePolicy.NATIVE&&!ownsFallback)backup.putString(FALLBACK_BASE,fallbackBase);
                        if(unlock||!existing.isEmpty()||fixed||ownsSwitch||next==RatePolicy.NATIVE||ownsFallback)
                            backup.putString(PENDING,desired);
                        if(transitions&&previous==0)backup.putString(PLUGIN_BASE,pluginBase);
                        if(transitions||previous!=0)backup.putInt(PLUGIN_PENDING,transitions?target:0);
                        if(!exactNext.isEmpty()||!exactOld.isEmpty())backup.putString(EXACT_PENDING,exactNext);
                        if(!backup.commit()||baseline()==null)throw new IllegalStateException();
                        String result=service.applyRate(target,baseline(),managed,choice,ownsVideo,pluginBase,previous,existing,desired,
                                fixed,switchBase,ownsSwitch,fallbackBase,ownsFallback,exactOld,exactNext,transitions);
                        if("OK".equals(result)){
                            SharedPreferences.Editor finish=file.edit().putInt("requested",target).putInt("mode",choice).remove(PLUGIN_PENDING);
                            finish.remove(PLUGIN_ACTIVE).remove(PENDING).remove(EXACT_PENDING)
                                    .putString(CHOICES,rules.limits()).putString(EXACT_CHOICES,rules.requests());
                            if(transitions)finish.putInt(TRANSITION_HZ,target);
                            else finish.remove(TRANSITION_HZ).remove(PLUGIN_BASE);
                            if(exactNext.isEmpty())finish.remove(EXACT);else finish.putString(EXACT,exactNext);
                            if(unlock)finish.putString(SCENES,desired);else finish.remove(SCENES);
                            if(next!=RatePolicy.VIDEO)finish.remove(VIDEO_BASE);
                            if(!fixed)finish.remove(SWITCH_BASE);
                            if(next!=RatePolicy.NATIVE)finish.remove(FALLBACK_BASE);
                            if(!finish.commit())throw new IllegalStateException();
                            success=true;
                            feedback=(fixed?"已固定 "+target+" Hz":(ownsSwitch?"已恢复原切档方式，":"")+"已设置 "+target+" Hz 上限")+(unlock?"，已登记 "+SceneTable.entries(desired).size()+" 个应用":
                                    !existing.isEmpty()?"，已撤销应用设置":"")+
                                    (transitions?"，过渡动画高刷已开启":previous!=0?"，已还原插件上限":"");
                        }else{
                            if(result.startsWith("STOP:")||result.startsWith("BACK:")){
                                SharedPreferences.Editor undo=file.edit().remove(PLUGIN_PENDING).remove(PENDING).remove(EXACT_PENDING);
                                if(previous==0)undo.remove(PLUGIN_BASE);
                                if(!managed)undo.remove(ORIGINAL);
                                if(!ownsVideo)undo.remove(VIDEO_BASE);
                                if(!ownsSwitch)undo.remove(SWITCH_BASE);
                                if(!ownsFallback)undo.remove(FALLBACK_BASE);
                                if(!undo.commit())throw new IllegalStateException();
                            }
                            feedback=result.substring(result.indexOf(':')+1);
                        }
                    }
                }
                fresh=service.snapshot();
                table=service.sceneState();
                exactTable=service.exactState();
                switching=service.switchingState();
                if(file.contains(FALLBACK_BASE))nativeOk=service.nativeActive();
                actual=service.readPanel();
                if(target!=0)modes=service.panelRates();
                if(success&&target>0){
                    String warning=ApplyCheck.problem(fresh,target,RatePolicy.effective(target,choice),nativeOk,
                            transitions,fixed,switching,actual,registered(),table,exactRegistered(),exactTable);
                    if(warning!=null){
                        success=false;
                        feedback=warning+"原始备份仍保留，请重新读取或恢复原设置。";
                    }
                }
            }catch(Exception e){
                success=false;
                feedback=saved()?"连接异常，原始备份已保留，请重新连接后恢复":"读取失败，请重新连接 Shizuku";
            }
            String observed=table,observedSwitch=switching,observedExact=exactTable;String text=feedback; String[] data=fresh; int hz=actual;
            boolean nativeVerified=nativeOk;
            int[] detected=modes;
            boolean ok=success;
            ui.post(()->{
                busy=false;
                requested=file.getInt("requested",0);
                mode=lastMode();
                if(service==bridge){
                    state=data;panel=hz;live=observed;switchState=observedSwitch;nativeActive=nativeVerified;
                    exactLive=observedExact;
                    rates=detected;
                    hint=data==null?"读取失败，点按重试":"已连接";
                }
                if(target==0&&service==bridge&&data==null){
                    alert="未能读取系统刷新率设置。请确认 Shizuku 已授权，或检查此系统是否提供兼容的设置项。";
                }else if(target!=0){
                    checkTarget=ok&&!fixed&&target>60&&service==bridge?target:0;
                    if(!ok)alert=text;
                }
                if(!text.isEmpty()&&alert==null)message(text+(target>60&&checkTarget>0?"。可在主页滑动复测":""));
                notifyView();
            });
        });
    }
    interface AppInfo {void result(AppPolicy system,String table,String exact);}
    void appInfo(AppInfo callback){
        IDisplayBridge service=bridge;
        if(service==null){callback.result(null,null,null);return;}
        worker.execute(()->{
            AppPolicy policy=null;
            String table=null;
            try{policy=AppPolicy.read(service.appPolicies());}catch(Exception ignored){}
            try{table=service.sceneState();}catch(Exception ignored){}
            String raw=null;
            try{raw=service.exactState();}catch(Exception ignored){}
            String snapshot=table,exact=raw;
            AppPolicy system=policy;
            ui.post(()->{
                if(service!=bridge)callback.result(null,null,null);
                else callback.result(system,snapshot,exact);
            });
        });
    }
    interface Sample {void result(int hz);}
    void sample(Sample callback){
        IDisplayBridge service=bridge;
        if(service==null||busy){callback.result(0);return;}
        worker.execute(()->{
            int n;
            try{n=service.readPanel();}catch(Exception e){n=0;}
            int hz=n;
            ui.post(()->{if(service==bridge)panel=hz;callback.result(hz);});
        });
    }
}
