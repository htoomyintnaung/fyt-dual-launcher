package com.syu.launcher.dualpane;

import android.content.ComponentName;
import android.graphics.*;
import android.view.*;
import android.widget.*;

final class PaneView extends FrameLayout {
    final MainActivity host;
    final int index;
    final SurfaceView surface;
    Surface outputSurface;
    int surfaceSerial;
    final TextView appName,status;
    final LinearLayout empty;
    ComponentName component;
    String appLabel="No app selected";
    boolean surfaceReady,live;

    PaneView(MainActivity a,int i){
        super(a);host=a;index=i;setBackgroundColor(0xff000000);
        surface=new SurfaceView(a);addView(surface,new FrameLayout.LayoutParams(-1,-1));
        empty=new LinearLayout(a);empty.setOrientation(LinearLayout.VERTICAL);empty.setGravity(Gravity.CENTER);
        empty.setPadding(a.dp(28),a.dp(12),a.dp(28),a.dp(12));empty.setBackgroundColor(0xff000000);
        TextView category=a.text(i==0?"MUSIC":"NAVIGATION",11,0xff777777);category.setLetterSpacing(.18f);category.setGravity(Gravity.CENTER);empty.addView(category);
        appName=a.text(appLabel,23,0xffeeeeee);appName.setGravity(Gravity.CENTER);appName.setPadding(0,a.dp(12),0,a.dp(12));empty.addView(appName);
        status=a.text("Hold "+(i==0?"Music":"Navigation")+" on the rail to choose an app",12,0xff888888);status.setGravity(Gravity.CENTER);status.setMaxLines(4);empty.addView(status);
        addView(empty,new FrameLayout.LayoutParams(-1,-1));
        surface.getHolder().addCallback(new SurfaceHolder.Callback(){
            public void surfaceCreated(SurfaceHolder holder){surfaceSerial++;outputSurface=holder.getSurface();surfaceReady=true;if(a.backend!=null)a.backend.refresh();}
            public void surfaceChanged(SurfaceHolder holder,int format,int w,int h){outputSurface=holder.getSurface();if(a.backend!=null)a.backend.refresh();}
            public void surfaceDestroyed(SurfaceHolder holder){surfaceSerial++;surfaceReady=false;outputSurface=null;if(a.backend!=null)a.backend.refresh();}
        });
        surface.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(a.backend!=null)a.backend.refresh();});
        surface.setOnTouchListener((v,event)->{if(a.backend!=null&&live){a.backend.touch(index,event);if(event.getActionMasked()==MotionEvent.ACTION_UP)a.refreshChrome();return true;}return false;});
    }
    void selection(ComponentName c,String label){component=c;appLabel=label;appName.setText(label);}
    void message(String value,boolean isLive){if(live==isLive&&value.contentEquals(status.getText()))return;live=isLive;status.setText(value);empty.setVisibility(isLive?GONE:VISIBLE);}
}
