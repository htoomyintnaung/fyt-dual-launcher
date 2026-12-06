package com.syu.launcher.dualpane;

import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.view.accessibility.*;

/** One coherent drawing surface; six virtual buttons remain accessibility-visible. */
final class NavigationRail extends View {
    private final MainActivity host;
    private final Paint paint=new Paint(3);
    private final RailIcon[] icons=new RailIcon[6];
    private final String[] names={"Navigation","Music","360","MyPorsche","Media Share","Apps"};
    private final RailGesturePolicy gestures;
    private final android.os.Handler touchHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable hold;
    private int pressed=-1,selected=-1,accessibilityFocus=-1;
    private static final int FULL_ACTION=0x01020001;
    NavigationRail(MainActivity a){
        super(a);host=a;setFocusable(true);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        int[] kinds={0,1,2,5,4,3};for(int i=0;i<names.length;i++)icons[i]=new RailIcon(a,kinds[i]);
        ViewConfiguration config=ViewConfiguration.get(a);
        gestures=new RailGesturePolicy(config.getScaledTouchSlop(),config.getScaledDoubleTapSlop(),ViewConfiguration.getDoubleTapTimeout(),ViewConfiguration.getLongPressTimeout());
        hold=()->dispatch(gestures.longPress(android.os.SystemClock.uptimeMillis()));
    }
    private int hit(MotionEvent e){if(e.getX()<0||e.getX()>=getWidth()||e.getY()<0||e.getY()>=getHeight())return -1;return Math.min(names.length-1,(int)(e.getY()*names.length/getHeight()));}
    void selection(PaneLayout state){selected=host.cameraShowing()?2:state.selected(1)?0:state.selected(0)?1:-1;redraw();}
    private void activate(int item,int gesture){if(item==0||item==1){int pane=1-item;if(gesture==2)host.choose(pane);else if(gesture==1)host.fullApp(pane);else host.focusPane(pane);}else if(item==2)host.camera();else if(item==3){if(gesture==2)host.switchDashboardDisplay();else host.toggleDashboardScreen();}else if(item==RailGesturePolicy.APPS){if(gesture==2)host.settings();else host.showApps();}else if(item==RailGesturePolicy.MEDIA_SHARE){
        if(gesture==2)host.openHConnect();else host.shareMedia();
    }}
    private void dispatch(int action){if(action<0)return;int gesture=action%3;if(gesture==2)performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);activate(action/3,gesture);}
    @Override public boolean onTouchEvent(MotionEvent e){
        int item=hit(e);
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                touchHandler.removeCallbacks(hold);gestures.down(item,e.getX(),e.getY(),e.getEventTime());pressed=item;
                touchHandler.postAtTime(hold,e.getEventTime()+ViewConfiguration.getLongPressTimeout());break;
            case MotionEvent.ACTION_MOVE:gestures.move(item,e.getX(),e.getY());if(item!=pressed)pressed=-1;break;
            case MotionEvent.ACTION_UP:
                touchHandler.removeCallbacks(hold);pressed=-1;dispatch(gestures.up(item,e.getX(),e.getY(),e.getEventTime()));break;
            case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_POINTER_DOWN:
                touchHandler.removeCallbacks(hold);gestures.cancel();pressed=-1;break;
        }
        redraw();return true;
    }
    @Override protected void onDetachedFromWindow(){touchHandler.removeCallbacksAndMessages(null);gestures.cancel();pressed=-1;super.onDetachedFromWindow();}
    void redraw(){invalidate();}
    @Override protected void onDraw(Canvas canvas){
        canvas.drawColor(Color.BLACK);float height=getHeight()/(float)names.length;int x=getWidth()/2;
        // Keep the full row clickable; only inset its artwork.
        int margin=host.dp(8);
        int size=Math.max(0,Math.min(host.dp(55),Math.min(getWidth()-2*margin,(int)height-2*margin)));
        for(int i=0;i<names.length;i++){
            float top=i*height,y=top+height/2;
            if(pressed==i||accessibilityFocus==i){paint.setColor(0xff181b1d);float half=size/2f+host.dp(4);canvas.drawRoundRect(x-half,y-half,x+half,y+half,host.dp(6),host.dp(6),paint);}
            if(selected==i||(i==3&&host.compactDashboardShown())){paint.setColor(0xff727c80);float markerY=y+size/2f+host.dp(3);canvas.drawRoundRect(x-host.dp(5),markerY,x+host.dp(5),markerY+host.dp(2),host.dp(1),host.dp(1),paint);}
            int left=Math.round(x-size/2f),iconTop=Math.round(y-size/2f);
            icons[i].setAlpha(255);icons[i].setBounds(left,iconTop,left+size,iconTop+size);icons[i].draw(canvas);
            // Labels remain available to accessibility without crowding the rail.
        }
    }
    @Override public AccessibilityNodeProvider getAccessibilityNodeProvider(){return new AccessibilityNodeProvider(){
        @Override public AccessibilityNodeInfo createAccessibilityNodeInfo(int id){
            AccessibilityNodeInfo node=AccessibilityNodeInfo.obtain();node.setPackageName(host.getPackageName());
            if(id==View.NO_ID){node.setSource(NavigationRail.this);node.setClassName("android.widget.LinearLayout");for(int i=0;i<names.length;i++)node.addChild(NavigationRail.this,i);return node;}
            if(id<0||id>=names.length)return null;
            node.setSource(NavigationRail.this,id);node.setParent(NavigationRail.this);node.setClassName("android.widget.Button");node.setContentDescription(names[id]);node.setEnabled(true);node.setClickable(true);node.setFocusable(true);node.setVisibleToUser(isShown());node.setSelected(selected==id);node.setAccessibilityFocused(accessibilityFocus==id);
            Rect bounds=new Rect(0,id*getHeight()/names.length,getWidth(),(id+1)*getHeight()/names.length);node.setBoundsInParent(bounds);int[] screen=new int[2];getLocationOnScreen(screen);bounds.offset(screen[0],screen[1]);node.setBoundsInScreen(bounds);
            node.addAction(AccessibilityNodeInfo.ACTION_CLICK);node.addAction(accessibilityFocus==id?AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS:AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
            if(id<2){node.setLongClickable(true);node.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK,"Choose app"));node.addAction(new AccessibilityNodeInfo.AccessibilityAction(FULL_ACTION,"Open full app"));}
            if(id==3){node.setLongClickable(true);node.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK,"Switch MyPorsche between primary and secondary display"));}
            if(id==RailGesturePolicy.MEDIA_SHARE){node.setLongClickable(true);node.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK,"Open HConnect"));}
            if(id==RailGesturePolicy.APPS){node.setLongClickable(true);node.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK,"Launcher settings"));}return node;
        }
        @Override public boolean performAction(int id,int action,Bundle args){if(id<0||id>=names.length)return false;if(action==AccessibilityNodeInfo.ACTION_CLICK){activate(id,0);return true;}if(RailGesturePolicy.supportsLongPress(id)&&action==AccessibilityNodeInfo.ACTION_LONG_CLICK){activate(id,2);return true;}if(id<2&&action==FULL_ACTION){activate(id,1);return true;}if(action==AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS||action==AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS){accessibilityFocus=action==AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS?id:-1;AccessibilityEvent event=AccessibilityEvent.obtain(action==AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS?AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED:AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);event.setSource(NavigationRail.this,id);event.setPackageName(host.getPackageName());getParent().requestSendAccessibilityEvent(NavigationRail.this,event);return true;}return false;}
    };}
}
