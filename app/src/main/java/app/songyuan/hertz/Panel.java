package app.songyuan.hertz;

import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.function.BooleanSupplier;

/** Shared, scrollable dialog with a stationary action row. */
final class Panel extends Dialog {
    final MainActivity host;
    final LinearLayout root,body,header;
    final TextView title,subtitle;
    private final boolean large;

    Panel(MainActivity h,String heading,String note,boolean large){
        super(h,android.R.style.Theme_Material_Light_Dialog_NoActionBar);
        this.host=h;this.large=large;
        Window w=getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setDimAmount(.47f);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN |
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setCanceledOnTouchOutside(true);
        setTitle(heading);
        root=h.group(1);root.setGravity(Gravity.TOP);
        root.setBackground(h.shape(h.card,26));
        int pad=h.d(19);
        root.setPadding(pad,h.d(19),pad,h.d(16));
        header=h.group(0);h.row(root,header,-2,0);
        LinearLayout labels=h.group(1);
        h.place(header,labels,0,-2,0,1);
        title=h.text(heading,21,h.ink,true);
        title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
        h.row(labels,title,-2,0);
        subtitle=h.text(note,13,h.muted,false);
        if(note.isEmpty())subtitle.setVisibility(View.GONE);
        h.row(labels,subtitle,-2,3);
        body=h.group(1);body.setGravity(Gravity.TOP);
        if(large)h.place(root,body,-1,0,12,1);
        else{
            ScrollView scroll=new ScrollView(h);
            scroll.addView(body);scroll.setVerticalScrollBarEnabled(false);
            h.place(root,scroll,-1,-2,13,1);
        }
        setContentView(root);
    }
    void icon(Drawable icon){
        if(icon==null)return;
        ImageView v=new ImageView(host);v.setImageDrawable(icon);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(host.d(46),host.d(46));
        lp.rightMargin=host.d(11);
        header.addView(v,0,lp);
    }
    void description(String msg){
        TextView v=host.text(msg,14,host.muted,false);
        v.setLineSpacing(host.d(3),1);host.row(body,v,-2,10);
    }
    LinearLayout card(){
        LinearLayout v=host.group(1);
        v.setPadding(host.d(13),host.d(5),host.d(13),host.d(5));
        v.setBackground(host.shape(host.soft,16));host.row(body,v,-2,2);
        return v;
    }
    void field(LinearLayout card,String key,String value,int color){
        if(card.getChildCount()!=0){
            View rule=new View(host);rule.setBackgroundColor(host.line);host.row(card,rule,1,0);
        }
        LinearLayout row=host.group(0);row.setMinimumHeight(host.d(41));
        host.row(card,row,-2,0);
        host.place(row,host.text(key,13,host.muted,false),0,-2,0,1);
        TextView v=host.text(value,14,color,true);
        v.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        host.place(row,v,0,-2,0,1.2f);
    }
    void actions(String secondary,Runnable cancel,String primary,BooleanSupplier confirm){
        View rule=new View(host);rule.setBackgroundColor(host.line);host.row(root,rule,1,12);
        LinearLayout footer=host.group(0);host.row(root,footer,-2,12);
        TextView a=host.button(secondary,15,host.ink,host.soft,v->{
            dismiss();if(cancel!=null)cancel.run();
        });
        TextView b=host.button(primary,15,host.dark?0xff082d23:Color.WHITE,host.green,v->{
            if(confirm.getAsBoolean())dismiss();
        });
        a.setMinHeight(host.d(48));b.setMinHeight(host.d(48));
        host.place(footer,a,0,-2,0,1);host.place(footer,new Space(host),10,1,0,0);
        host.place(footer,b,0,-2,0,1.45f);
    }
    @Override public void show(){
        super.show();
        Window w=getWindow();
        WindowMetrics metrics=host.getWindowManager().getCurrentWindowMetrics();
        Rect bounds=metrics.getBounds();
        Insets insets=metrics.getWindowInsets().getInsetsIgnoringVisibility(
            WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
        int width=Math.min(host.d(500),bounds.width()-insets.left-insets.right-host.d(24));
        int height=bounds.height()-insets.top-insets.bottom-host.d(24);
        w.setLayout(width,large?Math.min(host.d(752),height):WindowManager.LayoutParams.WRAP_CONTENT);
    }
}
