package com.syu.launcher.dualpane;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class MainActivity extends Activity implements UpdateManager.InstallerHost {
    private final Runnable updateListener = this::offerDownloadedUpdate;
    private boolean installRequested;
    private AlertDialog updateOffer;

    private void offerDownloadedUpdate() {
        UpdateManager updates = UpdateManager.get(this);
        org.json.JSONObject release = updates.ready;
        if (!resumed || !hasWindowFocus() || isFinishing() || isDestroyed() || cameraShowing ||
                directShowing || updateOffer != null || !updates.automatic() || release == null ||
                updates.checking() || updates.installing()) return;
        long version = release.optLong("versionCode");
        if (updates.prefs.getLong("offeredVersion", -1) == version) return;
        updateOffer = new AlertDialog.Builder(this)
                .setTitle("DualPane " + release.optString("versionName") + " is ready")
                .setMessage("The update has been downloaded. Install while parked to restart the launcher.")
                .setNegativeButton("Later", null)
                .setPositiveButton("Parked · Install", (dialog, which) -> {
                    installRequested = true;
                    updates.install(this);
                }).create();
        updateOffer.setOnDismissListener(dialog -> updateOffer = null);
        updates.prefs.edit().putLong("offeredVersion", version).apply();
        updateOffer.show();
    }

    @Override public boolean allowed() {
        return installRequested && resumed && !cameraShowing && !directShowing && !isFinishing() && !isDestroyed();
    }
    @Override public void openInstaller(Intent intent) {
        startActivityForResult(intent, 701);
    }

    private static java.lang.ref.WeakReference<MainActivity> updateHost=new java.lang.ref.WeakReference<>(null);
    private boolean updatePreparing;
    final PaneView[] panes=new PaneView[2];
    Backend backend;
    private ShellAccess shell;
    private String shellStatus="Shell not connected";
    private LinearLayout columns;
    private LinearLayout root;
    private NavigationRail rail;
    private DashboardScreen dashboardScreen;
    private dev.vehicledashboard.CompactDashboardView compactDashboard;
    private FrameLayout compactFrame;
    private boolean compactVisible;
    private View railSpace;
    private PopupWindow railWindow;
    private View divider;
    private CarSettingsDialog settingsDialog;
    private int settingsSection;
    private AppDrawerDialog appDrawer;
    private CameraScanDialog cameraScanDialog;
    private int lastCameraDirection=-1;
    private TextView settingsStatus,connectionButton;
    private android.content.SharedPreferences prefs;
    private PaneLayout layout;
    private boolean cameraShowing,cameraSent,started,resumed;
    private boolean directShowing;
    private DirectCameraPreview directPreview;
    private int[] lastCameraBounds;
    private int cameraTestWidth,cameraTestHeight,cameraBarWidth,cameraBarHeight;
    private boolean cameraGeometryReady;
    private static final String CAMERA_PACKAGE="com.syu.fourcamera2";
    private final Runnable cameraUpdate=this::updateCameraBounds;
    private final TurnCameraPolicy turnPolicy=new TurnCameraPolicy();
    private TurnSignalClient turnClient;
    private String turnStatus="Automation off",turnReading="No signal received";
    private boolean cameraSettingsOpen,pickerOpen;
    private boolean externalLaunchPending;
    private final boolean[] restoreWhenConnected={false,false};
    private TextView leftCameraRow,rightCameraRow,cameraSignalStatus;
    private int automaticCommand,automaticExpanded=-1,autoAttempt;
    private final Runnable automaticTick=new Runnable(){public void run(){if(!started)return;evaluateAutomaticCamera();chromeHandler.postDelayed(this,250);}};
    private final Handler chromeHandler=new Handler(Looper.getMainLooper());
    private final Runnable chromeRedraw=()->{if(root!=null){root.invalidate();getWindow().getDecorView().invalidate();}if(rail!=null)rail.redraw();};
    private final ArrayDeque<String> events=new ArrayDeque<>();
    private static final String[] PERMISSIONS={"android.permission.MANAGE_ACTIVITY_TASKS","android.permission.INTERNAL_SYSTEM_WINDOW"};

    @Override public void onCreate(Bundle state){
        super.onCreate(state);prefs=getSharedPreferences("panes",MODE_PRIVATE);layout=new PaneLayout(prefs.getInt("split",50));dashboardScreen=new DashboardScreen(this);
        if(!prefs.contains("dashboard_primary")){
            boolean primary=prefs.getBoolean("compact_dashboard",false);
            SharedPreferences.Editor migration=prefs.edit().putBoolean("dashboard_primary",primary);
            if(primary)migration.putBoolean("dashboard_hidden",false);
            migration.apply();
        }
        updateHost=new java.lang.ref.WeakReference<>(this);
        layout.musicVideo=prefs.getBoolean("music_video_ratio",true);
        if(state!=null){int pane=state.getInt("expanded",-1);if(pane==0||pane==1)layout.full(pane);}
        root=new LinearLayout(this);root.setOrientation(LinearLayout.HORIZONTAL);root.setBackgroundColor(0xff000000);
        columns=new LinearLayout(this);columns.setOrientation(LinearLayout.HORIZONTAL);columns.setPadding(dp(6),dp(6),dp(6),dp(6));
        panes[0]=new PaneView(this,0);panes[1]=new PaneView(this,1);columns.addView(panes[0]);
        directPreview=new DirectCameraPreview(this);panes[0].addView(directPreview,new FrameLayout.LayoutParams(-1,-1));
        divider=new View(this);divider.setBackgroundColor(0xff000000);columns.addView(divider,new LinearLayout.LayoutParams(dp(6),-1));columns.addView(panes[1]);
        panes[0].addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->queueCameraBounds());
        root.addView(columns,new LinearLayout.LayoutParams(0,-1,1));
        compactVisible=dashboardOnPrimary()&&!prefs.getBoolean("dashboard_hidden",false)&&!dev.vehicledashboard.MainActivity.isSecondaryOpen();
        compactFrame=new FrameLayout(this);compactFrame.setPadding(0,dp(6),dp(6),dp(6));
        compactDashboard=new dev.vehicledashboard.CompactDashboardView(this);
        compactFrame.addView(compactDashboard,new FrameLayout.LayoutParams(-1,-1));
        compactFrame.setVisibility(compactVisible?View.VISIBLE:View.GONE);
        root.addView(compactFrame,new LinearLayout.LayoutParams(0,-1));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)updateCompactWidth();});
        View edge=new View(this);edge.setBackgroundColor(0xff252525);root.addView(edge,new LinearLayout.LayoutParams(dp(1),-1));
        rail=new NavigationRail(this);
        int railWidth=dp(117f);
        railSpace=new View(this);root.addView(railSpace,new LinearLayout.LayoutParams(railWidth,-1));
        LinearLayout screen=new LinearLayout(this);screen.setOrientation(LinearLayout.VERTICAL);screen.setBackgroundColor(0xff000000);
        screen.addView(new LauncherStatusBar(this),new LinearLayout.LayoutParams(-1,LauncherStatusBar.heightPx(this)));
        View statusLine=new View(this);statusLine.setBackgroundColor(0xff252525);screen.addView(statusLine,new LinearLayout.LayoutParams(-1,dp(1)));
        screen.addView(root,new LinearLayout.LayoutParams(-1,0,1));setContentView(screen);
        railWindow=new PopupWindow(rail,railWidth,1,false);railWindow.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff000000));railWindow.setTouchable(true);railWindow.setOutsideTouchable(false);railWindow.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        railSpace.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->positionRail());root.post(this::positionRail);
        columns.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)layoutPanes();});
        shell=new ShellAccess(this,new ShellAccess.Listener(){
            public void status(String message){shellStatus=message;log(message);updateAccess();}
            public void ready(IBinder service){if(!isFinishing()&&!isDestroyed())startBackend();else shell.stop();}
            public void disconnected(){externalLaunchPending=false;stopAutomaticCamera();if(backend!=null){backend.release();backend=null;}prefs.edit().putBoolean("enabled",false).apply();updateAccess();}
        });
        layoutPanes();restoreSelections();applyFullscreen();updateAccess();readCameraGeometry();
        turnPolicy.configure(prefs.getInt("direct_turn_left",0),prefs.getInt("direct_turn_right",0));
        if(prefs.getBoolean("enabled",false))root.post(()->shell.start(prefs.getInt("adb_port",5555)));
    }
    private void restoreSelections(){
        String[][] defaults={{"com.google.android.youtube","com.spotify.music","com.google.android.apps.youtube.music"},{"com.google.android.apps.maps","com.waze","com.autonavi.amapauto"}};
        for(int i=0;i<2;i++){
            ComponentName c=ComponentName.unflattenFromString(prefs.getString("app"+i,""));
            if(c==null)for(String pkg:defaults[i]){Intent intent=getPackageManager().getLaunchIntentForPackage(pkg);if(intent!=null){c=intent.getComponent();break;}}
            if(c!=null)try{ActivityInfo info=getPackageManager().getActivityInfo(c,0);panes[i].selection(c,info.loadLabel(getPackageManager()).toString());panes[i].message("Hold Apps → Connect windows",false);}catch(PackageManager.NameNotFoundException e){panes[i].message("Previously selected app is not installed",false);}
        }
    }
    private void updateAccess(){
        if(settingsStatus!=null)settingsStatus.setText(backend!=null?"Connected · two independent app displays":shellStatus);
        if(connectionButton!=null)connectionButton.setText(backend!=null?"Disconnect windows":shell!=null&&shell.connecting()?"Cancel connection":"Connect windows");
    }
    private void enableWindows(){
        if(backend!=null||shell.connecting()){
            externalLaunchPending=false;if(backend!=null){backend.release();backend=null;}shell.stop();shellStatus="Disconnecting · moving hosted apps to main display";prefs.edit().putBoolean("enabled",false).apply();updateAccess();return;
        }
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(24),dp(6),dp(24),dp(6));
        TextView explain=text("No Shizuku required. DualPane connects only to this unit’s loopback ADB, asks Android to authorize its own key, then starts a shell display helper.\n\nFirst enable the vendor’s TCP/network ADB option, or once from an authorized computer run: adb tcpip 5555\n\nThis cannot enable debugging or grant itself shell access. Android’s wireless pairing/TLS ports are not supported in this build. No root is requested.\n\nApprove the Android debugging prompt if shown. Reconnect after reboot if necessary. Use a trusted network: TCP ADB can expose debugging on the network. Disable network ADB when finished.\n\nTest while parked. Keep the stock launcher. Previously hosted tasks are preserved on the main display and reclaimed on reconnect. Unrelated tasks are not moved automatically.",14,0xffdce4e5);box.addView(explain);
        EditText port=new EditText(this);port.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);port.setSingleLine();port.setHint("Local TCP ADB port");port.setText(String.valueOf(prefs.getInt("adb_port",5555)));box.addView(port);
        ScrollView scroll=new ScrollView(this);scroll.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Authorize shell access").setView(scroll).setPositiveButton("Connect & enable",null).setNegativeButton("Cancel",null).setNeutralButton("Developer settings",(d,w)->{try{startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));}catch(Exception e){Toast.makeText(this,"Developer settings unavailable; check vendor settings",Toast.LENGTH_LONG).show();}}).create();
        dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{int value=Integer.parseInt(port.getText().toString());if(value<1||value>65535)throw new IllegalArgumentException();prefs.edit().putInt("adb_port",value).apply();dialog.dismiss();shell.start(value);}catch(IllegalArgumentException e){port.setError("Enter a port from 1 to 65535");}
        }));dialog.show();
    }
    private void startBackend(){
        if(updatePreparing||backend!=null||!shell.ready()||isFinishing())return;
        try{backend=new VirtualDisplayBackend(this,shell.binder());prefs.edit().putBoolean("enabled",true).apply();log("Virtual-display backend connected; no mode 7");updateAccess();for(int i=0;i<2;i++)if(panes[i].component!=null&&!(i==0&&cameraShowing)){if(restoreWhenConnected[i]){restoreWhenConnected[i]=false;backend.restore(i,panes[i].component);}else open(i);}}
        catch(Exception|LinkageError error){backendFailed(Hidden.error(error));}
    }
    void backendFailed(String reason){externalLaunchPending=false;if(backend!=null)backend.release();backend=null;if(shell!=null)shell.stop();prefs.edit().putBoolean("enabled",false).apply();shellStatus="Embedding unavailable · "+reason;log(reason);updateAccess();for(PaneView p:panes)p.message("Embedding unavailable. See Diagnostics.",false);}
    void problem(int pane,String reason){log("Pane "+pane+": "+reason);panes[pane].message(reason,false);}
    void log(String message){if(events.size()==20)events.removeFirst();events.addLast(message);android.util.Log.i("DualPane",message);}
    private boolean releasedExternally(int pane){return panes[pane].component!=null&&panes[pane].component.getPackageName().equals(prefs.getString("external_package"+pane,""));}
    private void externalMessage(int pane){panes[pane].message("Opened outside DualPane. Tap "+(pane==0?"Music":"Navigation")+" to bring it back into this window.",false);}
    void paneRestored(int pane){prefs.edit().remove("external_package"+pane).apply();log("Restored pane · "+panes[pane].appLabel);}
    void open(int pane){if(externalLaunchPending||pane==0&&cameraShowing)return;if(panes[pane].component==null){choose(pane);return;}if(releasedExternally(pane)){externalMessage(pane);return;}if(backend==null){enableWindows();return;}backend.launch(pane,panes[pane].component);}
    void focusPane(int pane){if(pane==1&&cameraShowing){Toast.makeText(this,"Camera size is locked. Tap Music before resizing, or double-tap Navigation to leave camera view.",Toast.LENGTH_LONG).show();return;}if(pane==0){cancelAutomaticByUser();leaveCamera();}layout.focus(pane);prefs.edit().putInt("split",layout.split).putBoolean("music_video_ratio",layout.musicVideo).apply();layoutPanes();log(pane==0?"Music · 16:9 video layout":"Navigation bias · 35/65");ensurePane(pane);}
    void fullApp(int pane){cancelAutomaticByUser();leaveCamera();layout.full(pane);layoutPanes();log("Full content area · "+panes[pane].appLabel);ensurePane(pane);}
    void camera(){cancelAutomaticByUser();showCamera();}
    private boolean showCamera(){
        if(getDisplay().getDisplayId()!=0){Toast.makeText(this,"The firmware 360 window supports the primary display only",Toast.LENGTH_LONG).show();return false;}
        try{ApplicationInfo info=getPackageManager().getApplicationInfo(CAMERA_PACKAGE,0);if(!info.enabled)throw new PackageManager.NameNotFoundException();}
        catch(PackageManager.NameNotFoundException e){Toast.makeText(this,"Firmware 360 camera app is not installed or enabled",Toast.LENGTH_LONG).show();return false;}
        if(!cameraShowing){cameraShowing=true;if(backend!=null)backend.closePane(0);panes[0].appName.setText("360 camera");panes[0].message("Requesting firmware camera view…\nTap Music to return",false);}
        layout.restore();layoutPanes();queueCameraBounds();return true;
    }
    private void leaveCamera(){
        if(!cameraShowing)return;cameraShowing=false;directShowing=false;directPreview.stop();chromeHandler.removeCallbacks(cameraUpdate);hideCameraWindow();
        panes[0].appName.setText(panes[0].appLabel);panes[0].message("Hold Apps → Connect windows",false);
        if(started&&backend!=null&&panes[0].component!=null)open(0);rail.selection(layout);
    }
    boolean cameraShowing(){return cameraShowing;}
    private void startTurnSignals(){
        if(!started||turnClient!=null||(cameraScanDialog==null&&turnPolicy.left==0&&turnPolicy.right==0))return;
        turnClient=new TurnSignalClient(this,new TurnSignalClient.Listener(){
            public void state(String text){turnStatus=text;log(text);updateCameraSettings();}
            public void lost(){lastCameraDirection=-1;turnPolicy.clear();stopAutomaticCamera();if(cameraScanDialog!=null)cameraScanDialog.cancel("Vehicle signal connection lost");}
            public void flags(int value){
                turnPolicy.update(value,SystemClock.elapsedRealtime());int side=TurnCameraPolicy.direction(value);
                lastCameraDirection=side;
                if(cameraScanDialog!=null&&(side==-2||side==3))cameraScanDialog.cancel("Reverse or hazards active");
                turnReading=(side==-2?"Reverse":side==3?"Both indicators / hazards":side==1?"Left":side==2?"Right":side==0?"Indicators off":"Unknown")+" · 0x"+Integer.toHexString(value);
                log("Main/134 "+turnReading);updateCameraSettings();evaluateAutomaticCamera();
            }
        });turnClient.start();
    }
    private void stopTurnSignals(){if(turnClient!=null){turnClient.close();turnClient=null;}turnPolicy.clear();turnReading="No signal received";}
    private void evaluateAutomaticCamera(){
        // Advance off-delay / manual re-arm even while a settings panel is open.
        int signalDesired=turnPolicy.desired(SystemClock.elapsedRealtime());
        int desired=started&&resumed&&!cameraSettingsOpen&&!pickerOpen&&settingsDialog==null&&cameraScanDialog==null?signalDesired:0;
        if(desired==0){stopAutomaticCamera();autoAttempt=0;return;}
        if(!shell.ready())return;
        if(desired==automaticCommand||desired==autoAttempt)return;
        autoAttempt=desired;
        if(automaticCommand==0){
            // The explicit stock 360 button has priority over automatic previews.
            if(cameraShowing&&!directShowing)return;
            automaticExpanded=layout.expanded;
            cameraShowing=true;directShowing=true;
            if(backend!=null)backend.closePane(0);
            layout.restore();layoutPanes();
        }
        automaticCommand=desired;
        String id=prefs.getString("raw_camera_"+desired,DirectCameraSpec.defaultId(desired));
        directPreview.start(shell.binder(),id,DirectCameraSpec.name(desired)+" camera");
        log("Direct camera requested: "+id+" · "+DirectCameraSpec.name(desired));
    }
    private void stopAutomaticCamera(){
        if(automaticCommand==0)return;
        automaticCommand=0;
        if(directShowing){leaveCamera();layout.expanded=automaticExpanded;layoutPanes();}
    }
    private void cancelAutomaticByUser(){turnPolicy.suppress();stopAutomaticCamera();autoAttempt=0;}
    private void updateCameraSettings(){
        if(leftCameraRow!=null)leftCameraRow.setText("Left indicator: "+DirectCameraSpec.name(turnPolicy.left));
        if(rightCameraRow!=null)rightCameraRow.setText("Right indicator: "+DirectCameraSpec.name(turnPolicy.right));
        if(cameraSignalStatus!=null)cameraSignalStatus.setText(turnStatus+"\n"+turnReading);
    }
    private void cameraSettings(){
        cancelAutomaticByUser();leaveCamera();cameraSettingsOpen=true;
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(24),dp(8),dp(24),dp(12));
        TextView info=text("Direct raw camera in the Music pane, using the authorized shell connection. No stitching or stock 360 overlay requests.\nReverse and hazards release the camera. Off leaves that indicator unchanged.\n\nA camera owned by the stock app may be unavailable. DualPane never stops that app. These feeds have no calibrated parking guidelines.",14,0xffaaaaaa);box.addView(info);
        leftCameraRow=settingsRow(box,"",()->chooseTurnView(true));
        rightCameraRow=settingsRow(box,"",()->chooseTurnView(false));
        settingsRow(box,"Raw channel IDs (front / rear / left / right)",this::editRawCameraIds);
        settingsRow(box,"Inspect available camera channels",()->{
            if(!shell.ready()){Toast.makeText(this,"Connect the shell helper first",Toast.LENGTH_LONG).show();return;}
            directPreview.inventory(shell.binder(),result->{if(!isFinishing())new AlertDialog.Builder(this).setTitle("Camera2 inventory · read only").setMessage(result).setPositiveButton("Close",null).show();});
        });
        settingsRow(box,"Diagnose all available cameras",this::startCameraScan);
        cameraSignalStatus=text("",13,0xffcccccc);cameraSignalStatus.setPadding(0,dp(12),0,dp(8));box.addView(cameraSignalStatus);updateCameraSettings();
        TextView status=text("Settings take effect on the next turn after indicators are off.\nReturns after indicators stay off for 1.2 seconds. Pauses after 30 seconds without a signal update. Tap Music to cancel until the indicators turn off.\n\nConfigure while parked; live camera/reverse operation still needs head-unit testing.",13,0xff999999);status.setPadding(0,dp(12),0,dp(8));box.addView(status);
        ScrollView scroll=new ScrollView(this);scroll.addView(box);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Direct indicator cameras").setView(scroll).setNegativeButton("Close",null).create();
        d.setOnDismissListener(v->{cameraSettingsOpen=false;leftCameraRow=null;rightCameraRow=null;cameraSignalStatus=null;});d.show();
    }
    private void startCameraScan(){
        if(cameraScanDialog!=null)return;
        if(!shell.ready()){Toast.makeText(this,"Connect the shell helper first",Toast.LENGTH_LONG).show();return;}
        if(lastCameraDirection==-2||lastCameraDirection==3){Toast.makeText(this,"Turn off reverse / hazards before diagnostics",Toast.LENGTH_LONG).show();return;}
        AlertDialog confirmation=new AlertDialog.Builder(this).setTitle("Automatic camera diagnostics")
            .setMessage("Run only while parked, outside reverse. This actively opens free camera channels, one at a time, for up to 12 seconds per supported YUV / PRIVATE test. Busy and unknown channels are skipped.\n\nNo stock app is stopped and no images are saved. A report is saved to /sdcard/DualPane/. Reverse/hazard cancellation depends on receiving vehicle signals. Stop immediately if stock camera operation is affected.")
            .setNegativeButton("Cancel",null).setPositiveButton("Start scan",(d,w)->{
                if(!resumed||!shell.ready()||lastCameraDirection==-2||lastCameraDirection==3)return;
                cancelAutomaticByUser();leaveCamera();directPreview.stop();
                cameraScanDialog=new CameraScanDialog(this,shell.binder(),()->{cameraScanDialog=null;if(turnPolicy.left==0&&turnPolicy.right==0)stopTurnSignals();});
                cameraScanDialog.show();startTurnSignals();
            }).create();
        confirmation.show();confirmation.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff000000));
    }
    private void chooseTurnView(boolean left){
        if(settingsDialog!=null){
            CarSettingsDialog ui=settingsDialog;
            ui.detail(left?"Left indicator camera":"Right indicator camera",box->{
                int current=left?turnPolicy.left:turnPolicy.right;
                String[] names={"Off","Front camera","Rear camera","Left camera","Right camera"};
                for(int i=0;i<TurnCameraPolicy.COMMANDS.length;i++){
                    final int selected=TurnCameraPolicy.COMMANDS[i];
                    ui.row(box,names[i],i==0?"Do not change the Music window":"Show the direct raw camera feed",selected==current?"Selected":"",()->{setTurnView(left,selected);ui.select(2);});
                }
            });return;
        }
        int current=left?turnPolicy.left:turnPolicy.right,index=0;for(int i=0;i<TurnCameraPolicy.COMMANDS.length;i++)if(current==TurnCameraPolicy.COMMANDS[i])index=i;
        new AlertDialog.Builder(this).setTitle(left?"Left indicator view":"Right indicator view")
            .setSingleChoiceItems(new String[]{"Off","Front · raw feed","Rear · raw feed","Left · raw feed","Right · raw feed"},index,(d,which)->{
                setTurnView(left,TurnCameraPolicy.COMMANDS[which]);d.dismiss();
            }).setNegativeButton("Cancel",null).show();
    }
    private void setTurnView(boolean left,int selected){
        prefs.edit().putInt(left?"direct_turn_left":"direct_turn_right",selected).apply();turnPolicy.configure(prefs.getInt("direct_turn_left",0),prefs.getInt("direct_turn_right",0));
        if(turnPolicy.left==0&&turnPolicy.right==0){stopTurnSignals();turnStatus="Automation off";}else startTurnSignals();
        updateCameraSettings();Toast.makeText(this,(left?"Left: ":"Right: ")+DirectCameraSpec.name(selected),Toast.LENGTH_SHORT).show();
    }
    private void editRawCameraIds(){
        if(settingsDialog!=null){
            CarSettingsDialog ui=settingsDialog;
            ui.detail("Camera channel IDs",box->{
                ui.note(box,"Camera2 channel numbers, not stitched-view commands. Valid IDs: 0–63.");
                int[] directions={1,2,5,6};EditText[] fields=new EditText[4];
                for(int i=0;i<4;i++){
                    int direction=directions[i];LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);
                    TextView label=ui.text(DirectCameraSpec.name(direction),22,0xffffffff);line.addView(label,new LinearLayout.LayoutParams(0,dp(72),1));
                    fields[i]=new EditText(this);fields[i].setTextSize(26);fields[i].setSingleLine();fields[i].setGravity(Gravity.CENTER);fields[i].setInputType(InputType.TYPE_CLASS_NUMBER);fields[i].setContentDescription(DirectCameraSpec.name(direction)+" camera ID");fields[i].setText(prefs.getString("raw_camera_"+direction,DirectCameraSpec.defaultId(direction)));line.addView(fields[i],new LinearLayout.LayoutParams(dp(160),dp(64)));box.addView(line);
                }
                box.addView(ui.button("Save camera IDs",()->{
                    SharedPreferences.Editor edit=prefs.edit();
                    for(int i=0;i<fields.length;i++){String id=fields[i].getText().toString().trim();if(!DirectCameraSpec.validId(id)){fields[i].setError("Camera ID must be 0–63");return;}edit.putString("raw_camera_"+directions[i],id);}
                    edit.apply();hideDpiKeyboard(fields[0]);ui.select(2);
                }),new LinearLayout.LayoutParams(-1,dp(64)));
            });return;
        }
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(24),dp(8),dp(24),dp(8));
        int[] directions={1,2,5,6};EditText[] fields=new EditText[4];
        for(int i=0;i<4;i++){
            int d=directions[i];box.addView(text(DirectCameraSpec.name(d)+" camera ID",14,0xffaaaaaa));
            fields[i]=new EditText(this);fields[i].setSingleLine();fields[i].setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            fields[i].setText(prefs.getString("raw_camera_"+d,DirectCameraSpec.defaultId(d)));box.addView(fields[i]);
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Raw Camera2 IDs · not view commands").setView(scroll).setPositiveButton("Save",null).setNegativeButton("Cancel",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->{
            android.content.SharedPreferences.Editor edit=prefs.edit();
            for(int i=0;i<4;i++){
                String id=fields[i].getText().toString().trim();
                if(!DirectCameraSpec.validId(id)){fields[i].setError("Camera ID must be 0–63");return;}
                edit.putString("raw_camera_"+directions[i],id);
            }
            edit.apply();dialog.dismiss();
        }));dialog.show();
    }
    private void readCameraGeometry(){
        new Thread(()->{
            int tw=readProperty("persist.syu.fourcamera2.testx"),th=readProperty("persist.syu.fourcamera2.testy");
            int bw=readProperty("sys.lsec.navi_bar_width"),bh=readProperty("sys.lsec.navi_bar_height");
            runOnUiThread(()->{if(isDestroyed())return;cameraTestWidth=tw;cameraTestHeight=th;cameraBarWidth=bw;cameraBarHeight=bh;cameraGeometryReady=true;queueCameraBounds();});
        },"Camera-geometry").start();
    }
    private static int readProperty(String key){
        java.lang.Process process=null;
        try{process=new ProcessBuilder("/system/bin/getprop",key).start();
            if(!process.waitFor(1,java.util.concurrent.TimeUnit.SECONDS))return 0;
            try(java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(process.getInputStream()))){
                String value=reader.readLine();return value==null?0:Math.max(0,Integer.parseInt(value.trim()));
            }
        }catch(Exception ignored){return 0;}finally{if(process!=null)process.destroy();}
    }
    private void queueCameraBounds(){chromeHandler.removeCallbacks(cameraUpdate);if(cameraShowing&&!directShowing&&started&&!cameraSent&&cameraGeometryReady)chromeHandler.postDelayed(cameraUpdate,600);}
    private void updateCameraBounds(){
        if(!cameraShowing||directShowing||!started||!panes[0].isShown()||cameraSent||!cameraGeometryReady)return;
        int[] xy=new int[2];panes[0].getLocationOnScreen(xy);android.graphics.Point screen=new android.graphics.Point();getDisplay().getRealSize(screen);
        int sw=(cameraTestWidth>0&&cameraTestHeight>0?cameraTestWidth:screen.x)-cameraBarWidth;
        int sh=(cameraTestWidth>0&&cameraTestHeight>0?cameraTestHeight:screen.y)-cameraBarHeight;
        int[] bounds=CameraPaneBounds.fitRequest(xy[0],xy[1],panes[0].getWidth(),panes[0].getHeight(),sw,sh);
        if(bounds==null){panes[0].message("Camera pane exceeds firmware display bounds.\nUse Music to return; check vendor display configuration.",false);hideCameraWindow();return;}
        // Freeze placement for this session. Inset/focus callbacks must never
        // hide/reopen the camera or fight the vendor's own window sizing.
        Intent request=new Intent("FOURCAMERA2_BROADCAST_RECV").setPackage(CAMERA_PACKAGE).putExtra("KEY_TYPE",10000).putExtra("SHOW",true)
            .putExtra("POS_X",bounds[0]).putExtra("POS_Y",bounds[1]).putExtra("POS_W",bounds[2]).putExtra("POS_H",bounds[3]);
        try{sendBroadcast(request);cameraSent=true;lastCameraBounds=bounds;log("360 placement requested: "+Arrays.toString(bounds)+"; rendering not acknowledged");}
        catch(SecurityException e){panes[0].message("Camera placement denied: "+Hidden.error(e),false);}
    }
    private void hideCameraWindow(){
        if(!cameraSent)return;
        try{sendBroadcast(new Intent("FOURCAMERA2_BROADCAST_RECV").setPackage(CAMERA_PACKAGE).putExtra("KEY_TYPE",10000).putExtra("SHOW",false));}
        catch(SecurityException e){log("Camera release denied: "+Hidden.error(e));}
        cameraSent=false;
    }
    private void ensurePane(int pane){
        if(externalLaunchPending)return;
        if(panes[pane].component==null){choose(pane);return;}
        if(backend!=null)backend.restore(pane,panes[pane].component);
        else{restoreWhenConnected[pane]=true;if(!shell.connecting())enableWindows();}
    }
    private void layoutPanes(){
        if(compactVisible)layout.restore(); // Compact mode always keeps three equal columns.
        divider.setVisibility(layout.expanded<0?View.VISIBLE:View.GONE);
        int width=Math.max(0,columns.getWidth()-columns.getPaddingLeft()-columns.getPaddingRight()-(layout.expanded<0?dp(6):0));
        int height=Math.max(0,columns.getHeight()-columns.getPaddingTop()-columns.getPaddingBottom());
        int musicWidth=layout.musicWidth(width,height,dp(240));
        if(compactVisible&&root.getWidth()>0){
            int area=root.getWidth()-railSpace.getWidth()-dp(1);
            // Use the full original two-pane area, never the already-shrunken columns.
            int originalWidth=Math.max(0,area-dp(6)*3);
            CompactPaneLayout sizes=CompactPaneLayout.calculate(originalWidth,dp(6));
            int frameWidth=sizes.dashboard+dp(6);
            if(compactFrame.getLayoutParams().width!=frameWidth)compactFrame.setLayoutParams(new LinearLayout.LayoutParams(frameWidth,-1));
            width=sizes.music+sizes.map+(layout.expanded>=0?dp(6):0);musicWidth=sizes.music;
        }else if(!compactVisible&&compactFrame.getLayoutParams().width!=0)compactFrame.setLayoutParams(new LinearLayout.LayoutParams(0,-1));
        for(int i=0;i<2;i++){
            panes[i].setVisibility(layout.shown(i)?View.VISIBLE:View.GONE);
            panes[i].setLayoutParams(width>0?new LinearLayout.LayoutParams(layout.expanded>=0?width:i==0?musicWidth:width-musicWidth,-1):new LinearLayout.LayoutParams(0,-1,i==0?layout.split:100-layout.split));
        }
        rail.selection(layout);
        columns.post(()->{if(backend!=null)backend.refresh();refreshChrome();queueCameraBounds();});
    }
    boolean compactDashboardShown(){return compactVisible;}
    boolean dashboardOnPrimary(){return prefs.getBoolean("dashboard_primary",false);}
    void toggleDashboardScreen(){
        if(dashboardOnPrimary()){
            boolean show=prefs.getBoolean("dashboard_hidden",false);
            prefs.edit().putBoolean("dashboard_hidden",!show).apply();applyDashboardPlacement();
        }else dashboardScreen.toggle();
        refreshChrome();
    }
    void switchDashboardDisplay(){
        prefs.edit().putBoolean("dashboard_primary",!dashboardOnPrimary()).apply();
        applyDashboardPlacement();
        Toast.makeText(this,"MyPorsche · "+(dashboardOnPrimary()?"Primary screen":"Secondary screen")+(prefs.getBoolean("dashboard_hidden",false)?" · Hidden":""),Toast.LENGTH_SHORT).show();
    }
    private void showDashboard(){prefs.edit().putBoolean("dashboard_hidden",false).apply();applyDashboardPlacement();}
    private void applyDashboardPlacement(){
        setCompactDashboard(false);
        if(dashboardOnPrimary()){
            dashboardScreen.hide(()->{if(dashboardOnPrimary()&&!prefs.getBoolean("dashboard_hidden",false))setCompactDashboard(true);refreshChrome();});
        }else if(prefs.getBoolean("dashboard_hidden",false))dashboardScreen.hide(null);
        else dashboardScreen.show();
        refreshChrome();
    }
    IBinder dashboardHelper(){return shell==null?null:shell.binder();}
    void toggleCompactDashboard(){
        setCompactDashboard(!compactVisible);
    }
    private void setCompactDashboard(boolean visible){
        if(compactVisible==visible)return;
        compactVisible=visible;prefs.edit().putBoolean("compact_dashboard",compactVisible).apply();
        compactFrame.setVisibility(compactVisible?View.VISIBLE:View.GONE);
        if(compactVisible){layout.restore();if(started)compactDashboard.start();}else compactDashboard.stop();
        layoutPanes();log("Compact MyPorsche "+(compactVisible?"shown":"hidden"));
    }
    private void updateCompactWidth(){
        if(compactFrame==null||railSpace==null)return;
        layoutPanes();
    }
    static final class App implements AppPickerOrder.Entry {
        ComponentName component;String label,pkg;int category;
        App(ResolveInfo r,PackageManager pm){component=new ComponentName(r.activityInfo.packageName,r.activityInfo.name);label=r.loadLabel(pm).toString();pkg=r.activityInfo.packageName;category=r.activityInfo.applicationInfo.category;}
        public String id(){return component.flattenToString();}
        public String label(){return label;}
        public String packageName(){return pkg;}
        public boolean suggested(int pane){return pane==0?(category==ApplicationInfo.CATEGORY_AUDIO||AppPickerOrder.knownMusic(pkg)):(category==ApplicationInfo.CATEGORY_MAPS||AppPickerOrder.knownNavigation(pkg));}
        public String toString(){return label+"\n"+pkg;}
    }
    void launchApp(App selected){
        if(externalLaunchPending)return;
        boolean hosted=false;SharedPreferences.Editor edit=prefs.edit();
        for(int i=0;i<2;i++)if(panes[i].component!=null&&panes[i].component.getPackageName().equals(selected.pkg)){
            hosted=true;edit.putString("external_package"+i,selected.pkg);
        }
        // Persist before release, so lifecycle/camera restoration or a restarted
        // launcher cannot silently reclaim an app the user opened normally.
        edit.apply();externalLaunchPending=true;
        Runnable launch=()->{
            externalLaunchPending=false;
            for(int i=0;i<2;i++)if(releasedExternally(i))externalMessage(i);
            if(isFinishing()||isDestroyed()||!resumed)return;
            try{
                ActivityOptions options=ActivityOptions.makeBasic();options.setLaunchDisplayId(Display.DEFAULT_DISPLAY);
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(selected.component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),options.toBundle());
                log("Normal app launch on primary display · "+selected.pkg);
            }catch(Exception e){Toast.makeText(this,"Cannot open "+selected.label+": "+Hidden.error(e),Toast.LENGTH_LONG).show();}
        };
        if(hosted&&backend!=null)backend.releaseApp(selected.pkg,launch,error->{
            externalLaunchPending=false;
            log("App release failed · "+error);
            Toast.makeText(this,"Could not release "+selected.label+": "+error,Toast.LENGTH_LONG).show();
        });else launch.run();
    }
    private TextView settingsRow(LinearLayout parent,String label,Runnable action){
        TextView row=text(label,20,0xffeeeeee);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(16),dp(10),dp(16),dp(10));row.setMinHeight(dp(72));row.setFocusable(true);row.setBackgroundColor(0xff111417);row.setOnClickListener(v->action.run());parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
        View line=new View(this);line.setBackgroundColor(0xff222222);parent.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));return row;
    }
    private void closeSettings(){if(settingsDialog!=null)settingsDialog.dismiss();}
    int paneDpi(int pane){return PaneDpi.effective(prefs.getInt(PaneDpi.key(pane),0),getResources().getDisplayMetrics().densityDpi);}
    void savePaneDpi(int pane,int dpi){
        if(dpi!=0&&!PaneDpi.valid(dpi))throw new IllegalArgumentException("DPI must be 72–1000");
        SharedPreferences.Editor edit=prefs.edit();
        if(dpi==0)edit.remove(PaneDpi.key(pane));else edit.putInt(PaneDpi.key(pane),dpi);
        edit.apply();
        // Reconfigure the existing display only. Do not relaunch or evict either app.
        if(backend!=null)backend.refresh();
    }
    private String dpiLabel(int pane){
        boolean custom=PaneDpi.valid(prefs.getInt(PaneDpi.key(pane),0));
        return (pane==0?"Music DPI":"Maps / Navigation DPI")+" · "+(custom?"":"System · ")+paneDpi(pane);
    }
    void editPaneDpi(int pane){
        if(settingsDialog==null)settings();
        final CarSettingsDialog dialog=settingsDialog;settingsStatus=null;connectionButton=null;
        dialog.detail(pane==0?"Music display size":"Navigation display size",box->{
            dialog.note(box,"Lower DPI shows more content. Higher DPI makes controls larger. Changes affect only this app window; it may reload. Configure while parked.");
            EditText input=new EditText(this);input.setSingleLine();input.setTextSize(30);input.setGravity(Gravity.CENTER);input.setInputType(InputType.TYPE_CLASS_NUMBER);input.setTextColor(0xffffffff);input.setText(String.valueOf(paneDpi(pane)));input.setSelectAllOnFocus(true);input.setHint("72–1000 DPI");input.setContentDescription("Window DPI");input.setTag("settings-dpi-input");
            LinearLayout stepper=new LinearLayout(this);
            TextView minus=dialog.button("− 20",()->stepDpi(input,-20)),plus=dialog.button("+ 20",()->stepDpi(input,20));
            stepper.addView(minus,new LinearLayout.LayoutParams(dp(128),dp(64)));stepper.addView(input,new LinearLayout.LayoutParams(0,dp(64),1));stepper.addView(plus,new LinearLayout.LayoutParams(dp(128),dp(64)));box.addView(stepper);
            LinearLayout presets=new LinearLayout(this);presets.setPadding(0,dp(8),0,dp(8));
            for(int dpi:new int[]{160,200,240,320}){TextView button=dialog.button(String.valueOf(dpi),()->input.setText(String.valueOf(dpi)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(60),1);lp.setMargins(dp(4),0,dp(4),0);presets.addView(button,lp);}box.addView(presets);
            LinearLayout actions=new LinearLayout(this);
            TextView reset=dialog.button("System default · "+getResources().getDisplayMetrics().densityDpi,()->{savePaneDpi(pane,0);hideDpiKeyboard(input);dialog.select(0);});
            TextView apply=dialog.button("Apply DPI",()->{try{savePaneDpi(pane,PaneDpi.parse(input.getText().toString()));hideDpiKeyboard(input);dialog.select(0);}catch(IllegalArgumentException e){input.setError("Enter a whole number from 72 to 1000");}});apply.setTag("settings-dpi-apply");
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(64),1);lp.rightMargin=dp(12);actions.addView(reset,lp);actions.addView(apply,new LinearLayout.LayoutParams(0,dp(64),1));box.addView(actions);
        });
    }
    private void stepDpi(EditText input,int amount){try{int value=PaneDpi.parse(input.getText().toString());input.setText(String.valueOf(Math.max(PaneDpi.MIN,Math.min(PaneDpi.MAX,value+amount))));}catch(IllegalArgumentException e){input.setError("Enter a whole number from 72 to 1000");}}
    private void hideDpiKeyboard(View input){((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(),0);}
    void systemSettings(){
        cancelAutomaticByUser();closeSettings();
        try{startActivity(new Intent(Settings.ACTION_SETTINGS),ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());}
        catch(Exception e){Toast.makeText(this,"Android settings unavailable",Toast.LENGTH_LONG).show();}
    }
    void settings(){
        cancelAutomaticByUser();leaveCamera();
        if(settingsDialog!=null&&settingsDialog.isShowing())return;
        settingsDialog=new CarSettingsDialog(this,settingsSection,this::settingsSection);
        if(railWindow!=null)railWindow.dismiss();
        settingsDialog.setOnDismissListener(d->{settingsDialog=null;settingsStatus=null;connectionButton=null;cameraSettingsOpen=false;leftCameraRow=null;rightCameraRow=null;cameraSignalStatus=null;if(started&&!isDestroyed())root.post(this::positionRail);});
        settingsDialog.show();updateAccess();
    }
    // Overlay the viewer as a separate task on the existing display. YouTube
    // stays underneath and becomes visible again when the viewer finishes.
    private final BroadcastReceiver castReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            String request = intent.getStringExtra("castInvitation");
            if (request == null || request.length() != 36) return;
            if (!started || backend == null || cameraShowing || directShowing || updatePreparing ||
                    externalLaunchPending || settingsDialog != null || appDrawer != null) return;
            for (PaneView pane : panes) {
                if (!pane.live || !pane.surface.isShown() || pane.component == null ||
                        !"com.google.android.youtube".equals(pane.component.getPackageName())) continue;
                String name = "DualPane-" + android.os.Process.myUid() + "-" + pane.index;
                for (Display display : getSystemService(android.hardware.display.DisplayManager.class).getDisplays()) {
                    if (!name.equals(display.getName()) || !display.isValid() || display.getState() == Display.STATE_OFF) continue;
                    ActivityOptions options = ActivityOptions.makeBasic().setLaunchDisplayId(display.getDisplayId());
                    try {
                        Intent viewer = new Intent().setClassName("mm.technomation.hconnect",
                                "org.kde.kdeconnect.Plugins.RemoteDisplayPlugin.CastPaneActivity")
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK |
                                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                                .putExtra("castInvitation", request);
                        startActivity(viewer, options.toBundle());
                        setResultCode(Activity.RESULT_OK);
                        log("Incoming HConnect cast routed to YouTube display " + display.getDisplayId());
                    } catch (ActivityNotFoundException | SecurityException e) {
                        log("Cannot show incoming cast: " + e.getMessage());
                    }
                    return;
                }
            }
        }
    };

    void openHConnect() {
        ComponentName main = new ComponentName("mm.technomation.hconnect",
                "org.kde.kdeconnect.UserInterface.MainActivity");
        try {
            startActivity(Intent.makeMainActivity(main).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Install HConnect to open it", Toast.LENGTH_LONG).show();
        }
    }

    void shareMedia() {
        if(cameraShowing||directShowing){Toast.makeText(this,"Close the camera view before sharing YouTube",Toast.LENGTH_LONG).show();return;}
        for (PaneView pane : panes) {
            if (!pane.live || pane.component == null ||
                    !"com.google.android.youtube".equals(pane.component.getPackageName())) continue;
            SurfaceView surface = pane.surface;
            Display display = surface.getDisplay();
            android.graphics.Rect visible = new android.graphics.Rect();
            if (display == null || display.getDisplayId() != Display.DEFAULT_DISPLAY ||
                    !surface.isShown() || !surface.getLocalVisibleRect(visible)) continue;
            int[] location = new int[2];
            surface.getLocationOnScreen(location);
            visible.offset(location[0], location[1]);
            android.graphics.Point size = new android.graphics.Point();
            display.getRealSize(size);
            if (!visible.intersect(0, 0, size.x, size.y)) continue;
            Intent cast = new Intent("mm.technomation.hconnect.action.CAST_DUET_PANE")
                    .setPackage("mm.technomation.hconnect")
                    .putExtra("paneBounds", new int[]{visible.left, visible.top,
                            visible.right, visible.bottom, size.x, size.y});
            closeSettings();
            try {
                startActivityForResult(cast, 7302);
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, "Install or update HConnect to cast this pane", Toast.LENGTH_LONG).show();
            } catch (SecurityException e) {
                Toast.makeText(this, "HConnect did not allow media sharing. Check its permissions or update it.", Toast.LENGTH_LONG).show();
            }
            return;
        }
        Toast.makeText(this, "Open YouTube in a launcher window first", Toast.LENGTH_LONG).show();
    }

    private void settingsSection(int section,LinearLayout box){
        settingsSection=section;settingsStatus=null;connectionButton=null;cameraSettingsOpen=section==2;leftCameraRow=null;rightCameraRow=null;cameraSignalStatus=null;
        CarSettingsDialog ui=settingsDialog;
        if(section==0){
            settingsStatus=text("",17,0xffaab3ba);settingsStatus.setPadding(0,0,0,dp(16));box.addView(settingsStatus);
            connectionButton=ui.row(box,"Connect windows","Authorize the display helper for Music and Navigation",null,()->{closeSettings();enableWindows();});
            ui.row(box,"Navigation display size","Scale Maps or your selected navigation app",paneDpi(1)+" DPI",()->editPaneDpi(1));
            ui.row(box,"Music display size","Scale YouTube or your selected music app",paneDpi(0)+" DPI",()->editPaneDpi(0));
            ui.row(box,"Media Share","Tap Share to cast the YouTube pane. Hold Share to open HConnect.",null,this::shareMedia);
            ui.row(box,"Equal window layout","Give Music and Navigation the same width","50 / 50",()->{layout.equal();prefs.edit().putInt("split",50).putBoolean("music_video_ratio",false).apply();layoutPanes();Toast.makeText(this,"Equal window layout applied",Toast.LENGTH_SHORT).show();});
            ui.row(box,"Reload selected apps","Reconnect the apps selected for both windows",null,()->{closeSettings();if(externalLaunchPending)return;prefs.edit().remove("external_package0").remove("external_package1").apply();if(backend==null){enableWindows();return;}for(int i=0;i<2;i++)if(panes[i].component!=null)open(i);});
            ui.row(box,"Back in Navigation","Send Back to the navigation window",null,()->{if(backend!=null)backend.back(1);});
            ui.row(box,"Back in Music","Send Back to the music window",null,()->{if(backend!=null)backend.back(0);});
            ui.note(box,"Menu gestures: tap to enlarge, double-tap for full app, hold to choose an app.");
        }else if(section==1){
            ui.note(box,dashboardScreen.status());
            boolean automatic=prefs.getBoolean("dashboard_auto",true);
            ui.row(box,"Automatic secondary start","Start on the second screen when that display is selected",automatic?"ON":"OFF",()->{boolean enabled=!prefs.getBoolean("dashboard_auto",true);prefs.edit().putBoolean("dashboard_auto",enabled).apply();if(enabled&&!dashboardOnPrimary())showDashboard();ui.select(1);});
            ui.row(box,"MyPorsche display","Hold the MyPorsche menu button to switch",dashboardOnPrimary()?"PRIMARY":"SECONDARY",()->{switchDashboardDisplay();ui.select(1);});
            ui.row(box,"Open MyPorsche","Show vehicle information on the selected display",null,()->{showDashboard();ui.select(1);});
            ui.note(box,"Tap MyPorsche to show or hide. Hold to move between the primary column and secondary screen. Switching while hidden keeps it hidden.");
        }else if(section==2){
            ui.note(box,"Direct camera feeds in the Music window. Configure while parked. Off leaves an indicator unchanged; reverse and hazards release the camera.");
            leftCameraRow=ui.row(box,"Left indicator","Select the raw camera view for a left turn",null,()->chooseTurnView(true));
            rightCameraRow=ui.row(box,"Right indicator","Select the raw camera view for a right turn",null,()->chooseTurnView(false));
            ui.row(box,"Camera channel IDs","Assign front, rear, left and right Camera2 channels",null,this::editRawCameraIds);
            ui.row(box,"Camera diagnostics","Inventory, automatic scan and advanced camera information",null,()->{closeSettings();cameraSettings();});
            cameraSignalStatus=text("",17,0xffaab3ba);box.addView(cameraSignalStatus);updateCameraSettings();
            ui.note(box,"Camera ownership and availability depend on firmware. DualPane does not stop the stock camera app. Raw feeds have no calibrated parking guidelines.");
        }else{
            ui.note(box,"DualPane "+UpdateManager.get(this).version()+"  ·  Local launcher settings");
            ui.row(box,"App updates","Check, download and open the Android installer",null,()->{closeSettings();startActivity(new Intent(this,UpdateActivity.class));});
            ui.row(box,"Android settings","Open the head unit’s system settings",null,this::systemSettings);
            ui.row(box,"Diagnostics & Home","Connection details and default launcher settings",null,()->{closeSettings();diagnostics();});
            ui.row(box,"Export stability report","Save a report to Downloads on this device",null,()->((LauncherApplication)getApplication()).export(path->{if(!isDestroyed())Toast.makeText(this,path,Toast.LENGTH_LONG).show();}));
        }
        updateAccess();
    }
    private ArrayList<App> installedApps(){
        List<ResolveInfo> result=getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0);
        ArrayList<App> all=new ArrayList<>();Set<ComponentName> seen=new HashSet<>();
        for(ResolveInfo r:result)if(r.activityInfo.exported&&r.activityInfo.enabled&&!r.activityInfo.packageName.equals(getPackageName())){App item=new App(r,getPackageManager());if(seen.add(item.component))all.add(item);}
        return all;
    }
    void showApps(){
        if(appDrawer!=null)return;
        cancelAutomaticByUser();leaveCamera();closeSettings();pickerOpen=true;
        appDrawer=new AppDrawerDialog(this,prefs,installedApps());
        if(railWindow!=null)railWindow.dismiss();
        appDrawer.setOnDismissListener(d->{appDrawer=null;pickerOpen=false;if(started&&!isDestroyed())root.post(this::positionRail);});
        appDrawer.show();
    }
    void choose(int pane){
        if(externalLaunchPending||appDrawer!=null)return;
        if(pane<0){showApps();return;}
        cancelAutomaticByUser();leaveCamera();closeSettings();pickerOpen=true;
        appDrawer=new AppDrawerDialog(this,prefs,installedApps(),pane);
        if(railWindow!=null)railWindow.dismiss();
        appDrawer.setOnDismissListener(d->{appDrawer=null;pickerOpen=false;if(started&&!isDestroyed())root.post(this::positionRail);});
        appDrawer.show();
    }
    boolean selectPaneApp(int pane,App selected){
        if(externalLaunchPending||pane<0||pane>1)return false;
        int other=1-pane;
        if(panes[other].component!=null&&panes[other].component.getPackageName().equals(selected.pkg)){Toast.makeText(this,"Use different apps in the two panes",Toast.LENGTH_LONG).show();return false;}
        if(backend!=null)backend.closePane(pane);
        panes[pane].selection(selected.component,selected.label);
        prefs.edit().putString("app"+pane,selected.component.flattenToString()).remove("external_package"+pane).apply();
        if(backend!=null)open(pane);else panes[pane].message("Hold Apps → Connect windows",false);
        return true;
    }
    private String report(){
        StringBuilder s=new StringBuilder("DualPane "+UpdateManager.get(this).version()+" — MyPorsche panels\nSDK "+Build.VERSION.SDK_INT+" / Android "+Build.VERSION.RELEASE+"\nDevice "+Build.MANUFACTURER+" "+Build.MODEL+"\nDisplay "+getDisplay().getDisplayId()+"\nBackend: independent trusted virtual displays\nShell: "+shellStatus+"\n\nUI process permissions (helper has a separate UID):\n");
        for(String p:PERMISSIONS)s.append(p).append(": ").append(checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED?"granted":"NOT granted").append('\n');
        s.append("\nPrivileged work runs in an authorized ADB helper, not this UI process. No Shizuku, root exploit, firmware writes, or stock-app replacement. Classic loopback TCP ADB only; wireless TLS pairing is not included.\n\n");
        for(int i=0;i<2;i++)s.append(i==0?"Music: ":"Maps: ").append(panes[i].component).append('\n');
        s.append('\n').append(dashboardScreen.diagnostics()).append("\nEmbedding running: ").append(backend!=null).append("\n\nRecent events:\n");for(String e:events)s.append(e).append('\n');s.append("\n").append(((LauncherApplication)getApplication()).report());return s.toString();
    }
    private void diagnostics(){
        String report=report();TextView text=text(report,14,0xffdce4e5);text.setTextIsSelectable(true);text.setPadding(dp(22),dp(12),dp(22),dp(12));ScrollView scroll=new ScrollView(this);scroll.addView(text);
        new AlertDialog.Builder(this).setTitle("Diagnostics & setup").setView(scroll).setPositiveButton("Close",null)
            .setNegativeButton("Copy report",(d,w)->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("DualPane diagnostics",report));Toast.makeText(this,"Report copied",Toast.LENGTH_SHORT).show();})
            .setNeutralButton("Home settings",(d,w)->{try{startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));}catch(ActivityNotFoundException e){Toast.makeText(this,"Home settings unavailable",Toast.LENGTH_LONG).show();}}).show();
    }
    private void applyFullscreen(){
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().setDecorFitsSystemWindows(false);
        WindowInsetsController c=getWindow().getInsetsController();if(c!=null){c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);c.hide(WindowInsets.Type.systemBars());}
        if(columns!=null)columns.post(this::queueCameraBounds);
    }
    void refreshChrome(){chromeHandler.removeCallbacks(chromeRedraw);chromeHandler.post(chromeRedraw);chromeHandler.postDelayed(chromeRedraw,150);chromeHandler.postDelayed(chromeRedraw,450);}
    private void positionRail(){
        if(!started||railWindow==null||appDrawer!=null||settingsDialog!=null||isFinishing()||isDestroyed()||railSpace.getHeight()==0||!root.isAttachedToWindow()||root.getWindowToken()==null||root.getWindowVisibility()!=View.VISIBLE)return;
        int[] xy=new int[2];railSpace.getLocationOnScreen(xy);
        try{if(!railWindow.isShowing()){railWindow.setWidth(railSpace.getWidth());railWindow.setHeight(railSpace.getHeight());railWindow.showAtLocation(root,Gravity.TOP|Gravity.LEFT,xy[0],xy[1]);}else railWindow.update(xy[0],xy[1],railSpace.getWidth(),railSpace.getHeight());}
        catch(WindowManager.BadTokenException|IllegalArgumentException detached){log("Rail update skipped after window detached: "+detached.getClass().getSimpleName());}
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus){offerDownloadedUpdate();applyFullscreen();if(root!=null)root.post(this::positionRail);}refreshChrome();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);dashboardScreen.retry();}
    @Override protected void onStart(){super.onStart();started=true;
        registerReceiver(castReceiver, new IntentFilter("mm.technomation.hconnect.action.SHOW_CAST_IN_YOUTUBE"),
                "mm.technomation.hconnect.permission.ROUTE_CAST", null, Context.RECEIVER_EXPORTED);
        dashboardScreen.start();if(dashboardOnPrimary())dashboardScreen.hide(()->{if(dashboardOnPrimary()&&!prefs.getBoolean("dashboard_hidden",false))setCompactDashboard(true);});if(compactVisible)compactDashboard.start();if(backend!=null)backend.visible(true);if(root!=null)root.post(this::positionRail);queueCameraBounds();startTurnSignals();chromeHandler.post(automaticTick);}
    @Override protected void onResume(){super.onResume();resumed=true;UpdateManager.get(this).listen(updateListener);UpdateManager.get(this).check(false,null);applyFullscreen();if(updatePreparing){updatePreparing=false;if(shell!=null&&shell.ready())startBackend();}}
    static void parkForUpdate(Runnable complete,java.util.function.Consumer<String> failed){
        MainActivity host=updateHost.get();
        if(host==null||host.isDestroyed()){failed.accept("Open Updates from the launcher settings and try again.");return;}
        host.updatePreparing=true;host.stopAutomaticCamera();host.leaveCamera();
        if(host.backend!=null){Backend old=host.backend;host.backend=null;old.parkForUpdate(complete,failed);return;}
        android.os.IBinder helper=host.dashboardHelper();
        if(helper==null){if(host.shell!=null&&host.shell.connecting()){host.updatePreparing=false;failed.accept("Wait for the window connection to finish, then retry.");}else complete.run();return;}
        new Thread(()->{try{for(int i=0;i<2;i++){final int pane=i;BridgeProtocol.run(helper,BridgeProtocol.CLOSE_WAIT,p->p.writeInt(pane));}host.chromeHandler.post(complete);}catch(Exception e){host.chromeHandler.post(()->failed.accept(Hidden.error(e)));}},"Update-task-handoff").start();
    }
    @Override protected void onPause(){resumed=false;installRequested=false;UpdateManager.get(this).unlisten(updateListener);if(cameraScanDialog!=null)cameraScanDialog.cancel("Launcher paused");stopAutomaticCamera();super.onPause();}
    @Override protected void onStop(){unregisterReceiver(castReceiver);compactDashboard.stop();dashboardScreen.stop();started=false;stopAutomaticCamera();stopTurnSignals();chromeHandler.removeCallbacks(automaticTick);chromeHandler.removeCallbacks(cameraUpdate);hideCameraWindow();if(railWindow!=null)railWindow.dismiss();if(backend!=null)backend.visible(false);super.onStop();}
    @Override protected void onDestroy(){if(updateOffer!=null)updateOffer.dismiss();if(settingsDialog!=null){settingsDialog.setOnDismissListener(null);settingsDialog.dismiss();settingsDialog=null;}if(cameraScanDialog!=null)cameraScanDialog.dismiss();if(appDrawer!=null)appDrawer.dismiss();if(directPreview!=null)directPreview.dispose();hideCameraWindow();chromeHandler.removeCallbacksAndMessages(null);if(railWindow!=null)railWindow.dismiss();if(backend!=null){backend.release();backend=null;}if(shell!=null)shell.stop();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle out){out.putBoolean("compact_dashboard",compactVisible);out.putInt("expanded",layout.expanded);super.onSaveInstanceState(out);}
    @Override public void onBackPressed(){if(cameraShowing){cancelAutomaticByUser();leaveCamera();return;}if(layout.expanded>=0){layout.restore();layoutPanes();}else new AlertDialog.Builder(this).setTitle("Leave DualPane?").setMessage("Hosted apps will move to the main display, preserving their existing tasks.").setPositiveButton("Exit",(d,w)->finish()).setNegativeButton("Stay",null).show();}
    int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    TextView text(String s,float size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);return v;}
}
