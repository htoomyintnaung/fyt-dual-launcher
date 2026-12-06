package com.syu.launcher.dualpane;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Large, fixed-chrome settings surface; changing sections never changes app tasks. */
final class CarSettingsDialog extends Dialog {
    private final MainActivity host;
    private final LinearLayout content;
    private final TextView[] tabs=new TextView[4];
    private final String[] names={"Windows","MyPorsche","Cameras","System"};
    private final BiConsumer<Integer,LinearLayout> render;
    private final ScrollView scroll;
    private int selected;
    CarSettingsDialog(MainActivity host,int section,BiConsumer<Integer,LinearLayout> render){
        super(host);this.host=host;this.render=render;requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout screen=column();screen.setBackgroundColor(Color.BLACK);
        screen.addView(new LauncherStatusBar(host),new LinearLayout.LayoutParams(-1,LauncherStatusBar.heightPx(host)));
        LinearLayout header=new LinearLayout(host);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(host.dp(24),0,host.dp(24),0);
        TextView title=text("Launcher settings",28,Color.WHITE);title.setAccessibilityHeading(true);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView done=button("Done",this::dismiss);done.setTag("settings-done");header.addView(done,new LinearLayout.LayoutParams(host.dp(128),host.dp(56)));
        screen.addView(header,new LinearLayout.LayoutParams(-1,host.dp(76)));
        View line=new View(host);line.setBackgroundColor(0xff33383d);screen.addView(line,new LinearLayout.LayoutParams(-1,host.dp(1)));
        LinearLayout body=new LinearLayout(host);
        LinearLayout side=column();side.setPadding(host.dp(16),host.dp(16),host.dp(16),host.dp(16));
        for(int i=0;i<tabs.length;i++){
            final int index=i;TextView tab=text(names[i],21,0xffc4c9ce);tab.setGravity(Gravity.CENTER_VERTICAL);tab.setPadding(host.dp(20),0,host.dp(12),0);tab.setFocusable(true);tab.setTag("settings-tab-"+i);tab.setOnClickListener(v->select(index));tabs[i]=tab;
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,host.dp(68));lp.bottomMargin=host.dp(8);side.addView(tab,lp);
        }
        TextView note=text("Configure while parked",15,0xff858d95);note.setPadding(host.dp(8),host.dp(12),0,0);side.addView(note);
        ScrollView sideScroll=new ScrollView(host);sideScroll.setFillViewport(true);sideScroll.addView(side);body.addView(sideScroll,new LinearLayout.LayoutParams(host.dp(224),-1));
        View divider=new View(host);divider.setBackgroundColor(0xff24282c);body.addView(divider,new LinearLayout.LayoutParams(host.dp(1),-1));
        content=column();content.setPadding(host.dp(24),host.dp(16),host.dp(24),host.dp(20));
        scroll=new ScrollView(host);scroll.setFillViewport(true);scroll.addView(content);body.addView(scroll,new LinearLayout.LayoutParams(0,-1,1));
        screen.addView(body,new LinearLayout.LayoutParams(-1,0,1));setContentView(screen);
        screen.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(0,0,0,insets.getInsets(WindowInsets.Type.ime()).bottom);return insets;});
        selected=Math.max(0,Math.min(3,section));
    }
    private LinearLayout column(){LinearLayout box=new LinearLayout(host);box.setOrientation(LinearLayout.VERTICAL);return box;}
    TextView text(String label,int size,int color){TextView view=host.text(label,size,color);view.setTypeface(Typeface.create("sans-serif-medium",0));return view;}
    private Drawable background(boolean selected){
        GradientDrawable shape=new GradientDrawable();shape.setColor(selected?0xff252c32:0xff111417);shape.setCornerRadius(host.dp(10));shape.setStroke(host.dp(1),selected?0xff7c919f:0xff30363b);
        return new RippleDrawable(ColorStateList.valueOf(0xff414b52),shape,null);
    }
    TextView button(String label,Runnable action){TextView button=text(label,20,Color.WHITE);button.setGravity(Gravity.CENTER);button.setMinHeight(host.dp(56));button.setFocusable(true);button.setBackground(background(false));button.setOnClickListener(v->action.run());return button;}
    TextView row(LinearLayout parent,String title,String subtitle,String value,Runnable action){
        LinearLayout card=new LinearLayout(host);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(host.dp(20),host.dp(14),host.dp(20),host.dp(14));card.setMinimumHeight(host.dp(88));card.setBackground(background(false));card.setFocusable(true);card.setTag("settings-row");card.setOnClickListener(v->action.run());
        LinearLayout labels=column();TextView name=text(title,22,Color.WHITE);labels.addView(name);
        if(subtitle!=null&&!subtitle.isEmpty()){TextView description=host.text(subtitle,16,0xffaab3ba);description.setPadding(0,host.dp(5),host.dp(10),0);labels.addView(description);}
        card.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        TextView trailing=text(value==null?"›":value,20,0xffc8d7e1);trailing.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);trailing.setPadding(host.dp(16),0,0,0);card.addView(trailing);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=host.dp(12);parent.addView(card,lp);return name;
    }
    void note(LinearLayout parent,String message){TextView note=host.text(message,17,0xffaab3ba);note.setPadding(0,0,0,host.dp(16));parent.addView(note);}
    void select(int index){
        selected=index;for(int i=0;i<tabs.length;i++){tabs[i].setSelected(i==index);tabs[i].setTextColor(i==index?Color.WHITE:0xffb2bac0);tabs[i].setBackground(background(i==index));}
        content.removeAllViews();render.accept(index,content);scroll.scrollTo(0,0);
    }
    void detail(String title,Consumer<LinearLayout> builder){
        content.removeAllViews();LinearLayout headingRow=new LinearLayout(host);headingRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView back=button("‹  "+names[selected],()->select(selected));headingRow.addView(back,new LinearLayout.LayoutParams(host.dp(172),host.dp(56)));
        TextView heading=text(title,26,Color.WHITE);heading.setPadding(host.dp(20),0,0,0);heading.setAccessibilityHeading(true);headingRow.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,host.dp(64));lp.bottomMargin=host.dp(12);content.addView(headingRow,lp);builder.accept(content);scroll.scrollTo(0,0);
    }
    @Override protected void onCreate(Bundle state){super.onCreate(state);Window w=getWindow();w.setBackgroundDrawableResource(android.R.color.black);w.setLayout(-1,-1);w.setDimAmount(0);w.setDecorFitsSystemWindows(false);w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);WindowInsetsController controller=w.getInsetsController();if(controller!=null){controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);controller.hide(WindowInsets.Type.systemBars());}select(selected);}
}
