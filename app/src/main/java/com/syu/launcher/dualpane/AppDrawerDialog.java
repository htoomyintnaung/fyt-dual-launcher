package com.syu.launcher.dualpane;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.util.*;

/** Shared full-window paged grid for normal launches and pane app selection. */
final class AppDrawerDialog extends Dialog {
    private final MainActivity host;
    private final SharedPreferences prefs;
    private final List<MainActivity.App> installed;
    private final Set<String> pins;
    private final int pane;
    private final LinearLayout pages,dots;
    private final Pager pager;
    private final TextView count,empty;
    private final EditText search;
    private final DrawerDismissGesture dismissGesture;
    private boolean dismissDrag;
    private int page,pageCount=1,lastWidth,lastHeight;
    private boolean closed;

    AppDrawerDialog(MainActivity host,SharedPreferences prefs,List<MainActivity.App> apps){
        this(host,prefs,apps,-1);
    }
    AppDrawerDialog(MainActivity host,SharedPreferences prefs,List<MainActivity.App> apps,int pane){
        super(host);this.host=host;this.prefs=prefs;installed=apps;this.pane=pane;
        dismissGesture=new DrawerDismissGesture(ViewConfiguration.get(host).getScaledTouchSlop(),host.dp(64));
        pins=new HashSet<>(prefs.getStringSet(AppPickerOrder.pinKey(pane),Collections.emptySet()));
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.BLACK);
        root.setPadding(host.dp(24),host.dp(8),host.dp(24),host.dp(6));
        LinearLayout header=new LinearLayout(host);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=host.text(pane<0?"Apps":pane==0?"Choose Music":"Choose Navigation",pane<0?26:22,Color.WHITE);title.setTypeface(null,1);title.setAccessibilityHeading(true);
        header.addView(title,new LinearLayout.LayoutParams(pane<0?-1:host.dp(240),-1));
        if(pane<0)search=null;
        else{
        search=new EditText(host);search.setSingleLine();search.setTextSize(15);search.setHint("Search apps");
        search.setContentDescription("Search installed apps");search.setPadding(host.dp(16),0,host.dp(16),0);
        search.setBackground(shape(0xff141414,12));search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        header.addView(search,new LinearLayout.LayoutParams(0,host.dp(44),1));
        TextView close=button("Close",()->dismiss());LinearLayout.LayoutParams closeParams=new LinearLayout.LayoutParams(host.dp(88),host.dp(48));closeParams.leftMargin=host.dp(12);header.addView(close,closeParams);
        }
        // Reclaim the redundant Apps heading for larger icons, retaining the
        // 48dp pagination touch targets and two rows on the dashboard display.
        if(pane>=0)root.addView(header,new LinearLayout.LayoutParams(-1,host.dp(60)));
        FrameLayout content=new FrameLayout(host);
        pager=new Pager();pages=new LinearLayout(host);pages.setOrientation(LinearLayout.HORIZONTAL);
        pager.addView(pages,new HorizontalScrollView.LayoutParams(-2,-1));
        content.addView(pager,new FrameLayout.LayoutParams(-1,-1));
        empty=host.text(pane<0?"No apps available":"No matching apps",17,0xff999999);empty.setGravity(Gravity.CENTER);empty.setVisibility(View.GONE);
        content.addView(empty,new FrameLayout.LayoutParams(-1,-1));root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout footer=new LinearLayout(host);footer.setGravity(Gravity.CENTER_VERTICAL);
        count=host.text("",12,0xff999999);footer.addView(count,new LinearLayout.LayoutParams(0,-2,1));
        dots=new LinearLayout(host);dots.setGravity(Gravity.CENTER);
        HorizontalScrollView dotStrip=new HorizontalScrollView(host);dotStrip.setHorizontalScrollBarEnabled(false);dotStrip.setFillViewport(true);dotStrip.setOverScrollMode(View.OVER_SCROLL_NEVER);
        dotStrip.addView(dots,new HorizontalScrollView.LayoutParams(-2,-1));
        footer.addView(dotStrip,new LinearLayout.LayoutParams(0,-1,1));
        TextView hint=host.text(pane<0?"Swipe down to close · Hold an app to pin":"Suggested apps first · Hold to pin",12,0xff777777);hint.setGravity(Gravity.RIGHT);
        footer.addView(hint,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(footer,new LinearLayout.LayoutParams(-1,host.dp(48)));
        LinearLayout screen=new LinearLayout(host);screen.setOrientation(LinearLayout.VERTICAL);screen.setBackgroundColor(Color.BLACK);
        screen.addView(new LauncherStatusBar(host),new LinearLayout.LayoutParams(-1,LauncherStatusBar.heightPx(host)));
        View statusLine=new View(host);statusLine.setBackgroundColor(0xff252525);screen.addView(statusLine,new LinearLayout.LayoutParams(-1,host.dp(1)));
        screen.addView(root,new LinearLayout.LayoutParams(-1,0,1));setContentView(screen);
        if(pane<0)screen.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View view,AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(view,info);info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_DISMISS);info.setDismissable(true);}
            @Override public boolean performAccessibilityAction(View view,int action,Bundle args){if(action==AccessibilityNodeInfo.ACTION_DISMISS){dismiss();return true;}return super.performAccessibilityAction(view,action,args);}
        });
        // Transient OS bars overlay our fixed chrome; only the keyboard reduces drawer space.
        screen.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(0,0,0,insets.getInsets(WindowInsets.Type.ime()).bottom);return insets;});
        root.setFocusableInTouchMode(true);root.requestFocus(); // Don't open keyboard on entry.
        if(search!=null)search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int n,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int n){page=0;rebuild();}
            public void afterTextChanged(Editable e){}
        });
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);Window window=getWindow();
        window.setBackgroundDrawableResource(android.R.color.black);
        window.setLayout(-1,-1);window.setDimAmount(0);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        window.setStatusBarColor(Color.BLACK);window.setNavigationBarColor(Color.BLACK);
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        window.setDecorFitsSystemWindows(false);
        WindowInsetsController controller=window.getInsetsController();
        if(controller!=null){
            controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            controller.hide(WindowInsets.Type.systemBars());
        }
    }
    @Override public void dismiss(){closed=true;super.dismiss();}
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(pane>=0)return super.dispatchTouchEvent(event);
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){dismissDrag=false;dismissGesture.down(event.getX(),event.getY());}
        if(action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_CANCEL)dismissGesture.cancel();
        if((action==MotionEvent.ACTION_MOVE||action==MotionEvent.ACTION_UP)&&dismissGesture.move(event.getX(),event.getY())&&!dismissDrag){
            dismissDrag=true;
            // Cancel the tile's pending click/long-press and the pager's touch stream.
            MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
        }
        if(dismissDrag){
            if(action==MotionEvent.ACTION_UP){boolean close=dismissGesture.up(event.getX(),event.getY());dismissDrag=false;if(close)dismiss();}
            else if(action==MotionEvent.ACTION_CANCEL)dismissDrag=false;
            return true;
        }
        return super.dispatchTouchEvent(event);
    }
    private GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(host.dp(radius));return d;
    }
    private TextView button(String label,Runnable action){
        TextView b=host.text(label,18,Color.WHITE);b.setGravity(Gravity.CENTER);b.setMinHeight(host.dp(48));b.setFocusable(true);
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0xff333333),shape(Color.BLACK,10),null));
        b.setOnClickListener(v->action.run());return b;
    }
    private void rebuild(){
        if(closed||pager.getWidth()==0||pager.getHeight()==0)return;
        int width=pager.getWidth(),height=pager.getHeight();
        int cols=AppDrawerPages.columns(Math.round(width/host.getResources().getDisplayMetrics().density));
        int rows=AppDrawerPages.rows(Math.round(height/host.getResources().getDisplayMetrics().density),pane);
        int capacity=cols*rows;
        ArrayList<MainActivity.App> apps=new ArrayList<>();
        for(AppPickerOrder.Group<MainActivity.App> group:AppPickerOrder.groups(installed,pane,pins,search==null?"":search.getText().toString()))apps.addAll(group.apps);
        pageCount=AppDrawerPages.count(apps.size(),capacity);page=AppDrawerPages.clamp(page,pageCount);
        pages.removeAllViews();empty.setVisibility(apps.isEmpty()?View.VISIBLE:View.GONE);
        for(int p=0;p<pageCount;p++){
            LinearLayout grid=new LinearLayout(host);grid.setOrientation(LinearLayout.VERTICAL);
            for(int r=0;r<rows;r++){
                LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.HORIZONTAL);
                for(int c=0;c<cols;c++){
                    int index=p*capacity+r*cols+c;
                    View tile=index<apps.size()?tile(apps.get(index)):new View(host);
                    row.addView(tile,new LinearLayout.LayoutParams(0,-1,1));
                }
                grid.addView(row,new LinearLayout.LayoutParams(-1,0,1));
            }
            pages.addView(grid,new LinearLayout.LayoutParams(width,height));
        }
        count.setText(apps.size()+" "+(apps.size()==1?"app":"apps"));
        pages.post(()->{if(!closed)go(page,false);});
        updateIndicator();
    }
    private View tile(MainActivity.App app){
        LinearLayout tile=new LinearLayout(host);tile.setOrientation(LinearLayout.VERTICAL);tile.setGravity(Gravity.CENTER);tile.setPadding(host.dp(8),host.dp(6),host.dp(8),host.dp(6));
        tile.setFocusable(true);tile.setClickable(true);
        tile.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0xff333333),shape(Color.BLACK,0),null));
        ImageView icon=new ImageView(host);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Drawable artwork;
        try{artwork=host.getPackageManager().getActivityIcon(app.component);}catch(Exception e){artwork=host.getPackageManager().getDefaultActivityIcon();}
        icon.setImageDrawable(new SquareAppIcon(artwork));
        tile.addView(icon,new LinearLayout.LayoutParams(host.dp(AppDrawerPages.iconDp(pane)),host.dp(AppDrawerPages.iconDp(pane))));
        boolean pinned=pins.contains(app.id());
        TextView label=host.text((pinned?"★  ":"")+app.label,16,0xfff3f4f5);label.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));label.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);label.setMaxLines(2);label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,host.dp(AppDrawerPages.LABEL_DP));lp.topMargin=host.dp(8);tile.addView(label,lp);
        tile.setContentDescription(app.label+(pinned?", pinned. Hold to unpin":". Hold to pin"));
        tile.setOnClickListener(v->{if(pane<0){dismiss();host.launchApp(app);}else if(host.selectPaneApp(pane,app))dismiss();});
        tile.setOnLongClickListener(v->{
            boolean add=!pins.remove(app.id());if(add)pins.add(app.id());
            prefs.edit().putStringSet(AppPickerOrder.pinKey(pane),new HashSet<>(pins)).apply();
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            Toast.makeText(host,(add?"Pinned ":"Unpinned ")+app.label,Toast.LENGTH_SHORT).show();page=0;rebuild();return true;
        });return tile;
    }
    private void go(int wanted,boolean animate){
        page=AppDrawerPages.clamp(wanted,pageCount);int x=page*pager.getWidth();
        if(animate)pager.smoothScrollTo(x,0);else pager.scrollTo(x,0);updateIndicator();
    }
    private void updateIndicator(){
        dots.removeAllViews();
        for(int i=0;i<pageCount;i++){
            final int target=i;boolean selected=i==page;
            FrameLayout hit=new FrameLayout(host);hit.setFocusable(true);hit.setClickable(true);
            hit.setSelected(selected);hit.setContentDescription("Page "+(i+1)+" of "+pageCount+(selected?", selected":""));
            View dot=new View(host);GradientDrawable circle=new GradientDrawable();circle.setShape(GradientDrawable.OVAL);
            circle.setColor(selected?Color.WHITE:0xff555555);dot.setBackground(circle);
            dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            hit.addView(dot,new FrameLayout.LayoutParams(host.dp(selected?8:6),host.dp(selected?8:6),Gravity.CENTER));
            hit.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0xff333333),shape(Color.BLACK,0),null));
            hit.setOnClickListener(v->go(target,true));dots.addView(hit,new LinearLayout.LayoutParams(host.dp(48),-1));
            if(selected)hit.post(()->{if(!closed)hit.requestRectangleOnScreen(new android.graphics.Rect(0,0,hit.getWidth(),hit.getHeight()),false);});
        }
        pager.setContentDescription("Apps, page "+(page+1)+" of "+pageCount+". Swipe left or right"+(pane<0?"; swipe down to close":""));
    }
    private final class Pager extends HorizontalScrollView {
        float downX,downY;int startPage;VelocityTracker velocity;
        Pager(){super(host);setHorizontalScrollBarEnabled(false);setOverScrollMode(OVER_SCROLL_NEVER);setFillViewport(true);setSmoothScrollingEnabled(true);}
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
            super.onSizeChanged(w,h,oldw,oldh);
            if(w!=lastWidth||h!=lastHeight){lastWidth=w;lastHeight=h;post(()->rebuild());}
        }
        @Override public boolean dispatchTouchEvent(android.view.MotionEvent event){
            int action=event.getActionMasked();
            if(action==android.view.MotionEvent.ACTION_DOWN){
                downX=event.getX();downY=event.getY();startPage=page;
                if(velocity!=null)velocity.recycle();velocity=VelocityTracker.obtain();
            }
            if(velocity!=null)velocity.addMovement(event);
            float speed=0;if(action==android.view.MotionEvent.ACTION_UP&&velocity!=null){velocity.computeCurrentVelocity(1000);speed=velocity.getXVelocity();}
            boolean handled=super.dispatchTouchEvent(event);
            if(action==android.view.MotionEvent.ACTION_UP||action==android.view.MotionEvent.ACTION_CANCEL){
                float dx=event.getX()-downX,dy=event.getY()-downY;
                if(action==android.view.MotionEvent.ACTION_CANCEL)go(page,true);
                else if(Math.abs(dx)>ViewConfiguration.get(host).getScaledTouchSlop()&&Math.abs(dx)>Math.abs(dy))
                    go(AppDrawerPages.swipe(startPage,dx,speed,getWidth(),pageCount),true);
                else go(page,true);
                if(velocity!=null){velocity.recycle();velocity=null;}
            }
            return handled;
        }
        @Override public void fling(int velocityX){} // Snap ourselves; never stop between pages.
        @Override public boolean performAccessibilityAction(int action,Bundle args){
            if(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD){go(page+1,true);return true;}
            if(action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD){go(page-1,true);return true;}
            return super.performAccessibilityAction(action,args);
        }
        @Override public boolean executeKeyEvent(android.view.KeyEvent event){
            if(event.getAction()==KeyEvent.ACTION_DOWN){
                if(event.getKeyCode()==KeyEvent.KEYCODE_PAGE_DOWN){go(page+1,true);return true;}
                if(event.getKeyCode()==KeyEvent.KEYCODE_PAGE_UP){go(page-1,true);return true;}
            }
            return super.executeKeyEvent(event);
        }
    }
}
