package com.syu.launcher.dualpane;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

final class StatusBatteryIcon extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Integer percent;
    private int direction;
    StatusBatteryIcon(Context c){super(c);setTag("status-battery-icon");}
    void update(Integer percent,int direction){this.percent=percent;this.direction=direction;invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.save();c.scale(getWidth()/32f,getHeight()/24f);
        int color=percent==null?0xff626b72:direction>0?0xff36d9af:direction<0?0xffffbd59:0xffb9c3ca;
        paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.8f);
        c.drawRoundRect(1,4,27,20,3,3,paint);
        paint.setStyle(Paint.Style.FILL);c.drawRoundRect(28.5f,9,31,15,1,1,paint);
        if(percent!=null&&percent>0)c.drawRoundRect(4,7,4+20*percent/100f,17,1,1,paint);
        // Direction marker stays legible even at low charge; color is not the sole cue.
        if(percent!=null&&direction!=0){
            paint.setStrokeWidth(1.8f);paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(0xff000000);c.drawRoundRect(7,8,23,16,2,2,paint);
            paint.setColor(color);float start=direction>0?10:20,end=direction>0?20:10;
            c.drawLine(start,12,end,12,paint);float back=end+(direction>0?-3:3);
            c.drawLine(back,9,end,12,paint);c.drawLine(back,15,end,12,paint);
        }
        c.restore();
    }
}
