package dev.vehicledashboard;

import android.app.*;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;

public final class MainActivity extends Activity implements CanClient.Listener {
    private static java.lang.ref.WeakReference<MainActivity> current=new java.lang.ref.WeakReference<>(null);
    private boolean dashboardVisible;
    private Runnable afterSecondaryClose;
    public static boolean isSecondaryOpen(){MainActivity a=current.get();return a!=null&&!a.isDestroyed()&&a.getDisplay()!=null&&a.getDisplay().getDisplayId()>0;}
    public static int secondaryTaskId(){MainActivity a=current.get();return isSecondaryOpen()?a.getTaskId():-1;}
    public static boolean isSecondaryVisible(){MainActivity a=current.get();return a!=null&&a.dashboardVisible&&!a.isFinishing()&&a.getDisplay()!=null&&a.getDisplay().getDisplayId()>0;}
    public static int secondaryDisplayId(){MainActivity a=current.get();return a!=null&&a.getDisplay()!=null?a.getDisplay().getDisplayId():-1;}
    public static String hideSecondary(){
        return hideSecondary(secondaryTaskId(),true,null);
    }
    public static String hideSecondary(int task,boolean requestHome,Runnable closed){
        MainActivity a=current.get();if(a!=null&&!a.isDestroyed()&&a.getTaskId()==task&&a.getDisplay()!=null&&a.getDisplay().getDisplayId()>0){
            // A backgrounded root task can leave a black secondary-display surface.
            // Hand off to its own home, then remove our task rather than parking it.
            a.dashboardVisible=false;
            a.afterSecondaryClose=closed;
            long start=SystemClock.elapsedRealtime();
            String home=requestHome?SecondaryHomeReturn.request(a):"Native Home confirmed by helper";
            if(!a.isFinishing())a.finishAndRemoveTask();
            a.overridePendingTransition(0,0);
            return "Closed MyPorsche (request "+(SystemClock.elapsedRealtime()-start)+" ms). "+home;
        }
        if(closed!=null)closed.run();
        return "MyPorsche is not open on a second screen";
    }
    public static boolean isVisibleOnDisplay(int id){
        MainActivity a=current.get();return a!=null&&a.dashboardVisible&&!a.isFinishing()&&a.getDisplay()!=null&&a.getDisplay().getDisplayId()==id;
    }
    private static final int BG=0xff000000,TEXT=0xfff1f5f5,MUTED=0xffb0b0b0,LINE=0xff444444,ACCENT=0xff36d9af;
    private final Map<Integer,Integer> values=new HashMap<>(),pending=new HashMap<>();
    private final Map<Integer,Long> climateSeen=new HashMap<>();private final Map<Integer,Integer> climateCounts=new HashMap<>();
    private long turnSeen;
    private final Runnable climateTick=new Runnable(){public void run(){if(drawerOpen&&category.equals("CLIMATE RAW"))refresh();handler.postDelayed(this,1000);}};
    private final Map<Integer,Long> tickets=new HashMap<>();private long serial;
    private final Map<Integer,TextView> readouts=new HashMap<>();
    private final Map<Integer,java.util.List<TextView>> segments=new HashMap<>();
    private final Map<String,TextView> tabs=new LinkedHashMap<>();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private CanClient client;private boolean live,demo;private String connection="Connecting…",category="LIGHTING";
    private CanDump capture;private TextView captureButton;
    private final Runnable captureTick=new Runnable(){public void run(){if(capture!=null&&capture.active&&capture.log.closing)stopCapture(capture.log.error.isEmpty()?"Capture ended":capture.log.error);if(!capturing())getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(captureButton!=null){captureButton.setText(capturing()?"● CAN log":"CAN log");captureButton.setTextColor(capturing()?ACCENT:TEXT);}handler.postDelayed(this,1000);}};
    private boolean fullscreen;
    private TextView fullscreenButton;
    private TextView status,modeButton,settingNote,drawerTitle,drawerNote;
    private LinearLayout settingsList,drawer;private FrameLayout frame;private View scrim;
    private DashboardView dashboard;private boolean drawerOpen,swapRear;
    private final Map<String,TextView> infoReadouts=new LinkedHashMap<>();
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){super.onCreate(b);swapRear=getPreferences(0).getBoolean("swapRear",false);fullscreen=b!=null&&b.getBoolean("fullscreen",false);getWindow().setNavigationBarColor(BG);build();}
    private void immersiveFullscreen(){
        Window window=getWindow();
        if(fullscreen)window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);else window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if(fullscreenButton!=null)fullscreenButton.setText(fullscreen?"Exit full screen":"Full screen");
        if(Build.VERSION.SDK_INT>=28){WindowManager.LayoutParams attrs=window.getAttributes();attrs.layoutInDisplayCutoutMode=fullscreen?WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES:WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;window.setAttributes(attrs);}
        if(Build.VERSION.SDK_INT>=30){
            window.setDecorFitsSystemWindows(!fullscreen);
            WindowInsetsController controller=window.getInsetsController();
            if(controller!=null){controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);if(fullscreen)controller.hide(WindowInsets.Type.systemBars());else controller.show(WindowInsets.Type.systemBars());}
        }else{
            window.getDecorView().setSystemUiVisibility(fullscreen?View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION:View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }
    @Override protected void onSaveInstanceState(Bundle state){state.putBoolean("fullscreen",fullscreen);super.onSaveInstanceState(state);}
    @Override protected void onNewIntent(android.content.Intent intent){super.onNewIntent(intent);setIntent(intent);if(!intent.getBooleanExtra("automatic_dashboard",false))fullscreen=false;immersiveFullscreen();}
    @Override protected void onResume(){super.onResume();if(getIntent().getBooleanExtra("secondary_only",false)&&getDisplay().getDisplayId()==0){finish();return;}immersiveFullscreen();}
    @Override public void onConfigurationChanged(android.content.res.Configuration config){super.onConfigurationChanged(config);if(getDisplay().getDisplayId()==0&&getIntent().getBooleanExtra("secondary_only",false))finish();}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)immersiveFullscreen();}
    @Override protected void onStart(){super.onStart();current=new java.lang.ref.WeakReference<>(this);dashboardVisible=true;connect();handler.post(captureTick);handler.post(climateTick);}
    @Override protected void onStop(){dashboardVisible=false;stopCapture("App left foreground; capture stopped");handler.removeCallbacks(captureTick);handler.removeCallbacks(climateTick);if(client!=null){client.close();client=null;}live=false;values.clear();climateSeen.clear();climateCounts.clear();turnSeen=0;pending.clear();refresh();super.onStop();}
    @Override protected void onDestroy(){
        dashboardVisible=false;if(current.get()==this)current.clear();
        Runnable closed=afterSecondaryClose;afterSecondaryClose=null;super.onDestroy();
        if(closed!=null)new Handler(Looper.getMainLooper()).post(closed);
    }
    private void connect(){stopCapture("Reconnect requested; capture stopped");if(dashboard!=null)dashboard.resetEnergy();if(client!=null)client.close();demo=false;live=false;values.clear();climateSeen.clear();climateCounts.clear();turnSeen=0;pending.clear();client=new CanClient(this,this);client.start();refresh();}
    private GradientDrawable shape(int color,int stroke,float radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));if(stroke!=0)g.setStroke(dp(1),stroke);return g;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    private TextView action(String label,Runnable run){TextView t=text(label,13,TEXT);t.setGravity(Gravity.CENTER);t.setPadding(dp(13),dp(5),dp(13),dp(5));t.setMinHeight(dp(44));t.setFocusable(true);t.setBackground(shape(0,LINE,24));t.setOnClickListener(v->run.run());return t;}
    private void divider(LinearLayout parent){View v=new View(this);v.setBackgroundColor(LINE);parent.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    private void build(){
        frame=new FrameLayout(this);setContentView(frame);
        LinearLayout root=column();root.setBackgroundColor(BG);root.setPadding(dp(22),dp(8),dp(22),dp(6));frame.addView(root,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout title=column();title.setGravity(Gravity.CENTER_VERTICAL);title.addView(text("Panamera S e-Hybrid",25,TEXT));header.addView(title,new LinearLayout.LayoutParams(0,dp(54),1));
        status=text("Connecting…",11,MUTED);status.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);header.addView(status,new LinearLayout.LayoutParams(0,dp(48),1.2f));
        captureButton=action("CAN log",this::capturePanel);header.addView(captureButton);
        modeButton=action("Preview",this::togglePreview);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-2,dp(42));hp.setMargins(dp(18),0,dp(8),0);header.addView(modeButton,hp);header.addView(action("Reconnect",this::connect));fullscreenButton=action("Full screen",()->{fullscreen=!fullscreen;immersiveFullscreen();});LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-2,dp(44));fp.leftMargin=dp(8);header.addView(fullscreenButton,fp);root.addView(header);divider(root);
        dashboard=new DashboardView(this,new DashboardView.Host(){
            public Integer data(int code){if(code==Model.TURN_BITS&&SystemClock.elapsedRealtime()-turnSeen>3000&&!demo)return null;return show()?values.get(code):null;}
            public Integer door(int code){return validValue(Model.doorCode(code,swapRear),0,1);}
            public void panel(String name){openPanel(name);}
        });
        root.addView(dashboard,new LinearLayout.LayoutParams(-1,0,1));
        scrim=new View(this);scrim.setBackgroundColor(0x88000000);scrim.setVisibility(View.GONE);scrim.setOnClickListener(v->closePanel());frame.addView(scrim,new FrameLayout.LayoutParams(-1,-1));
        drawer=column();drawer.setPadding(dp(22),dp(18),dp(22),dp(16));drawer.setBackground(shape(BG,LINE,20));drawer.setElevation(dp(12));drawer.setVisibility(View.GONE);
        FrameLayout.LayoutParams panelParams=new FrameLayout.LayoutParams(Math.min(dp(570),getResources().getDisplayMetrics().widthPixels-dp(40)),-1,Gravity.RIGHT);frame.addView(drawer,panelParams);
        LinearLayout panelHeader=new LinearLayout(this);panelHeader.setGravity(Gravity.CENTER_VERTICAL);drawerTitle=text("Vehicle settings",23,TEXT);panelHeader.addView(drawerTitle,new LinearLayout.LayoutParams(0,dp(48),1));panelHeader.addView(action("Close  ×",this::closePanel));drawer.addView(panelHeader);
        drawerNote=text("Use settings only while parked. Changes apply immediately. Sensor values are read-only.",10,MUTED);drawerNote.setPadding(0,dp(4),0,dp(14));drawer.addView(drawerNote);divider(drawer);
        ScrollView scroll=new ScrollView(this);settingsList=column();scroll.addView(settingsList);drawer.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));divider(drawer);
        settingNote=text("",10,MUTED);settingNote.setPadding(0,dp(8),0,dp(8));drawer.addView(settingNote);
    }
    private void openPanel(String group){
        category=group;drawerTitle.setText(group.equals("CLIMATE RAW")?"Raw climate data":group.equals("TPMS")?"Tires & pressure":group.equals("PE")?"PE / hybrid energy":group.equals("ACCESS & COMFORT")?"Doors & access":group.equals("LIGHTING")?"Lighting":group.equals("WIPERS")?"Wipers & rain sensor":"Cabin & climate");
        drawerNote.setText(group.equals("CLIMATE RAW")?"Read-only diagnostics · no climate commands are sent.":"Use settings only while parked. Changes apply immediately. Sensor values are read-only.");
        renderSettings();drawerOpen=true;scrim.animate().cancel();drawer.animate().cancel();scrim.setVisibility(View.VISIBLE);drawer.setVisibility(View.VISIBLE);scrim.setAlpha(0);drawer.setTranslationX(drawer.getLayoutParams().width);
        scrim.animate().alpha(1).setDuration(220).start();drawer.animate().translationX(0).setDuration(260).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();refresh();
    }
    private void closePanel(){drawerOpen=false;drawer.animate().cancel();scrim.animate().cancel();drawer.animate().translationX(drawer.getWidth()).setDuration(220).withEndAction(()->{if(!drawerOpen)drawer.setVisibility(View.GONE);}).start();scrim.animate().alpha(0).setDuration(220).withEndAction(()->{if(!drawerOpen)scrim.setVisibility(View.GONE);}).start();}
    @Override public void onBackPressed(){if(drawerOpen)closePanel();else super.onBackPressed();}
    private void info(String key,String name){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(10),0,dp(10));row.addView(text(name,14,TEXT),new LinearLayout.LayoutParams(0,-2,1));TextView value=text("—",15,ACCENT);row.addView(value);infoReadouts.put(key,value);settingsList.addView(row);divider(settingsList);}
    private void section(String name){TextView t=text(name,11,MUTED);t.setPadding(0,dp(16),0,dp(8));settingsList.addView(t);}
    private void sensorRows(){
        if(category.equals("CLIMATE RAW")){
            settingsList.addView(action("Back to climate",()->openPanel("CLIMATE")));
            settingsList.addView(text(demo?"PREVIEW: synthetic raw values":"READ ONLY · new module-7 updates only, no cached snapshot. Change a climate control while parked to test. — means no update received this connection. Zero is shown only when delivered. Unchanged fields may not emit again.",11,MUTED));
            section("CALLBACK · RAW VALUE · UPDATES · AGE");
            for(int i=0;i<Model.CLIMATE_CODES.length;i++)info("raw"+Model.CLIMATE_CODES[i],Model.CLIMATE_CODES[i]+" · "+Model.CLIMATE_NAMES[i]);
        }else if(category.equals("CLIMATE")){
            settingsList.addView(action("Raw climate data →",()->openPanel("CLIMATE RAW")));
            section("PERSONALIZATION");
        }else if(category.equals("LIGHTING")&&demo){
            section("INDICATORS · PREVIEW ONLY");
            for(int state=0;state<4;state++){final int bits=state;settingsList.addView(action(new String[]{"Off","Left","Right","Hazards"}[state],()->{values.put(Model.TURN_BITS,bits);refresh();closePanel();}));}
        }else if(category.equals("TPMS")){
            section("LIVE PRESSURES");for(int i=0;i<4;i++)info("p"+(142+i),Model.WHEEL_NAMES[i]);
            section("DECODER REFERENCE VALUES");info("p146","Front reference");info("p147","Rear reference");
            TextView note=text("No tire-calibration command is exposed. Zero / 255 readings are shown as unavailable; check the car's own TPMS for warnings.",11,MUTED);note.setPadding(0,dp(16),0,dp(12));settingsList.addView(note);
        }else if(category.equals("PE")){
            if(demo){settingsList.addView(action("Toggle BOOST · preview only",()->{values.put(132,Model.boostActive(values.get(132))?0:1);refresh();closePanel();}));section("ENERGY SCENARIOS · PREVIEW ONLY");
                String[] names={"Drive + charge","Regeneration","Engine drive","Electric drive","Hybrid drive","Idle"};
                for(int row=0;row<2;row++){LinearLayout demos=new LinearLayout(this);for(int col=0;col<3;col++){final int scenario=row*3+col;demos.addView(action(names[scenario],()->previewFlow(scenario)),new LinearLayout.LayoutParams(0,dp(44),1));}settingsList.addView(demos);}}
            TextView explanation=text("User observations: 135 + 138 = battery to wheels; 134 + 139 = wheels charging battery; 134 + 135 + 136 = engine driving wheels and charging battery together. Other flow patterns remain provisional. Conflicting/missing flags do not establish net battery direction.",11,MUTED);explanation.setPadding(0,dp(12),0,dp(8));settingsList.addView(explanation);
            section("HYBRID ENERGY");info("energyCharge","Charging from · inferred");info("energyDrive","Driving with · inferred");info("battery","Battery charge");info("range","Remaining range");info("boost","eBoost");info("level","PE level");info("availability","PE availability");info("odometer","Odometer");info("travel","Total range");
            TextView rangeNote=text("Total range uses the firmware-reported driving range (callback 150), unchanged; battery range is not added to it. Consumption is converted to km/L; missing or zero consumption displays —.",11,MUTED);rangeNote.setPadding(0,dp(12),0,dp(8));settingsList.addView(rangeNote);
            section("DECODER ACTIVITY");for(int i=134;i<=139;i++)info("s"+i,"Flow signal "+i);settingsList.addView(action("Raw PE signals",this::peDetails));
        }else if(category.equals("ACCESS & COMFORT")){
            if(demo){section("OPENING ANIMATIONS · PREVIEW ONLY");LinearLayout row=new LinearLayout(this);
                for(int code:new int[]{0,5}){final int lid=code;String name=code==0?"Hood":"Tailgate";
                    row.addView(action((Integer.valueOf(1).equals(values.get(code))?"Close ":"Open ")+name,()->{values.put(lid,Integer.valueOf(1).equals(values.get(lid))?0:1);refresh();closePanel();}),new LinearLayout.LayoutParams(0,dp(44),1));}
                settingsList.addView(row);}
            section("OPEN / CLOSED · NOT LOCK STATUS");String[] names={"Hood","Front left door","Front right door","Rear left door","Rear right door","Tailgate"};for(int i=0;i<6;i++)info("d"+i,names[i]);
            section("PERSONALIZATION");
        }
    }
    private String information(String key){
        if(key.startsWith("raw")){int code=Integer.parseInt(key.substring(3));Integer raw=show()?values.get(code):null;Long seen=climateSeen.get(code);return raw==null||seen==null?"— · no update":raw+" · #"+climateCounts.get(code)+" · "+Math.max(0,(SystemClock.elapsedRealtime()-seen)/1000)+"s";}
        if(key.startsWith("p"))return Model.pressure(show()?values.get(Integer.parseInt(key.substring(1))):null,show()?values.get(148):null);
        if(key.startsWith("d"))return Model.opening(validValue(Model.doorCode(Integer.parseInt(key.substring(1)),swapRear),0,1));
        if(key.startsWith("s")){Integer v=validValue(Integer.parseInt(key.substring(1)),0,1);return v==null?"—":v==1?"Active":"Inactive";}
        Integer v;
        switch(key){
            case "energyCharge":return new Model.EnergyState(validValue(134,0,1),validValue(135,0,1),validValue(136,0,1),validValue(137,0,1),validValue(138,0,1),validValue(139,0,1)).chargingSource();
            case "energyDrive":return new Model.EnergyState(validValue(134,0,1),validValue(135,0,1),validValue(136,0,1),validValue(137,0,1),validValue(138,0,1),validValue(139,0,1)).drivingSource();
            case "battery":v=validValue(140,0,100);return v==null?"—":v+"%";
            case "range":v=validValue(141,0,65534);return v==null?"—":v+" km";
            case "boost":v=validValue(132,0,1);return v==null?"—":v==1?"Active":"Standby";
            case "level":v=validValue(131,1,10);return v==null?"—":v+" / 10";
            case "availability":v=validValue(133,0,1);return v==null?"Unknown":v==1?"Reported available":"Not reported available";
            case "odometer":v=validValue(111,0,Integer.MAX_VALUE);return v==null?"—":v+" km";
            case "travel":v=validValue(150,0,65534);return v==null?"—":v+" km";
        }return "—";
    }
    private void renderSettings(){settingsList.removeAllViews();readouts.clear();segments.clear();infoReadouts.clear();sensorRows();
        for(Map.Entry<String,TextView> e:tabs.entrySet()){boolean selected=e.getKey().equals(category);e.getValue().setTextColor(selected?ACCENT:MUTED);e.getValue().setBackground(shape(BG,selected?ACCENT:LINE,22));}
        for(Model.Setting s:Model.SETTINGS){if(!s.group.equals(category))continue;LinearLayout block=new LinearLayout(this);block.setGravity(Gravity.CENTER_VERTICAL);block.setPadding(0,dp(3),0,dp(3));
            LinearLayout labels=column();labels.setPadding(0,0,dp(10),0);labels.addView(text(s.name,14,TEXT));TextView value=text("—",11,ACCENT);readouts.put(s.feedback,value);labels.addView(value);if(s.id==9)labels.addView(text("Effect unverified",9,MUTED));block.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            if(s.choices.length>0){LinearLayout choices=new LinearLayout(this);choices.setBaselineAligned(false);java.util.List<TextView> list=new ArrayList<>();
                for(int v=s.min;v<=s.max;v++){final int choice=v;TextView b=action(s.label(v),()->requestChange(s,choice));b.setTextSize(11);b.setPadding(dp(5),0,dp(5),0);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(42),1);if(v>s.min)lp.leftMargin=dp(5);choices.addView(b,lp);list.add(b);}segments.put(s.feedback,list);block.addView(choices,new LinearLayout.LayoutParams(dp(216),dp(42)));
            }else{LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.addView(action("−",()->step(s,-1)),new LinearLayout.LayoutParams(dp(40),dp(40)));View track=new SettingTrack(s);track.setOnClickListener(v->choose(s));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(42),1);lp.setMargins(dp(6),0,dp(6),0);bar.addView(track,lp);bar.addView(action("+",()->step(s,1)),new LinearLayout.LayoutParams(dp(40),dp(40)));block.addView(bar,new LinearLayout.LayoutParams(dp(216),dp(42)));}
            settingsList.addView(block);divider(settingsList);
        }
        if(category.equals("ACCESS & COMFORT")){section("DISPLAY MAPPING ONLY");settingsList.addView(action("Swap rear door positions: "+(swapRear?"On":"Off"),()->{swapRear=!swapRear;getPreferences(0).edit().putBoolean("swapRear",swapRear).apply();renderSettings();refresh();}));settingsList.addView(text("Use only if rear doors appear on the wrong side. No vehicle command is sent.",10,MUTED));}
    }
    private void previewFlow(int scenario){if(!demo)return;for(int i=134;i<=139;i++)values.put(i,0);
        switch(scenario){case 0:values.put(134,1);values.put(135,1);values.put(136,1);break;case 1:values.put(134,1);values.put(139,1);break;case 2:values.put(137,1);break;case 3:values.put(135,1);values.put(138,1);break;case 4:values.put(137,1);values.put(135,1);values.put(138,1);break;}refresh();closePanel();}
    private void togglePreview(){if(demo){connect();return;}new AlertDialog.Builder(this).setTitle("Preview with sample data?").setMessage("Disconnects from the car. All Preview changes are simulated and never sent to the vehicle.").setPositiveButton("Open preview",(d,w)->preview()).setNegativeButton("Cancel",null).show();}
    private boolean ready(Model.Setting s){
        Integer current=values.get(s.feedback);if(!(demo||(live&&supported()))||current==null||!s.valid(current)){message("Value unavailable","Wait for the car to report this setting before changing it.");return false;}return !pending.containsKey(s.feedback);}
    private void step(Model.Setting s,int by){if(!ready(s))return;int value=values.get(s.feedback)+by;if(s.valid(value))requestChange(s,value);}
    private void requestChange(Model.Setting s,int value){if(!ready(s)||!s.valid(value))return;apply(s,value);}
    private void choose(Model.Setting s){if(!ready(s))return;int current=values.get(s.feedback);final boolean previewSession=demo;final CanClient sessionClient=client;
        if(s.choices.length>0){new AlertDialog.Builder(this).setTitle(s.name).setSingleChoiceItems(s.choices,current-s.min,(d,n)->{if(demo==previewSession&&client==sessionClient)requestChange(s,n+s.min);d.dismiss();}).setNegativeButton("Close",null).show();return;}
        LinearLayout box=column();box.setPadding(dp(24),dp(16),dp(24),dp(12));TextView number=text(s.label(current),32,ACCENT);number.setGravity(Gravity.CENTER);box.addView(number);SeekBar seek=new SeekBar(this);seek.setMax(s.max-s.min);seek.setProgress(current-s.min);seek.setContentDescription(s.name);box.addView(seek,new LinearLayout.LayoutParams(-1,dp(64)));
        AlertDialog picker=new AlertDialog.Builder(this).setTitle(s.name).setView(box).setNegativeButton("Close",null).create();
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar bar,int progress,boolean user){number.setText(s.label(progress+s.min));}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){if(demo==previewSession&&client==sessionClient)requestChange(s,b.getProgress()+s.min);picker.dismiss();}});
        picker.show();}
    private void apply(Model.Setting s,int value){Integer current=values.get(s.feedback);if(current!=null&&current==value)return;
        if(demo){if(s.valid(value)){values.put(s.feedback,value);refresh();}return;}
        if(!Model.canWrite(live,values.get(1000),current,s,value)||client==null){message("Change not sent","Connection or vehicle profile changed. Reconnect before editing.");return;}
        long ticket=++serial;tickets.put(s.feedback,ticket);pending.put(s.feedback,value);client.send(s,value);refresh();
        handler.postDelayed(()->{if(Long.valueOf(ticket).equals(tickets.get(s.feedback))&&pending.get(s.feedback)!=null&&pending.get(s.feedback)==value){pending.remove(s.feedback);refresh();message("No confirmation received",s.name+" was sent, but the decoder did not confirm the requested value. Check the original Vehicle settings app before retrying.");}},5000);}
    public void state(String msg,boolean connected){connection=msg;live=connected;if(!connected){values.clear();climateSeen.clear();climateCounts.clear();turnSeen=0;pending.clear();}refresh();}
    public void value(int code,int value){if(demo)return;if(code==1000&&!Integer.valueOf(value).equals(values.get(1000))){Integer speed=values.get(Model.SPEED);values.clear();climateSeen.clear();climateCounts.clear();turnSeen=0;if(speed!=null)values.put(Model.SPEED,speed);pending.clear();}values.put(code,value);if(code==Model.TURN_BITS)turnSeen=SystemClock.elapsedRealtime();if(Model.isClimateCode(code)){climateSeen.put(code,SystemClock.elapsedRealtime());climateCounts.put(code,climateCounts.getOrDefault(code,0)+1);}if(Integer.valueOf(value).equals(pending.get(code)))pending.remove(code);refresh();}
    public void error(String msg){pending.clear();refresh();message("Change not sent",msg);}
    private boolean supported(){return Model.supportsProfile(values.get(1000));}
    private boolean show(){return demo||(live&&supported());}
    private Integer validValue(int code,int min,int max){Integer v=values.get(code);return show()&&v!=null&&v>=min&&v<=max?v:null;}
    private void refresh(){if(status==null)return;Integer profile=values.get(1000);
        status.setText(demo?"●  DEMO DATA\nNot connected to vehicle":!live?"○  OFFLINE\n"+connection:profile==null?"●  CONNECTED\nWaiting for vehicle profile":supported()?"●  LIVE CAN\n"+("Profile "+profile):"Unsupported profile "+profile+"\nControls disabled");status.setTextColor(demo?0xffffcb85:MUTED);
        modeButton.setText(demo?"Exit preview":"Preview");
        settingNote.setText(category.equals("CLIMATE RAW")?"READ ONLY · raw decoder values, not sensor verification":demo?"PREVIEW ONLY · changes are simulated":"Changes apply immediately · use only while parked");
        for(Model.Setting s:Model.SETTINGS){TextView r=readouts.get(s.feedback);if(r==null)continue;Integer v=validValue(s.feedback,s.min,s.max);r.setText(pending.containsKey(s.feedback)?"Confirming…":v==null?"—":s.label(v));
            java.util.List<TextView> list=segments.get(s.feedback);if(list!=null)for(int i=0;i<list.size();i++){TextView b=list.get(i);boolean selected=v!=null&&v==s.min+i;b.setTextColor(selected?ACCENT:MUTED);b.setBackground(shape(BG,selected?ACCENT:LINE,24));b.setAlpha(v==null?.45f:1);b.setEnabled(v!=null&&!pending.containsKey(s.feedback));b.setContentDescription(s.name+": "+s.label(s.min+i)+(selected?", selected":""));}}
        for(Map.Entry<String,TextView> e:infoReadouts.entrySet())e.getValue().setText(information(e.getKey()));dashboard.setCharge(validValue(140,0,100));invalidateTree(settingsList);}
    private void invalidateTree(View view){view.invalidate();if(view instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)view;for(int i=0;i<group.getChildCount();i++)invalidateTree(group.getChildAt(i));}}
    private void preview(){stopCapture("Preview selected; capture stopped");dashboard.resetEnergy();if(client!=null){client.close();client=null;}live=false;demo=true;values.clear();climateSeen.clear();climateCounts.clear();turnSeen=0;pending.clear();values.put(1000,Model.PROFILE);values.put(Model.SPEED,0);values.put(Model.AMBIENT_TEMP,1290);values.put(Model.TURN_BITS,0);for(int code:Model.CLIMATE_CODES){values.put(code,0);climateSeen.put(code,SystemClock.elapsedRealtime());climateCounts.put(code,1);}values.put(27,44);values.put(28,46);values.put(21,3);values.put(10,1);values.put(11,1);for(Model.Setting s:Model.SETTINGS)values.put(s.feedback,s.min);values.put(114,6);values.put(113,6);values.put(125,3);values.put(115,1);values.put(124,1);values.put(131,7);values.put(132,0);values.put(133,1);values.put(140,72);values.put(141,38);for(int i=134;i<=139;i++)values.put(i,0);values.put(135,1);values.put(138,1);for(int i=0;i<6;i++)values.put(i,0);values.put(1,1);values.put(142,24);values.put(143,25);values.put(144,27);values.put(145,27);values.put(146,25);values.put(147,27);values.put(148,0);values.put(111,68420);values.put(150,480);
        values.put(152,(1<<8)|24);values.put(153,62);values.put(154,78);values.put(155,443);refresh();}
    private void peDetails(){StringBuilder b=new StringBuilder("Decoder-reported signals, not independently measured.\n\n");for(int code=131;code<=141;code++)b.append("Signal ").append(code).append(": ").append(show()&&values.containsKey(code)?values.get(code):"unavailable").append('\n');b.append("\nOverview flow directions are provisional visual interpretations of the original arrow layers, not independently verified measurements.");message("PE system signals",b.toString());}
    private boolean capturing(){return capture!=null&&capture.active;}
    private void stopCapture(String reason){if(capture!=null)capture.stop(reason);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
    private File captureDir(){File dir=new File(getFilesDir(),"can-captures");if(!dir.isDirectory())dir.mkdirs();return dir;}
    private boolean storageReady(){if(Build.VERSION.SDK_INT<29&&checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},73);return false;}return true;}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==73)message("Shared log storage",results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED?"Storage allowed. Tap Start or Export log again.":"Storage permission is needed on Android 8/9 to save logs to Download/VehicleStudio. Existing private logs are retained.");}
    private void startCapture(){
        if(capturing())return;
        if(capture!=null&&!capture.log.done){message("Finishing previous file","Please try again in a moment.");return;}
        if(!live||demo){message("Live CAN required","Connect to MainServer and exit Preview before recording.");return;}
        if(!storageReady())return;
        refresh();
        try{String name="can-"+new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(new Date())+"-"+UUID.randomUUID().toString().substring(0,8)+".jsonl";
            capture=new CanDump(this,new File(captureDir(),name));capture.log.event("vehicle_profile",String.valueOf(values.get(1000)));capture.start();getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }catch(IOException e){message("Cannot start capture",e.toString());}
    }
    private void capturePanel(){
        LinearLayout content=column();content.setPadding(dp(20),dp(8),dp(20),dp(8));
        TextView info=text("Porsche CAN interface only · no external TPMS. Records all exposed module-7 callbacks and adapter payloads (1019/1024), not guaranteed physical CAN frames.\n\nStart/stop only while parked. Keep MyPorsche visible; leaving the app stops capture. Up to 50 MiB per session. Automatically saves after stop to /sdcard/Download/VehicleStudio/ — no file picker. Export log saves older recordings there too.",13,TEXT);content.addView(info);
        TextView progress=text("",13,ACCENT);progress.setPadding(0,dp(12),0,dp(12));content.addView(progress);
        LinearLayout row=new LinearLayout(this);TextView start=action("Start",this::startCapture),stop=action("Stop",()->stopCapture("Stopped by user"));
        row.addView(start,new LinearLayout.LayoutParams(0,dp(44),1));row.addView(stop,new LinearLayout.LayoutParams(0,dp(44),1));
        row.addView(action("Mark event",()->{if(!capturing())return;EditText input=new EditText(this);input.setSingleLine();input.setHint("e.g. cluster TPMS page opened");new AlertDialog.Builder(this).setTitle("Timestamped marker").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Add",(d,w)->{if(capturing())capture.log.event("marker",input.getText().toString());}).show();}),new LinearLayout.LayoutParams(0,dp(44),1));
        row.addView(action("Export log",this::chooseCaptureExport),new LinearLayout.LayoutParams(0,dp(44),1));content.addView(row);
        ScrollView scroll=new ScrollView(this);scroll.addView(content);AlertDialog dialog=new AlertDialog.Builder(this).setTitle("CAN capture").setView(scroll).setPositiveButton("Close",null).create();
        Runnable update=new Runnable(){public void run(){if(!dialog.isShowing())return;progress.setText(capture==null?"No recording in this app session. Export also lists previously saved logs.":capture.status());start.setEnabled(!capturing());stop.setEnabled(capturing());handler.postDelayed(this,500);}};
        dialog.setOnDismissListener(d->handler.removeCallbacks(update));dialog.show();handler.post(update);
    }
    private void chooseCaptureExport(){
        if(capturing()||capture!=null&&!capture.log.done){message("Stop before exporting","Stop the recording and wait for the file to finish, then export.");return;}
        if(!storageReady())return;
        File[] logs=captureDir().listFiles((dir,name)->name.endsWith(".jsonl"));if(logs==null||logs.length==0){message("No captures","Start a recording first.");return;}
        Arrays.sort(logs,(a,b)->Long.compare(b.lastModified(),a.lastModified()));String[] names=new String[logs.length];for(int i=0;i<logs.length;i++)names[i]=logs[i].getName()+" · "+logs[i].length()/1024+" KiB";
        new AlertDialog.Builder(this).setTitle("Save to Download/VehicleStudio").setItems(names,(d,n)->new Thread(()->{try{String path=CaptureStorage.save(getApplicationContext(),logs[n]);handler.post(()->message("Log saved",path));}catch(Exception e){handler.post(()->message("Save failed",e.getMessage()+"\nPrivate original remains available."));}},"can-log-export").start()).setNegativeButton("Cancel",null).show();
    }
    private void message(String title,String body){if(!isFinishing())new AlertDialog.Builder(this).setTitle(title).setMessage(body).setPositiveButton("OK",null).show();}
    private Paint pen(int color,float width){Paint p=new Paint(3);p.setColor(color);p.setStrokeWidth(dp(width));p.setStrokeCap(Paint.Cap.ROUND);return p;}
    private void label(Canvas c,String s,float x,float y,float size,int color,Paint.Align align){Paint p=pen(color,1);p.setTextSize(dp(size));p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextAlign(align);c.drawText(s,x,y,p);}
    private final class SettingTrack extends View {
        final Model.Setting setting;SettingTrack(Model.Setting s){super(MainActivity.this);setting=s;setFocusable(true);setContentDescription("Adjust "+s.name);}
        @Override protected void onDraw(Canvas c){float x=dp(8),end=getWidth()-dp(8),y=getHeight()/2f;Paint p=pen(LINE,2);c.drawLine(x,y,end,y,p);Integer v=validValue(setting.feedback,setting.min,setting.max);if(v!=null){float progress=(v-setting.min)/(float)(setting.max-setting.min),knob=x+(end-x)*progress;p.setColor(ACCENT);c.drawLine(x,y,knob,y,p);p.setColor(BG);c.drawCircle(knob,y,dp(6),p);p.setColor(ACCENT);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1.5f));c.drawCircle(knob,y,dp(6),p);}}
    }
}
