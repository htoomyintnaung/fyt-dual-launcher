package com.syu.launcher.dualpane;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Resolution-independent WMO weather symbols; no emoji/font dependency. */
final class WeatherIcon extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private int code=-1;
    WeatherIcon(Context context){super(context);condition(-1);}
    void condition(int value){code=value;setContentDescription(value<0?"Weather unavailable":StatusBarData.condition(value));invalidate();}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);canvas.save();float scale=Math.min(getWidth(),getHeight())/32f;canvas.translate((getWidth()-32*scale)/2,(getHeight()-32*scale)/2);canvas.scale(scale,scale);
        paint.setStrokeWidth(1.8f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        if(code==0){sun(canvas,16,16,6);}
        else if(code==1||code==2){sun(canvas,10,10,4);cloud(canvas,0xffd5e3ed);}
        else if(code==45||code==48){cloud(canvas,0xffb4c1cd);stroke(0xffa4b6c6);canvas.drawLine(3,25,27,25,paint);canvas.drawLine(7,29,30,29,paint);}
        else if(code>=95&&code<=99){cloud(canvas,0xff9caebb);paint.setStyle(Paint.Style.FILL);paint.setColor(0xffffce58);path.reset();path.moveTo(17,21);path.lineTo(12,27);path.lineTo(17,27);path.lineTo(15,32);path.lineTo(23,24);path.lineTo(18,24);path.close();canvas.drawPath(path,paint);}
        else if(code>=71&&code<=77||code==85||code==86){cloud(canvas,0xffd5e3ed);stroke(0xff9be5ff);for(int x:new int[]{9,23}){canvas.drawLine(x-2,27,x+2,27,paint);canvas.drawLine(x,25,x,29,paint);}}
        else if(code>=51&&code<=67||code>=80&&code<=82){cloud(canvas,0xffb8d0e1);stroke(0xff62cfff);for(int x:new int[]{8,16,24})canvas.drawLine(x,25,x-2,29,paint);}
        else{cloud(canvas,code==3?0xffd5e3ed:0xff64727c);if(code!=3){stroke(0xffa1abb2);canvas.drawLine(6,29,26,5,paint);}}
        canvas.restore();
    }
    private void stroke(int color){paint.setColor(color);paint.setStyle(Paint.Style.STROKE);}
    private void sun(Canvas c,float x,float y,float radius){stroke(0xffffcd58);c.drawCircle(x,y,radius,paint);for(int i=0;i<8;i++){double a=i*Math.PI/4;float cos=(float)Math.cos(a),sin=(float)Math.sin(a);c.drawLine(x+cos*(radius+3),y+sin*(radius+3),x+cos*(radius+5),y+sin*(radius+5),paint);}}
    private void cloud(Canvas c,int color){paint.setStyle(Paint.Style.FILL);paint.setColor(color);path.reset();path.moveTo(8,23);path.cubicTo(0,23,0,13,8,13);path.cubicTo(9,4,22,4,24,14);path.cubicTo(32,13,34,23,25,23);path.close();c.drawPath(path,paint);}
}
