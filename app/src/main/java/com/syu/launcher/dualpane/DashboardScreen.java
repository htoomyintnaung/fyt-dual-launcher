package com.syu.launcher.dualpane;

import android.app.ActivityOptions;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;

/** Own in-APK dashboard, only on a powered-on physical secondary screen. */
final class DashboardScreen implements DisplayManager.DisplayListener {
    private final MainActivity host;
    private final DisplayManager manager;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final java.util.Set<Integer> attempted=new java.util.HashSet<>();
    private boolean active,manualShow;
    private boolean closing,showAfterClose;
    private Runnable afterClose;
    private String status="Waiting for second screen";
    private String lastClose="No close request yet",lastSnapshot="No second-screen task snapshot yet";
    private int probeGeneration;
    private final Runnable pending=this::open;
    DashboardScreen(MainActivity host){this.host=host;manager=host.getSystemService(DisplayManager.class);}
    String status(){return status;}
    String diagnostics(){return "Last second-screen close:\n"+lastClose+"\n"+lastSnapshot;}
    void start(){
        if(active)return;active=true;attempted.clear();
        if(manager!=null)manager.registerDisplayListener(this,handler);
        schedule();
    }
    void stop(){active=false;handler.removeCallbacks(pending);if(manager!=null)manager.unregisterDisplayListener(this);}
    void retry(){attempted.clear();schedule();}
    void show(){host.getSharedPreferences("panes",0).edit().putBoolean("dashboard_hidden",false).apply();if(closing){showAfterClose=true;state("Reopen queued until dashboard closes");return;}probeGeneration++;manualShow=true;retry();}
    void toggle(){
        if(closing){showAfterClose=!showAfterClose;host.getSharedPreferences("panes",0).edit().putBoolean("dashboard_hidden",!showAfterClose).apply();state(showAfterClose?"Reopen queued until dashboard closes":"Closing MyPorsche");return;}
        if(dev.vehicledashboard.MainActivity.isSecondaryOpen()||(!host.getSharedPreferences("panes",0).getBoolean("dashboard_hidden",false)&&(manualShow||host.getSharedPreferences("panes",0).getBoolean("dashboard_auto",true)))){
            host.getSharedPreferences("panes",0).edit().putBoolean("dashboard_hidden",true).apply();
            hide(null);
        }else show();
    }
    /** Close only; never toggles a missing secondary activity back on. */
    void hide(Runnable complete){
        afterClose=complete;showAfterClose=false;manualShow=false;handler.removeCallbacks(pending);
        if(closing)return;
        if(dev.vehicledashboard.MainActivity.isSecondaryOpen()){
            int display=dev.vehicledashboard.MainActivity.secondaryDisplayId();
            int task=dev.vehicledashboard.MainActivity.secondaryTaskId();
            closing=true;showAfterClose=false;manualShow=false;handler.removeCallbacks(pending);
            int generation=++probeGeneration;
            android.os.IBinder helper=host.dashboardHelper();
            if(helper==null){finishClose(display,task,generation,"No helper; using activity Home handoff",false);return;}
            state("Returning second display to native Home…");
            new Thread(()->{
                String report;
                try{android.os.Parcel reply=BridgeProtocol.call(helper,BridgeProtocol.SECONDARY_HOME,p->{p.writeInt(display);p.writeInt(task);});try{report=reply.readString();}finally{reply.recycle();}}
                catch(Exception e){report="Home helper failed: "+Hidden.error(e);}
                final String result=report;
                handler.post(()->finishClose(display,task,generation,result,result!=null&&result.startsWith("HOME_READY|")));
            },"Secondary-home-handoff").start();
        }else{Runnable done=afterClose;afterClose=null;if(done!=null&&!host.isDestroyed())done.run();}
    }
    private void finishClose(int display,int task,int generation,String handoff,boolean ready){
        if(generation!=probeGeneration)return;
        lastSnapshot=handoff;
        lastClose=dev.vehicledashboard.MainActivity.hideSecondary(task,!ready,()->awaitRemoved(display,task,generation,android.os.SystemClock.elapsedRealtime()+2000));state(lastClose);
    }
    private void awaitRemoved(int display,int task,int generation,long deadline){
        if(generation!=probeGeneration)return;
        boolean exists=false;
        for(android.app.ActivityManager.AppTask own:host.getSystemService(android.app.ActivityManager.class).getAppTasks())try{if(own.getTaskInfo().taskId==task)exists=true;}catch(IllegalArgumentException removed){/* task disappeared between enumeration and lookup */}
        if(exists){
            if(android.os.SystemClock.elapsedRealtime()<deadline){handler.postDelayed(()->awaitRemoved(display,task,generation,deadline),50);return;}
            closing=false;showAfterClose=false;afterClose=null;state("Dashboard teardown not confirmed; reopen cancelled");return;
        }
        closing=false;state("MyPorsche task removed from second display");
        Runnable done=afterClose;afterClose=null;if(done!=null&&!host.isDestroyed())done.run();
        if(showAfterClose&&!host.isDestroyed()){showAfterClose=false;show();}
        else handler.postDelayed(()->snapshot(display,generation),250);
    }
    private void snapshot(int display,int generation){
        if(generation!=probeGeneration||host.isDestroyed())return;
        android.os.IBinder helper=host.dashboardHelper();
        if(helper==null){lastSnapshot="Task snapshot unavailable: windows helper is not connected";return;}
        new Thread(()->{
            String report;
            try{android.os.Parcel reply=BridgeProtocol.call(helper,BridgeProtocol.SECONDARY_STATE,p->p.writeInt(display));
                try{report=reply.readString();}finally{reply.recycle();}
            }catch(Exception error){report="Task snapshot failed: "+Hidden.error(error);}
            final String result=report;
            handler.post(()->{if(generation==probeGeneration&&!host.isDestroyed()){lastSnapshot=result;host.log("MyPorsche close snapshot · "+result);}});
        },"Secondary-display-report").start();
    }
    private void schedule(){if(active){handler.removeCallbacks(pending);handler.postDelayed(pending,250);}}
    @Override public void onDisplayAdded(int id){schedule();}
    @Override public void onDisplayChanged(int id){Display d=manager.getDisplay(id);if(d==null||d.getState()!=Display.STATE_ON)attempted.remove(id);schedule();}
    @Override public void onDisplayRemoved(int id){attempted.remove(id);schedule();}
    private void state(String value){if(!value.equals(status)){status=value;host.log("MyPorsche · "+value);}}
    private void open(){
        if(!active||closing||host.isFinishing()||manager==null)return;
        if(host.dashboardOnPrimary()){state("MyPorsche assigned to primary screen");return;}
        if(host.getSharedPreferences("panes",0).getBoolean("dashboard_hidden",false)){state("Hidden on second screen");return;}
        if(!manualShow&&!host.getSharedPreferences("panes",0).getBoolean("dashboard_auto",true)){state("Automatic second-screen start off");return;}
        Display target=null;boolean unreadable=false;
        for(Display d:manager.getDisplays()){
            int type;
            // Fail closed if display classification is denied: never mistake an app pane
            // or wireless display for the physical dashboard. No hidden-API bypass.
            try{type=(Integer)Hidden.call(d,"getType",new Class<?>[0]);}
            catch(Exception e){unreadable=true;continue;}
            if(!DashboardDisplayPolicy.eligible(d.getDisplayId(),host.getDisplay().getDisplayId(),type,d.isValid(),d.getState(),d.getFlags()))continue;
            if(target==null||DashboardDisplayPolicy.rank(d.getDisplayId())<DashboardDisplayPolicy.rank(target.getDisplayId()))target=d;
        }
        if(target==null){state(unreadable?"Cannot classify displays on this firmware":"Waiting for physical second screen");return;}
        int id=target.getDisplayId();
        if(dev.vehicledashboard.MainActivity.isVisibleOnDisplay(id)){manualShow=false;state("Running on display "+id);return;}
        if(attempted.contains(id))return;
        attempted.add(id);
        Intent intent=new Intent(host,dev.vehicledashboard.MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("secondary_only",true).putExtra("automatic_dashboard",true);
        try{
            host.startActivity(intent,ActivityOptions.makeBasic().setLaunchDisplayId(id).toBundle());
            manualShow=false;
            state("Opened on display "+id);
        }catch(RuntimeException e){state("Display "+id+" launch failed: "+Hidden.error(e));}
    }
}
