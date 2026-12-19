package app.songyuan.hertz;

import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Dial extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    int hz=-1;
    private int max=185;
    void setMax(int rate){
        if(max!=rate){max=rate;invalidate();}
    }
    Dial(Context context){super(context);}
    void setRate(int current){
        if(hz==current)return;
        hz=current;
        setContentDescription(hz>0?"屏幕刷新率 "+hz+" 赫兹":"暂未读取屏幕刷新率");
        invalidate();
    }
    @Override protected void onDraw(Canvas c){
        float unit=Math.min(getHeight()/160f,getWidth()/300f);
        c.translate(getWidth()/2f,getHeight()/2f);
        c.scale(unit,unit);
        c.translate(0,48);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeCap(Paint.Cap.ROUND);
        float position=hz<=0?-1:Math.max(0,Math.min(1,(hz-60f)/Math.max(1,max-60)));
        for(int i=0;i<=60;i++){
            float frac=i/60f;
            double angle=Math.PI+Math.PI*frac;
            float x=(float)Math.cos(angle),y=(float)Math.sin(angle);
            float r=(i%5==0)?103:110;
            pen.setStrokeWidth(i%5==0?3.6f:2.6f);
            pen.setColor(frac<=position?Color.rgb((int)(75+100*frac),242,196):0xff375752);
            c.drawLine(r*x,r*y,121*x,121*y,pen);
        }
        if(hz>0){
            double a=Math.PI*(1+position);
            pen.setStyle(Paint.Style.FILL);pen.setColor(0xff9df8d1);
            c.drawCircle((float)Math.cos(a)*94,(float)Math.sin(a)*94,3.4f,pen);
        }
        pen.setStyle(Paint.Style.FILL);
        pen.setColor(0xfff3fffa);pen.setTextAlign(Paint.Align.CENTER);
        pen.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        pen.setTextSize(61);
        c.drawText(hz>0?""+hz:"—",0,-9,pen);
        pen.setTextSize(15);pen.setColor(0xff91eccf);c.drawText("Hz",0,14,pen);
        pen.setTextSize(12);pen.setColor(0xffa2bab7);
        if(max>60)c.drawText("60",-115,20,pen);
        c.drawText(""+max,115,20,pen);
    }
}
