package app.songyuan.hertz;

import android.app.*;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.res.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import android.hardware.display.DisplayManager;
import java.util.*;

public final class MainActivity extends Activity {
    PhoneApp app;
    boolean dark,foreground;
    int bg,card,ink,muted,green,pale,soft,line;
    TextView link,read,caption,apply,restore,notice,saved,manage;
    Switch unlock,fixed,transitions;
    TextView fixedHint,transitionHint;
    String selection;
    boolean wasSaved;
    Dial dial;
    TextView[] choices=new TextView[6];
    TextView[] methods=new TextView[RatePolicy.MODES.length];
    int method;
    int selected=185,sequence;
    long until;
    int lowest,highest;
    ApplyCheck swipeCheck;
    long checkUntil,nextSample;
    float touchX,touchY;
    boolean sampling;
    String last="";
    int d(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout group(int direction){
        LinearLayout v=new LinearLayout(this);v.setOrientation(direction);
        v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    void place(LinearLayout parent, View v,int w,int h,int top,float weight) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(w>0?d(w):w,h>0?d(h):h,weight);
        lp.topMargin=d(top);parent.addView(v,lp);
    }
    void row(LinearLayout parent, View v,int h,int top){place(parent,v,-1,h,top,0);}
    TextView text(String s,int sp,int color,boolean bold){
        TextView t=new TextView(this);
        t.setText(s);t.setTextSize(sp);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL),Typeface.BOLD);
        return t;
    }
    GradientDrawable shape(int color,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(d(radius));return g;
    }
    void style(TextView t,int color,int fill,int radius){
        t.setTextColor(color);t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x2840b596),shape(fill,radius),null));
    }
    TextView button(String s,int size,int color,int fill,View.OnClickListener click){
        TextView t=text(s,size,color,true);t.setGravity(Gravity.CENTER);
        t.setMinHeight(d(44));t.setPadding(d(12),d(3),d(12),d(3));
        t.setOnClickListener(click);t.setFocusable(true);t.setFilterTouchesWhenObscured(true);
        style(t,color,fill,15);return t;
    }
    void enabled(TextView t,boolean yes){t.setEnabled(yes);t.setAlpha(yes?1f:.48f);}
    Switch toggle(String label,boolean checked){
        Switch v=new Switch(this);
        v.setText(label);v.setTextSize(16);v.setTextColor(ink);
        v.setTypeface(Typeface.DEFAULT_BOLD);v.setMinHeight(d(44));
        v.setFilterTouchesWhenObscured(true);v.setShowText(false);
        v.setChecked(checked);
        int[][] states={{android.R.attr.state_checked},{}};
        v.setThumbTintList(new ColorStateList(states,new int[]{green,muted}));
        v.setTrackTintList(new ColorStateList(states,new int[]{dark?0xff418875:0xff96d7c3,line}));
        return v;
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        app=(PhoneApp)getApplication();
        selected=b==null?(app.requested>0?app.requested:185):b.getInt("rate",185);
        method=b==null?app.mode:b.getInt("method",app.mode);
        wasSaved=app.saved();
        selection=b==null?app.choices():b.getString("selection",app.choices());
        dark=(getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        bg=dark?0xff0e1515:0xfff1f4f3;card=dark?0xff1c2626:Color.WHITE;
        ink=dark?0xffebf6f3:0xff132725;muted=dark?0xffadbfbb:0xff5c706c;
        green=dark?0xff76e9c4:0xff006b58;pale=dark?0xff194238:0xffd6f5e9;
        soft=dark?0xff273534:0xffeff3f2;line=dark?0xff30413e:0xffe1eae7;
        getWindow().setDecorFitsSystemWindows(false);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(bg);scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            Insets a=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(a.left,a.top,a.right,a.bottom);return insets;
        });
        LinearLayout root=group(1);root.setGravity(Gravity.TOP);
        int inset=Math.max(d(18),(getResources().getDisplayMetrics().widthPixels-d(510))/2);
        root.setPadding(inset,d(14),inset,d(18));scroll.addView(root);
        LinearLayout top=group(0);row(root,top,-2,0);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.mark);
        logo.setPadding(-d(8),-d(8),-d(8),-d(8));logo.setBackground(shape(0xff102825,13));
        place(top,logo,40,40,0,0);
        TextView name=text("跃频",25,ink,true);name.setPadding(d(11),0,0,0);place(top,name,0,-2,0,1);
        link=button("Shizuku",13,green,pale,v->{
            if(app.ready())details();else app.authorize();
        });place(top,link,-2,-2,0,0);

        LinearLayout panel=group(1);
        panel.setPadding(d(20),d(8),d(20),d(10));
        GradientDrawable hero=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff123d35,0xff102827,0xff101f21});
        hero.setCornerRadius(d(26));panel.setBackground(hero);
        row(root,panel,-2,9);
        LinearLayout bar=group(0);row(panel,bar,-2,0);
        place(bar,text("屏幕刷新率",15,0xffe4f5ef,true),0,-2,0,1);
        read=button("监测 15 秒",13,0xff8af4cb,0x124fdfae,v->monitor());
        place(bar,read,-2,-2,0,0);
        dial=new Dial(this);row(panel,dial,113,0);
        caption=text("",13,0xffc2dcd6,false);caption.setGravity(Gravity.CENTER);row(panel,caption,-2,3);
        LinearLayout config=group(1);config.setBackground(shape(card,24));config.setPadding(d(17),d(13),d(17),d(12));
        row(root,config,-2,9);
        LinearLayout title=group(0);row(config,title,-2,0);
        place(title,text("刷新率上限",18,ink,true),0,-2,0,1);
        saved=text("",12,green,false);place(title,saved,-2,-2,0,0);
        for(int i=0;i<2;i++){
            LinearLayout row=group(0);row(config,row,-2,i==0?12:8);
            for(int j=0;j<3;j++){
                int ix=i*3+j,hz=RatePolicy.RATES[ix];
                if(j>0)place(row,new Space(this),8,1,0,0);
                TextView t=button(hz+" Hz",16,ink,soft,v->{selected=hz;render();});
                t.setPadding(d(2),d(7),d(2),d(7));t.setMinHeight(d(47));
                choices[ix]=t;place(row,t,0,-2,0,1);
            }
        }
        View divider=new View(this);divider.setBackgroundColor(line);row(config,divider,1,12);
        row(config,text("高刷方案",16,ink,true),-2,10);
        int columns=getResources().getConfiguration().screenWidthDp>=365
                &&getResources().getConfiguration().fontScale<=1.15f?4:2;
        LinearLayout options=null;
        for(int k=0;k<methods.length;k++){
            int index=k;
            if(k%columns==0){
                options=group(0);row(config,options,-2,k==0?9:6);
            }else place(options,new Space(this),6,1,0,0);
            TextView m=button(RatePolicy.MODES[k],14,ink,soft,v->{method=index;render();});
            m.setPadding(d(2),d(4),d(2),d(4));m.setMinHeight(d(46));
            methods[k]=m;place(options,m,0,-2,0,1);
        }
        notice=text("",13,muted,false);notice.setLineSpacing(d(2),1);row(config,notice,-2,8);
        View rule=new View(this);rule.setBackgroundColor(line);row(config,rule,1,10);
        fixed=toggle("固定刷新率",b==null?app.fixed():b.getBoolean("fixed",app.fixed()));
        row(config,fixed,-2,1);
        fixedHint=text("",13,muted,false);row(config,fixedHint,-2,0);
        fixed.setOnCheckedChangeListener((v,checked)->render());
        View lineBeforeAnimation=new View(this);lineBeforeAnimation.setBackgroundColor(line);
        row(config,lineBeforeAnimation,1,9);
        transitions=toggle("过渡动画高刷",b==null?app.transitions():b.getBoolean("transitions",app.transitions()));
        row(config,transitions,-2,1);
        transitionHint=text("",13,muted,false);row(config,transitionHint,-2,0);
        transitions.setOnCheckedChangeListener((v,checked)->render());
        View split=new View(this);split.setBackgroundColor(line);row(config,split,1,9);
        unlock=toggle("解除应用限帧",b==null?app.unlocked():b.getBoolean("unlock",app.unlocked()));
        row(config,unlock,-2,1);
        manage=button("",13,green,soft,v->new AppPicker(this,selection,selected).show(next->{
            selection=next;
            unlock.setChecked(!next.isEmpty()&&selected>60);
            render();
        }));
        row(config,manage,-2,3);
        unlock.setOnCheckedChangeListener((v,checked)->render());
        apply=button("",17,dark?0xff082d23:Color.WHITE,green,v->{
            if(!app.ready()){app.authorize();return;}
            if(app.state==null){app.refresh();return;}
            confirm(false);
        });
        apply.setMinHeight(d(51));row(root,apply,-2,10);
        restore=button("恢复原设置",16,green,card,v->confirm(true));restore.setMinHeight(d(51));row(root,restore,-2,7);
        TextView info=button("设备信息与使用说明  ›",13,muted,Color.TRANSPARENT,v->details());
        row(root,info,-2,6);
        setContentView(scroll);
        render();
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        b.putInt("rate",selected);b.putInt("method",method);
        b.putBoolean("unlock",unlock.isChecked());b.putBoolean("fixed",fixed.isChecked());
        b.putBoolean("transitions",transitions.isChecked());b.putString("selection",selection);
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;app.observer=this::render;app.connect();render();
    }
    @Override protected void onPause(){foreground=false;sequence++;until=0;swipeCheck=null;app.observer=null;super.onPause();}
    boolean offered(int hz){return app.rates==null||Compatibility.has(app.rates,hz);}
    void warning(String heading,String message){
        Panel p=new Panel(this,heading,Build.MODEL+"  ·  "+Build.VERSION.INCREMENTAL,false);
        p.description(message);
        p.actions("重新读取",app::connect,"知道了",()->true);
        p.show();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(foreground&&swipeCheck!=null){
            long now=SystemClock.elapsedRealtime();
            if(now>=checkUntil||app.busy||!app.ready())swipeCheck=null;
            else if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                touchX=event.getX();touchY=event.getY();
            }else if(event.getActionMasked()==MotionEvent.ACTION_MOVE&&!sampling&&now>=nextSample&&
                     Math.hypot(event.getX()-touchX,event.getY()-touchY)>=d(24)){
                touchX=event.getX();touchY=event.getY();
                nextSample=now+250;
                sampling=true;
                ApplyCheck checking=swipeCheck;
                app.sample(hz->{
                    sampling=false;
                    if(checking!=swipeCheck||!foreground||app.busy||SystemClock.elapsedRealtime()>=checkUntil)return;
                    dial.setRate(hz);
                    String msg=checking.swipe(hz);
                    if(checking.complete())swipeCheck=null;
                    if(msg!=null)warning("滑动未测到目标档位",msg);
                });
            }
        }
        return super.dispatchTouchEvent(event);
    }
    void render(){
        boolean ready=app.ready(),loaded=ready&&app.state!=null,writing=app.busy,watch=until>0;
        if(writing||!ready)swipeCheck=null;
        if(!writing&&app.rates!=null&&app.rates.length>0&&!offered(selected))
            selected=app.rates[app.rates.length-1];
        if(foreground&&!writing&&app.alert!=null){
            String message=app.alert;app.alert=null;
            warning("请检查操作结果",message);
        }
        if(foreground&&loaded&&!writing&&app.checkTarget>0){
            swipeCheck=new ApplyCheck(app.checkTarget);app.checkTarget=0;
            checkUntil=SystemClock.elapsedRealtime()+15000;
        }
        boolean has=app.saved();
        boolean restored=wasSaved&&!has&&!writing;
        if(!writing)wasSaved=has;
        if(restored)fixed.setChecked(false);
        boolean available=RatePolicy.pluginTarget(selected);
        if(restored||!available)unlock.setChecked(false);
        if(restored||!available)transitions.setChecked(false);
        boolean active=app.unlocked();
        boolean changed=loaded&&active&&(!SceneTable.present(app.registered(),app.live)
                ||!ExactTable.present(app.exactRegistered(),app.exactLive));
        link.setText(ready?"●  Shizuku 已连接":app.running()?"Shizuku 授权":"启动 Shizuku");
        style(link,ready?green:ink,ready?pale:card,22);
        enabled(link,!writing);
        dial.setMax(app.rates!=null&&app.rates.length>0?app.rates[app.rates.length-1]:185);
        dial.setRate(loaded?app.panel:0);
        String state=app.hint;
        if(loaded&&!writing){
            int cap=RatePolicy.value(NativeDynamic.user(app.state));
            boolean locked=app.fixed()&&Switching.FIXED.equals(app.switchState);
            String max=cap>0?(locked?"固定 ":"上限 ")+cap+" Hz":"跟随系统";
            int applied=RatePolicy.effective(app.requested,app.mode);
            state=has?(app.requested==cap?(cap>120?RatePolicy.MODES[applied]:"常规策略"):"设置已变化"):"系统管理";
            state+=(active?"  ·  "+SceneTable.entries(app.registered()).size()+" 个应用":"")+"  ·  "+max;
            if(app.interrupted())state="上次操作中断，请先恢复原设置";
            else if(app.panel==0)state="面板读数暂不可用";
            else if(app.legacy())state="旧版插件策略  ·  确认应用后迁移";
            else if(app.transitionChanged())state="过渡动画高刷已被系统调整  ·  请检查插件上限";
            else if(has&&applied==RatePolicy.NATIVE&&(!app.nativeActive||!"null".equals(app.state[1])))
                state="原生动态未确认  ·  请重新应用";
            else if(app.fixed()&&!locked)state="切档状态有变化  ·  请重新读取";
            else if(locked&&app.panel!=app.requested)state="面板当前未达到固定目标 "+app.requested+" Hz";
            else if(active&&app.live==null)state="应用表读取失败  ·  "+max;
            else if(changed)state="应用记录有变化  ·  请重新应用";
            else if(!app.exactRegistered().isEmpty()&&!ExactTable.canSwitch(app.switchState))
                state="精确请求需要系统自动切档";
            else if(has&&app.requested==cap&&(!RatePolicy.matches(app.state,cap,applied,app.transitions())))
                state="系统已调整当前策略  ·  目标 "+cap+" Hz";
            else if(!last.isEmpty())state=last;
        }
        caption.setText(state);
        saved.setText(has?"已备份原设置":"");
        for(int i=0;i<choices.length;i++){
            boolean supported=offered(RatePolicy.RATES[i]);
            boolean chosen=supported&&RatePolicy.RATES[i]==selected;
            style(choices[i],chosen?(dark?0xff082d23:Color.WHITE):ink,chosen?green:soft,14);
            choices[i].setSelected(chosen);enabled(choices[i],supported&&!writing&&!watch);
        }
        for(int j=0;j<methods.length;j++){
            boolean chosen=selected>120&&j==method;
            style(methods[j],chosen?green:ink,chosen?pale:soft,13);
            methods[j].setSelected(chosen);
            enabled(methods[j],selected>120&&!writing&&!watch);
        }
        notice.setText(loaded&&app.rates==null?"未读到内屏档位，应用时将重新检查。":
                !offered(selected)?"未找到匹配的内屏档位，请重新读取。":
                selected<=120?"常规策略，应用时还原场景标记。":
                method==RatePolicy.NATIVE?"无需模拟外屏或视频，桌面滑动和切换应用可高刷。":
                method==RatePolicy.DIRECT?"不模拟场景，桌面滑动可能受限于 120 Hz。":
                method==RatePolicy.VIDEO?"桌面滑动可高刷，开启动画可能为 120 Hz。":
                "开启动画可高刷，投屏前请恢复原设置。");
        enabled(fixed,!writing&&!watch);
        AppRules rules=new AppRules(selection);
        int exact=rules.exact.size();
        fixedHint.setText(fixed.isChecked()&&unlock.isChecked()&&exact>0?"精确请求需要自动切档，请关闭固定刷新率。":
                fixed.isChecked()?"固定时，单独设置的 144 Hz 可能回落到 120 Hz。":
                app.fixed()?"应用后恢复原切档方式，保留所选上限。":"跟随系统切档，静止时可降频。");
        enabled(transitions,available&&!writing&&!watch);
        boolean changedPlugin=loaded&&app.transitionChanged();
        transitionHint.setTextColor(changedPlugin?(dark?0xffffbc80:0xff925016):muted);
        String animationStatus;
        if(!available)animationStatus=app.transitions()?"应用 60 Hz 后还原插件上限。":"选择 90 Hz 或更高档位后可用。";
        else if(!transitions.isChecked())animationStatus=app.transitions()?"应用后还原插件上限，保留其他选择。":"减少打开应用和切换页面时的降频。";
        else if(changedPlugin)animationStatus=RatePolicy.pluginIdle(app.state[RatePolicy.PLUGIN_KEY])?
                "系统已清空插件上限，重新应用可恢复。":"插件正被占用，请退出视频播放后再试。";
        else if(loaded&&app.transitionHz()==selected)animationStatus="全局插件上限 "+selected+" Hz，退出抖音后可能失效。";
        else animationStatus="应用后将全局插件上限设为 "+selected+" Hz。";
        transitionHint.setText(animationStatus);
        enabled(unlock,available&&!writing&&!watch);
        int count=rules.caps.size();
        String label=exact>0?"上限 "+(count-exact)+"  ·  精确 "+exact:
                selection.equals(SceneTable.DEFAULTS)?"哔哩哔哩、抖音":count+" 个应用";
        manage.setText(!available?"60 Hz 档将撤销应用设置":!unlock.isChecked()&&active?"应用后撤销登记  ·  管理名单  ›":
                "管理应用  ·  "+label+"  ›");
        enabled(manage,available&&!writing&&!watch);
        read.setText(watch?"停止监测":"监测 15 秒");
        enabled(read,loaded&&!writing);
        apply.setText(writing?app.hint+"…":!ready?(app.authorized()?"重连显示服务":app.running()?"授权 Shizuku":"打开 Shizuku"):
                !loaded?"重新读取": fixed.isChecked()?"应用固定 "+selected+" Hz":"应用 "+selected+" Hz 上限");
        enabled(apply,!writing&&!watch);
        enabled(restore,has&&!writing&&ready&&!watch);
    }
    String description(){
        if(selected<=120)return "使用常规策略，还原跃频修改的场景标记和旧版用户值。";
        if(method==RatePolicy.NATIVE)return "使用旧版用户值请求高刷，无需模拟视频或外屏。切换时可能短暂降至 60 Hz。系统设置页可能显示默认档，在那里改档后需重新应用。";
        if(method==RatePolicy.DIRECT)return "按旧版小爱方式写入，不模拟场景。当前系统桌面滑动仍可能限制在 120 Hz。";
        if(method==RatePolicy.VIDEO)return "模拟视频插帧状态，无需外屏。可能影响视频和动画策略，使用视频增强前请恢复。";
        return "模拟外屏连接，可能影响投屏、视频和显示效果。连接外屏前请先恢复。";
    }
    void confirm(boolean back){
        if(app.busy||!app.ready())return;
        swipeCheck=null;
        if(!back&&!offered(selected)){
            warning("没有可用档位","内屏未报告跃频支持的档位，未修改系统设置。");return;
        }
        if(getSystemService(DisplayManager.class).getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).length>0){
            warning("暂时无法操作","请先断开真实外屏或结束投屏");return;
        }
        int hz=selected;
        int choice=method;
        boolean enableApps=unlock.isChecked();
        boolean lock=fixed.isChecked();
        boolean animate=transitions.isChecked();
        String picked=selection;
        if(!back&&enableApps&&picked.isEmpty()){warning("未选择应用","请先在「管理应用」中选择应用");return;}
        AppRules rules=new AppRules(picked);
        int exact=enableApps?rules.exact.size():0;
        if(!back&&enableApps){
            String problem=rules.problem(hz,lock);
            if(problem!=null){warning("请调整应用设置",problem);return;}
        }
        Panel p=new Panel(this,back?"恢复原设置？":lock?"固定为 "+hz+" Hz？":"应用 "+hz+" Hz 上限？",
            back?"恢复首次应用前的设置":"确认后才会写入系统",false);
        LinearLayout info=p.card();
        if(back){
            p.field(info,"原始上限",rate(app.original()[1]),green);
            if(app.fixed())p.field(info,"切档方式","恢复原值",ink);
            if(app.transitions()||app.legacy())p.field(info,"插件上限","恢复原值",ink);
            if(RatePolicy.effective(app.requested,app.mode)==RatePolicy.NATIVE)
                p.field(info,"旧版用户值","恢复原值",ink);
            p.field(info,"撤销应用登记",SceneTable.entries(app.registered()).size()+" 个",ink);
            if(!app.exactRegistered().isEmpty())p.field(info,"其中精确请求",ExactTable.owned(app.exactRegistered()).size()+" 个",ink);
            p.description("将还原刷新率及跃频修改的场景标记。请先退出视频播放并断开投屏。");
        }else{
            p.field(info,"刷新率上限",hz+" Hz",green);
            p.field(info,"高刷方案",hz>120?RatePolicy.MODES[choice]:"常规策略",ink);
            p.field(info,"固定刷新率",lock?"开启":app.fixed()?"关闭并恢复原切档方式":"关闭",ink);
            p.field(info,"过渡动画高刷",animate?"全局 "+hz+" Hz":
                    app.transitions()||app.legacy()?"还原插件上限":"关闭",animate?green:ink);
            p.field(info,"应用登记",enableApps?"上限 "+(rules.caps.size()-exact)+" · 精确 "+exact:
                app.registered().isEmpty()?"未启用":"撤销已有登记",ink);
            p.description(description());
            if(RatePolicy.effective(app.requested,app.mode)==RatePolicy.NATIVE&&hz>120&&choice!=RatePolicy.NATIVE)
                p.description("将退出原生动态并还原旧版用户值。");
            if(lock)p.description("将关闭系统自动切档。静止时也会请求所选档位，可能增加耗电和发热。应用限帧、系统动画和温控仍可能改变实际档位。");
            if(exact>0)p.description("精确请求会同时登记上限和窗口请求。重新进入目标应用后检查，游戏实际帧率可能更低。");
            if(enableApps)p.description("重启后请重新应用。精确请求可能保留，卸载前请先恢复。");
            if(animate)p.description("全局插件上限也会影响名单外的应用。退出抖音后可能失效，跃频不会在后台补写。");
            p.description((lock?"":"高刷可能增加耗电。")+"卸载或清除数据前请先恢复。");
        }
        p.actions("取消",null,back?"恢复":"确认应用",()->{
            last="";app.change(back?-1:hz,choice,enableApps,picked,lock,animate);return true;
        });
        p.show();
    }
    String rate(String v){int n=RatePolicy.value(v);return n<=0?"系统默认":n+" Hz";}
    void details(){
        Panel p=new Panel(this,"设备与使用说明",Build.DEVICE+"   ·   Android "+Build.VERSION.RELEASE+"   ·   跃频 "+BuildConfig.VERSION_NAME,false);
        LinearLayout info=p.card();
        p.field(info,"系统版本",Build.VERSION.INCREMENTAL,ink);
        p.field(info,"可用档位",Compatibility.label(app.rates),green);
        if(app.state!=null){
            String[] s=app.state;
            p.field(info,"当前用户值",rate(NativeDynamic.user(s)),green);
            if(RatePolicy.effective(app.requested,app.mode)==RatePolicy.NATIVE){
                p.field(info,"旧版用户值",rate(s[RatePolicy.FALLBACK_KEY]),ink);
                p.field(info,"交互控制",app.nativeActive?"已退出":"未确认",ink);
            }
            p.field(info,"系统峰值",rate(s[2]),ink);
            p.field(info,"MIUI 场景值",rate(s[3]),ink);
            p.field(info,"系统切档方式",Switching.label(app.switchState),ink);
            p.field(info,"外屏标记",RatePolicy.idle(s[0])?"关闭":"开启",ink);
            p.field(info,"视频状态标记",RatePolicy.idle(s[8])?"关闭":"开启",ink);
            p.field(info,"插件上限",RatePolicy.pluginIdle(s[9])?"未启用":rate(s[9]),ink);
            if(app.transitions())p.field(info,"过渡动画高刷",app.transitionChanged()?"已被系统调整":app.transitionHz()+" Hz",ink);
        }
        if(app.saved())p.field(info,"原始上限",rate(app.original()[1]),ink);
        if(app.live!=null)p.field(info,"系统应用表",SceneTable.entries(app.live).size()+" 项",ink);
        row(p.body,text("原生动态",16,ink,true),-2,15);
        p.description("选择 144、165 或 185 Hz 可使用。不开固定时静止可降频，开启固定后会持续请求所选档位。切换方案时自动还原旧版用户值。系统重启或重新选档后请核对状态。");
        row(p.body,text("固定刷新率",16,ink,true),-2,15);
        p.description("可叠加任一方案。关闭并应用可恢复原切档方式，保留当前选择。系统会按场景选择基准档位，固定面板刷新率无法提高游戏引擎的帧率。");
        row(p.body,text("过渡动画高刷",16,ink,true),-2,15);
        p.description("按主页档位设置全局插件上限，减少窗口切换时的降频。可单独使用，也可叠加固定和应用名单。名单外应用也可能提高刷新率，耗电可能增加。");
        p.description("退出抖音后系统可能清空插件上限。回到跃频检查提示，需要时重新应用。关闭并应用可还原插件原值。");
        row(p.body,text("应用刷新率",16,ink,true),-2,15);
        p.description("跟随系统会撤销该应用的跃频登记。限制上限允许系统降档，也可跟随主页档位。精确请求同时登记上限和窗口请求，需要关闭固定刷新率。实际档位仍受系统策略影响。");
        p.description("点「完成」后回主页确认应用。关闭「解除应用限帧」再应用可撤销两种登记并保留选择。精确请求可能跨重启保留，重启后请重新应用或恢复。");
        p.description("视频状态下桌面滑动可高刷，开启动画仍可能降至 120 Hz。模拟外屏可能影响投屏。");
        row(p.body,text("使用与恢复",16,ink,true),-2,15);
        p.description("小米、REDMI 和 POCO 可尝试，不限制系统版本。可用功能取决于屏幕和系统接口。请先在系统中选择自定义最高档，启动并授权 Shizuku。首次应用前自动备份，换档不会覆盖。");
        p.description("应用动态上限后 15 秒内，可在主页连续滑动检查。仅在滑动时短暂采样，静止降频不会触发提醒。升级系统、卸载或清除数据前请恢复原设置。");
        p.description("监测读取面板刷新率，实际绘制帧率可能更低。静止降频需要几秒，触摸或动画会延迟降频。离开页面即停止监测。");
        p.description("跃频不联网，不写入温控或省电设置。");
        p.actions("重新读取",()->{last="";app.connect();},"知道了",()->true);
        p.show();
    }
    void monitor(){
        swipeCheck=null;
        if(until>0){sequence++;end();return;}
        until=SystemClock.elapsedRealtime()+15000;lowest=1000;highest=0;
        last="监测中  ·  滑动几秒再停下";render();tick(++sequence);
    }
    void end(){
        until=0;last=highest>0?"本次范围  "+lowest+" – "+highest+" Hz":"未读到面板档位";
        render();
    }
    void tick(int id){
        if(!foreground||id!=sequence)return;
        if(!app.ready()||SystemClock.elapsedRealtime()>=until){end();return;}
        app.sample(n->{
            if(!foreground||id!=sequence)return;
            if(n>0){lowest=Math.min(lowest,n);highest=Math.max(highest,n);}
            dial.setRate(n);
            // Repainting a countdown can reset the display's idle timer.
            app.ui.postDelayed(()->tick(id),260);
        });
    }
}
