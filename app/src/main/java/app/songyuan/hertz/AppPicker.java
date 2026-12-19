package app.songyuan.hertz;

import android.graphics.drawable.Drawable;
import android.view.inputmethod.InputMethodManager;
import android.content.Intent;
import android.content.pm.*;
import android.graphics.Color;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

final class AppPicker {
    private final MainActivity host;
    private final int cap;
    private final Map<String,Integer> chosen;
    private final AppRules rules;
    private Map<String,Integer> liveExact;
    private final Map<String,Integer> savedExact;
    private final Map<String,String> names=new HashMap<>();
    private final List<String> visible=new ArrayList<>();
    private int filter;
    private final TextView[] tabs=new TextView[3];
    private AppPolicy policy;
    private String live;
    private boolean loading;
    private final Map<String,Drawable> icons=new HashMap<>();
    private EditText query;
    private Panel dialog;
    private ListView list;
    private final BaseAdapter adapter=new BaseAdapter(){
        public int getCount(){return visible.size();}
        public Object getItem(int i){return visible.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup group){
            LinearLayout row;
            if(old==null){
                row=host.group(0);
                row.setPadding(0,host.d(11),0,host.d(11));
                ImageView icon=new ImageView(host);
                host.place(row,icon,36,36,0,0);
                host.place(row,new Space(host),10,1,0,0);
                LinearLayout labels=host.group(1);
                host.place(row,labels,0,-2,0,1);
                TextView title=host.text("",15,host.ink,true);
                TextView sub=host.text("",12,host.muted,false);
                title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);
                host.row(labels,title,-2,0);host.row(labels,sub,-2,2);
                host.place(row,new Space(host),5,1,0,0);
                TextView value=host.text("",12,host.green,true);
                int x=host.d(8);value.setPadding(x,x,x,x);value.setGravity(Gravity.CENTER);value.setMinWidth(host.d(74));
                host.place(row,value,-2,-2,0,0);
                row.setTag(new TextView[]{title,sub,value});
            }else row=(LinearLayout)old;
            String pkg=visible.get(i);
            ImageView icon=(ImageView)row.getChildAt(0);
            icon.setImageDrawable(icons.getOrDefault(pkg,host.getDrawable(R.drawable.mark)));
            TextView[] views=(TextView[])row.getTag();
            views[0].setText(names.get(pkg));views[1].setText(loading?"读取中…":systemLabel(pkg)+"  ·  "+registration(pkg));
            views[1].setTextColor(policy!=null&&policy.limited(pkg)?(host.dark?0xffffbc80:0xff925016):host.muted);
            Integer n=chosen.get(pkg);
            views[2].setText(n==null?"跟随系统":rules.exact.contains(pkg)?"精确 "+n:n==0?"上限 · 主页":"上限 "+n);
            views[2].setTextColor(n==null?host.muted:host.green);
            views[2].setBackground(host.shape(n==null?host.soft:host.pale,12));
            return row;
        }
    };
    AppPicker(MainActivity host,String selection,int cap){
        this.host=host;this.rules=new AppRules(selection);this.chosen=rules.caps;this.cap=cap;
        savedExact=ExactTable.owned(host.app.exactRegistered());
    }
    void show(Consumer<String> save){
        loading=true;
        dialog=new Panel(host,"应用刷新率","正在读取系统策略…",true);
        LinearLayout container=dialog.body;
        query=new EditText(host);query.setSingleLine(true);query.setHint("搜索应用名称或包名");
        query.setTextSize(15);query.setTextColor(host.ink);query.setHintTextColor(host.muted);
        query.setPadding(host.d(12),0,host.d(12),0);query.setBackground(host.shape(host.soft,14));
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        query.setCompoundDrawablePadding(host.d(7));
        Drawable search=host.getDrawable(android.R.drawable.ic_menu_search).mutate();
        search.setTint(host.muted);search.setBounds(0,0,host.d(22),host.d(22));
        query.setCompoundDrawables(search,null,null,null);
        host.row(container,query,46,0);
        LinearLayout filters=host.group(0);
        host.row(container,filters,-2,9);
        for(int i=0;i<tabs.length;i++){
            int index=i;
            if(i>0)host.place(filters,new Space(host),6,1,0,0);
            tabs[i]=host.button("",13,host.green,host.pale,v->{filter=index;refresh();list.setSelection(0);});
            tabs[i].setPadding(1,0,1,0);
            host.place(filters,tabs[i],0,-2,0,1);
        }
        list=new ListView(host);
        list.setDivider(new android.graphics.drawable.ColorDrawable(host.line));
        list.setDividerHeight(1);list.setVerticalScrollBarEnabled(false);
        FrameLayout area=new FrameLayout(host);host.place(container,area,-1,0,7,1);
        area.addView(list,new FrameLayout.LayoutParams(-1,-1));
        TextView empty=host.text("没有匹配的应用",14,host.muted,false);
        empty.setGravity(Gravity.CENTER);area.addView(empty,new FrameLayout.LayoutParams(-1,-1));
        list.setEmptyView(empty);list.setAdapter(adapter);
        list.setOnItemClickListener((a,v,i,id)->{
            host.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(query.getWindowToken(),0);
            choose(visible.get(i));
        });
        dialog.actions("取消",null,"完成",()->{save.accept(rules.encode());return true;});
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){refresh();list.setSelection(0);}
            public void afterTextChanged(Editable s){}
        });
        for(String p:chosen.keySet())names.put(p,p.equals("tv.danmaku.bili")?"哔哩哔哩":p.equals("com.ss.android.ugc.aweme")?"抖音":p);
        refresh();
        dialog.show();

        host.app.appInfo((result,table,exact)->{
            if(!dialog.isShowing()||host.isDestroyed())return;
            loading=false;policy=result;live=table;
            liveExact=exact==null?null:ExactTable.live(exact);
            dialog.subtitle.setText(policy==null?"系统策略未知，请检查 Shizuku":
                "系统 "+policy.user+" Hz  ·  右侧为待应用的策略");
            refresh();
        });
        new Thread(()->{
            PackageManager pm=host.getPackageManager();
            Map<String,String> apps=new HashMap<>();
            Map<String,Drawable> loaded=new HashMap<>();
            Intent intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            try{
                for(ResolveInfo item:pm.queryIntentActivities(intent,0)){
                    String pkg=item.activityInfo.packageName;
                    if(!SceneTable.validName(pkg)||pkg.equals(host.getPackageName()))continue;
                    if(apps.containsKey(pkg))continue;
                    try{
                        apps.put(pkg,item.activityInfo.applicationInfo.loadLabel(pm).toString());
                        Drawable source=item.activityInfo.applicationInfo.loadIcon(pm);
                        int size=host.d(48);
                        android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888);
                        source.setBounds(0,0,size,size);
                        source.draw(new android.graphics.Canvas(bitmap));
                        loaded.put(pkg,new android.graphics.drawable.BitmapDrawable(host.getResources(),bitmap));
                    }catch(RuntimeException ignored){}
                }
            }catch(RuntimeException ignored){}
            host.runOnUiThread(()->{
                if(dialog.isShowing()&&!host.isDestroyed()){
                    names.putAll(apps);icons.putAll(loaded);refresh();
                }
            });
        },"launcher-list").start();
    }
    String systemLabel(String pkg){return policy==null?"系统策略未知":policy.summary(pkg);}
    String exactLabel(String pkg){
        if(liveExact==null)return "读取未知";
        Integer n=liveExact.get(pkg);
        if(n==null)return savedExact.containsKey(pkg)?"登记已失效":"未登记";
        return (n.equals(savedExact.get(pkg))?"跃频 ":"其他 ")+n+" Hz";
    }
    String registration(String pkg){
        if(liveExact!=null&&liveExact.containsKey(pkg))return "精确 "+liveExact.get(pkg)+" Hz";
        if(savedExact.containsKey(pkg))return liveExact==null?"精确未知":"精确已失效";
        return AppPolicy.applied(pkg,live,host.app.registered());
    }
    void refresh(){
        String find=query.getText().toString().trim().toLowerCase(Locale.ROOT);
        visible.clear();
        for(String p:names.keySet()){
            if(filter==2&&!chosen.containsKey(p))continue;
            if(filter==1&&(policy==null||!policy.limited(p)))continue;
            if((p+" "+names.get(p)).toLowerCase(Locale.ROOT).contains(find))visible.add(p);
        }
        visible.sort(Comparator.comparing((String p)->!chosen.containsKey(p)).thenComparing(names::get).thenComparing(p->p));
        int limits=0;
        if(policy!=null)for(String p:names.keySet())if(policy.limited(p))limits++;
        String[] labels={"全部 "+names.size(),"限 60 "+(policy==null?"—":limits),"已选 "+chosen.size()};
        for(int i=0;i<tabs.length;i++){
            tabs[i].setText(labels[i]);tabs[i].setSelected(i==filter);
            host.style(tabs[i],i==filter?(host.dark?0xff082d23:Color.WHITE):host.muted,i==filter?host.green:host.soft,13);
        }
        host.enabled(tabs[1],policy!=null);
        if(dialog.isShowing())dialog.title.setText("应用刷新率");
        adapter.notifyDataSetChanged();
    }
    void choose(String pkg){
        if(loading){host.app.message("正在读取应用策略，请稍候");return;}
        Panel panel=new Panel(host,names.get(pkg),pkg,false);
        Drawable icon=icons.get(pkg);
        if(icon!=null&&icon.getConstantState()!=null)panel.icon(icon.getConstantState().newDrawable());
        LinearLayout info=panel.card();
        panel.field(info,"系统策略",systemLabel(pkg),policy!=null&&policy.limited(pkg)?
                (host.dark?0xffffbc80:0xff925016):host.ink);
        panel.field(info,"上限登记",AppPolicy.applied(pkg,live,host.app.registered()),host.green);
        panel.field(info,"精确请求",exactLabel(pkg),host.green);
        panel.field(info,"小米开关（推断）",policy==null?"未知":policy.customLabel(pkg),host.ink);
        if(policy!=null&&!policy.customMode)panel.description("当前系统档位不使用小米自定义名单。");
        host.row(panel.body,host.text("刷新率策略",16,host.ink,true),-2,15);
        int[] mode={rules.mode(pkg)},rate={chosen.getOrDefault(pkg,0)};
        LinearLayout modes=host.group(0);host.row(panel.body,modes,-2,9);
        LinearLayout rates=host.group(1);host.row(panel.body,rates,-2,0);
        String[] labels={"跟随系统","限制上限","精确请求"};
        TextView[] buttons=new TextView[labels.length],cells=new TextView[RatePolicy.RATES.length];
        TextView home=choice("跟随主页上限  ·  "+cap+" Hz");
        host.row(rates,home,-2,10);
        TextView note=host.text("",13,host.muted,false);
        note.setLineSpacing(host.d(2),1);
        Runnable update=()->{
            boolean system=mode[0]==AppRules.SYSTEM,exact=mode[0]==AppRules.EXACT;
            for(int i=0;i<buttons.length;i++)paint(buttons[i],mode[0]==i);
            rates.setVisibility(system?View.GONE:View.VISIBLE);
            home.setVisibility(exact?View.GONE:View.VISIBLE);
            paint(home,rate[0]==0);
            for(int i=0;i<cells.length;i++){
                paint(cells[i],rate[0]==RatePolicy.RATES[i]);
                host.enabled(cells[i],host.offered(RatePolicy.RATES[i])&&(!exact||RatePolicy.RATES[i]<=cap));
            }
            boolean fixed=host.fixed.isChecked();
            String msg;
            if(system)msg="应用后撤销该应用的跃频登记，全局设置仍有效。";
            else if(exact){
                if(rate[0]>cap)msg="超过主页上限，请选择 "+cap+" Hz 或更低档位。";
                else if(fixed)msg="回到主页后请关闭「固定刷新率」，再确认应用。";
                else msg="向系统请求 "+rate[0]+" Hz 并登记同档上限。重新进入应用后检查，实际帧率可能更低。";
            }else if(rate[0]>cap)msg="本次最高 "+cap+" Hz，保留所选的 "+rate[0]+" Hz 上限。";
            else if(fixed&&rate[0]>0&&rate[0]<cap)msg="固定模式下可能回落到其他档位。需要指定档位时，请关闭固定并选「精确请求」。";
            else msg=rate[0]==0?"上限随主页档位变化，当前为 "+cap+" Hz。":"最高 "+rate[0]+" Hz，系统可选择更低档位。";
            note.setText(msg);
        };
        for(int i=0;i<labels.length;i++){
            int index=i;
            if(i>0)host.place(modes,new Space(host),6,1,0,0);
            TextView cell=choice(labels[i]);cell.setTextSize(14);
            cell.setOnClickListener(v->{
                mode[0]=index;
                if(index==AppRules.EXACT&&(rate[0]==0||rate[0]>cap))rate[0]=cap;
                update.run();
            });
            host.place(modes,cell,0,-2,0,1);buttons[i]=cell;
        }
        home.setOnClickListener(v->{rate[0]=0;update.run();});
        for(int i=0;i<cells.length;){
            LinearLayout line=host.group(0);host.row(rates,line,-2,8);
            for(int j=0;j<3;j++,i++){
                int n=RatePolicy.RATES[i];
                if(j!=0)host.place(line,new Space(host),6,1,0,0);
                TextView cell=choice(n+" Hz");
                cell.setOnClickListener(v->{rate[0]=n;update.run();});
                host.place(line,cell,0,-2,0,1);cells[i]=cell;
            }
        }
        host.row(panel.body,note,-2,11);update.run();
        panel.actions("取消",null,"确定",()->{
            if(mode[0]!=AppRules.SYSTEM&&rate[0]!=0&&!host.offered(rate[0])){
                host.app.message("请选择内屏支持的档位");return false;
            }
            if(mode[0]==AppRules.EXACT&&rate[0]>cap){
                host.app.message("请选择不高于主页上限的档位");return false;
            }
            if(mode[0]!=AppRules.SYSTEM&&chosen.size()>=SceneTable.LIMIT&&!chosen.containsKey(pkg)){
                host.app.message("最多可选 "+SceneTable.LIMIT+" 个应用");return false;
            }
            rules.set(pkg,mode[0],rate[0]);
            refresh();return true;
        });
        panel.show();
    }
    private TextView choice(String label){
        TextView cell=host.button(label,15,host.ink,host.soft,null);
        cell.setPadding(host.d(2),host.d(4),host.d(2),host.d(4));
        cell.setMinHeight(host.d(46));
        return cell;
    }
    private void paint(TextView cell,boolean on){
        host.style(cell,on?(host.dark?0xff082d23:Color.WHITE):host.ink,on?host.green:host.soft,13);
        cell.setSelected(on);
    }
}
