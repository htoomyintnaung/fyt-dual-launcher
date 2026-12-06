package com.syu.launcher.dualpane.dashboardtest;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import java.io.*;

/** Emulator-only harness. Does not change production physical-display selection. */
public final class DashboardIntegration extends Instrumentation {
    private int display,soakSeconds;private String configurationExpect;
    @Override public void onCreate(Bundle args){super.onCreate(args);display=Integer.parseInt(args.getString("display"));soakSeconds=Integer.parseInt(args.getString("soak_seconds","0"));configurationExpect=args.getString("configuration_expect","");start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            if(configurationExpect.equals("recreate")||configurationExpect.equals("preserve")){configurationTest(result);finish(Activity.RESULT_OK,result);return;}
            if(display<=0&&!configurationExpect.equals("status")&&!configurationExpect.equals("rail"))throw new IllegalArgumentException("Secondary display required");
            java.lang.reflect.Method homeIntent=Class.forName("dev.vehicledashboard.SecondaryHomeReturn").getDeclaredMethod("homeIntent",String.class);
            homeIntent.setAccessible(true);
            Intent homeRequest=(Intent)homeIntent.invoke(null,"com.android.launcher3");
            if(homeRequest.getComponent()!=null||!"com.android.launcher3".equals(homeRequest.getPackage())||!Intent.ACTION_MAIN.equals(homeRequest.getAction())
                ||homeRequest.getCategories().size()!=1||!homeRequest.hasCategory(Intent.CATEGORY_SECONDARY_HOME)||homeRequest.getFlags()!=270532608)
                throw new AssertionError("Home request differs from firmware Home button semantics");
            result.putString("home_intent","PASS: package scoped, component null, MAIN/SECONDARY_HOME, flags 0x10200000");
            getTargetContext().getSharedPreferences("panes",0).edit().putBoolean("enabled",false).putBoolean("dashboard_primary",false).putBoolean("compact_dashboard",false).putBoolean("dashboard_hidden",false).remove("direct_turn_left").remove("direct_turn_right").commit();
            Intent launcher=new Intent().setComponent(new ComponentName(getTargetContext(),"com.syu.launcher.dualpane.MainActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Activity primary=startActivitySync(launcher,ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());
            checkStatusBar(primary,result);
            checkBattery(primary,result);
            if(configurationExpect.equals("rail")){
                java.lang.reflect.Field railField=primary.getClass().getDeclaredField("rail");railField.setAccessible(true);
                android.view.View rail=(android.view.View)railField.get(primary);
                checkSwappedActions(primary,rail,result);checkMediaShare(primary,rail,result);
                saveFixture(snapshot(rail),"rail-media-share.png");
                finish(Activity.RESULT_OK,result);return;
            }
            if(configurationExpect.equals("status")){finish(Activity.RESULT_OK,result);return;}
            java.lang.reflect.Field policyField=primary.getClass().getDeclaredField("turnPolicy");policyField.setAccessible(true);Object policy=policyField.get(primary);
            for(String side:new String[]{"left","right"}){java.lang.reflect.Field value=policy.getClass().getDeclaredField(side);value.setAccessible(true);if(value.getInt(policy)!=0)throw new AssertionError("Indicator camera default not Off: "+side);}
            java.lang.reflect.Field client=primary.getClass().getDeclaredField("turnClient");client.setAccessible(true);if(client.get(primary)!=null)throw new AssertionError("Default Off still started signal automation");
            result.putString("camera_defaults","PASS: left/right Off with no saved choices; no automation signal subscription");
            Intent intent=new Intent().setComponent(new ComponentName(getTargetContext(),"dev.vehicledashboard.MainActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("secondary_only",true).putExtra("automatic_dashboard",true);
            Activity dashboard=startActivitySync(intent,ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle());
            waitForIdleSync();SystemClock.sleep(800);
            if(dashboard.getDisplay().getDisplayId()!=display)throw new AssertionError("Wrong dashboard display");
            if(!dashboard.getPackageName().equals(primary.getPackageName()))throw new AssertionError("Not same APK");
            int task=dashboard.getTaskId();
            runOnMainSync(()->primary.startActivity(intent,ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle()));
            waitForIdleSync();
            if(dashboard.getTaskId()!=task||dashboard.isDestroyed())throw new AssertionError("Duplicate/recreated dashboard");
            int dashboardTasks=0;
            for(ActivityManager.AppTask appTask:getTargetContext().getSystemService(ActivityManager.class).getAppTasks()){
                ActivityManager.RecentTaskInfo info=appTask.getTaskInfo();
                if(info.baseActivity!=null&&info.baseActivity.getClassName().equals("dev.vehicledashboard.MainActivity"))dashboardTasks++;
            }
            if(dashboardTasks!=1||primary.getDisplay().getDisplayId()!=0)throw new AssertionError("Task/display isolation failed");
            java.lang.reflect.Field railField=primary.getClass().getDeclaredField("rail");railField.setAccessible(true);
            android.view.View rail=(android.view.View)railField.get(primary);
            int expectedRailWidth=Math.round(117f*primary.getResources().getDisplayMetrics().density);
            if(rail.getWidth()!=expectedRailWidth)throw new AssertionError("Right menu width: "+rail.getWidth()+" expected "+expectedRailWidth);
            result.putString("rail_size","PASS: right menu measures 117dp (25% wider)");
            java.lang.reflect.Field frameField=primary.getClass().getDeclaredField("compactFrame");frameField.setAccessible(true);
            android.view.View compact=(android.view.View)frameField.get(primary);
            String layoutChecks=checkLayouts(primary,rail,compact);
            result.putString("layouts",layoutChecks);
            toggleCompactFixture(primary);
            waitForIdleSync();
            if(compact.getVisibility()!=android.view.View.VISIBLE)throw new AssertionError("Compact fixture did not show");
            SystemClock.sleep(300);waitForIdleSync();
            java.lang.reflect.Field panesField=primary.getClass().getDeclaredField("panes");panesField.setAccessible(true);
            android.view.View map=(android.view.View)((Object[])panesField.get(primary))[1];
            android.view.View compactView=((android.view.ViewGroup)compact).getChildAt(0);
            if(Math.abs(map.getWidth()-compactView.getWidth())>1||map.getWidth()==0)throw new AssertionError("Map/compact width mismatch: "+map.getWidth()+" / "+compactView.getWidth());
            runOnMainSync(()->{
                try{
                    compactView.getClass().getMethod("stop").invoke(compactView);
                    compactView.getClass().getMethod("state",String.class,boolean.class).invoke(compactView,"Test fixture",true);
                    java.lang.reflect.Method value=compactView.getClass().getMethod("value",int.class,int.class);
                    int[][] fixture={{1000,6422967},{10001,62},{10002,1280},{140,68},{141,31},{150,510},{152,286},{153,127},{154,83},{155,426},{0,0},{1,0},{2,0},{3,0},{4,0},{5,0},{134,1},{135,1},{136,1},{137,0},{138,0},{139,0}};
                    for(int[] pair:fixture)value.invoke(compactView,pair[0],pair[1]);
                }catch(Exception e){throw new RuntimeException(e);}
            });
            Bitmap first=snapshot(compactView);SystemClock.sleep(360);Bitmap second=snapshot(compactView);
            if(first.sameAs(second))throw new AssertionError("Charging animation did not change");
            saveFixture(second,"compact-charging.png");first.recycle();second.recycle();
            Bitmap screen=getUiAutomation().takeScreenshot();if(screen!=null){Bitmap marked=screen.copy(Bitmap.Config.ARGB_8888,true);saveFixture(marked,"three-columns-charging.png");marked.recycle();screen.recycle();}
            java.lang.reflect.Field vehicleField=compactView.getClass().getDeclaredField("vehicle");vehicleField.setAccessible(true);
            if(!vehicleField.get(compactView).getClass().getName().equals("dev.vehicledashboard.DashboardView"))throw new AssertionError("Compact no longer shares full renderer");
            runOnMainSync(()->{try{java.lang.reflect.Method value=compactView.getClass().getMethod("value",int.class,int.class);value.invoke(compactView,132,1);value.invoke(compactView,134,0);value.invoke(compactView,136,0);value.invoke(compactView,138,1);}catch(Exception e){throw new RuntimeException(e);}});
            Bitmap boost=snapshot(compactView);saveFixture(boost,"compact-boost.png");boost.recycle();
            checkCompactEnergyModes(compactView,result);
            if(soakSeconds>0){
                long startHeap=Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory();
                long end=SystemClock.elapsedRealtime()+Math.min(300,soakSeconds)*1000L;int updates=0;
                while(SystemClock.elapsedRealtime()<end){
                    final int speed=updates%120;
                    runOnMainSync(()->{try{
                        compactView.getClass().getMethod("value",int.class,int.class).invoke(compactView,10001,speed);
                        dashboard.getClass().getMethod("state",String.class,boolean.class).invoke(dashboard,"SIMULATED SOAK TEST",true);
                        java.lang.reflect.Method value=dashboard.getClass().getMethod("value",int.class,int.class);
                        for(int[] pair:new int[][]{{1000,6422967},{10001,speed},{140,68},{134,1},{135,1},{136,1}})value.invoke(dashboard,pair[0],pair[1]);
                    }catch(Exception e){throw new RuntimeException(e);}});
                    SystemClock.sleep(50);updates++;
                    if(primary.isDestroyed()||dashboard.isDestroyed())throw new AssertionError("Activity died during soak");
                }
                result.putString("soak",soakSeconds+" seconds, "+updates+" simulated updates; Java heap start/end bytes "+startHeap+"/"+(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory()));
            }
            if(getTargetContext().getSharedPreferences("panes",0).getBoolean("dashboard_hidden",false))throw new AssertionError("Layout fixture changed second screen visibility");
            String handoff=shellCommand("/system/bin/env CLASSPATH="+getTargetContext().getApplicationInfo().sourceDir+":"+getContext().getApplicationInfo().sourceDir+" /system/bin/app_process /system/bin com.syu.launcher.dualpane.dashboardtest.HomeHandoffProbe "+getTargetContext().getApplicationInfo().uid+" "+display+" "+task);
            if(!handoff.contains("HOME_READY|"+display+"|")||!handoff.contains("SCOPE_GUARDS_PASS"))throw new AssertionError("Native Home handoff failed: "+handoff);
            result.putString("home_handoff",handoff.trim());
            SystemClock.sleep(300);waitForIdleSync();
            if((Boolean)dashboard.getClass().getMethod("isSecondaryVisible").invoke(null))throw new AssertionError("Expected dashboard stopped under native Home");
            if(!(Boolean)dashboard.getClass().getMethod("isSecondaryOpen").invoke(null))throw new AssertionError("Stopped dashboard task was forgotten");
            long hideStart=SystemClock.elapsedRealtime();
            runOnMainSync(()->{
                rail.getAccessibilityNodeProvider().performAction(3,android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,null);
                if(!dashboard.isFinishing())throw new AssertionError("Tap did not immediately finish dashboard");
            });
            waitForIdleSync();
            long deadline=hideStart+1500;
            while(!dashboard.isDestroyed()&&SystemClock.elapsedRealtime()<deadline){SystemClock.sleep(25);waitForIdleSync();}
            if(!dashboard.isDestroyed())throw new AssertionError("Dashboard teardown exceeded 1.5 seconds");
            result.putLong("hide_destroy_ms",SystemClock.elapsedRealtime()-hideStart);
            for(ActivityManager.AppTask appTask:getTargetContext().getSystemService(ActivityManager.class).getAppTasks())
                if(appTask.getTaskInfo().taskId==task)throw new AssertionError("Hidden dashboard task remains");
            String homeState=secondaryDisplayState(display);
            if(!java.util.regex.Pattern.compile("(?:mResumedActivity|Resumed:)[^\\n]*com\\.android\\.launcher3\\.secondarydisplay\\.SecondaryDisplayLauncher").matcher(homeState).find())
                throw new AssertionError("Second-screen home not resumed: "+homeState);
            if(!homeState.contains("type=home")||homeState.contains("dev.vehicledashboard.MainActivity"))throw new AssertionError("Wrong task type or dashboard still present: "+homeState);
            result.putString("secondary_home","Resumed on display "+display+"; no dashboard task left");
            if(!getTargetContext().getSharedPreferences("panes",0).getBoolean("dashboard_hidden",false))throw new AssertionError("Tap did not hide dashboard");
            if(compact.getVisibility()!=android.view.View.VISIBLE)throw new AssertionError("Tap hid compact panel");
            if((Boolean)dashboard.getClass().getMethod("isSecondaryVisible").invoke(null))throw new AssertionError("Secondary dashboard still visible");
            toggleCompactFixture(primary);
            waitForIdleSync();
            if(compact.getVisibility()!=android.view.View.GONE)throw new AssertionError("Compact fixture did not close");
            runOnMainSync(()->rail.getAccessibilityNodeProvider().performAction(3,android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,null));
            waitForIdleSync();SystemClock.sleep(350);
            if(getTargetContext().getSharedPreferences("panes",0).getBoolean("dashboard_hidden",true))throw new AssertionError("Second tap did not clear hidden state");
            // Explicit test launch on virtual screen only; production selection rejects it.
            Activity reopened=startActivitySync(intent,ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle());
            waitForIdleSync();
            if(reopened.getDisplay().getDisplayId()!=display||reopened.getTaskId()==task||reopened==dashboard)throw new AssertionError("Closed dashboard not recreated correctly");
            runOnMainSync(()->{
                android.view.View view=reopened.getWindow().getDecorView();
                Bitmap bitmap=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);
                view.draw(new Canvas(bitmap));
                try{saveFixture(bitmap,"dashboard-integration.png");}finally{bitmap.recycle();}
            });
            connectCloseHelper(primary);
            checkRailTouches(primary,rail,compact,result);
            repeatClose(primary,rail,compact,intent,result);
            checkDashboardPlacement(primary,rail,compact,intent,result);
            result.putString("result","PASS: same APK, dashboard display "+display+", task reused before close, removed on tap; secondary home resumed; fresh dashboard reopened; compact unaffected");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable e){result.putString("error",android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}
    }
    private ParcelFileDescriptor[] closeHelperTransport;
    private void checkCompactEnergyModes(android.view.View compact,Bundle result)throws Exception{
        String[] names={"engine-charge","regen","battery-drive","combined-drive"};
        int[][] flags={{1,0,1,0,0,0},{1,0,0,0,0,1},{0,1,0,0,1,0},{0,1,0,1,1,0}};
        java.lang.reflect.Method value=compact.getClass().getMethod("value",int.class,int.class);
        SystemClock.sleep(1000); // SOC interpolation has settled: compare flow movement only.
        for(int i=0;i<flags.length;i++){
            final int[] mode=flags[i];
            runOnMainSync(()->{try{value.invoke(compact,132,0);for(int j=0;j<6;j++)value.invoke(compact,134+j,mode[j]);}catch(Exception e){throw new RuntimeException(e);}});
            Bitmap a=snapshot(compact);SystemClock.sleep(320);Bitmap b=snapshot(compact);
            if(a.sameAs(b))throw new AssertionError("No animated flow in "+names[i]);
            saveFixture(b,"compact-"+names[i]+".png");a.recycle();b.recycle();
        }
        result.putString("compact_energy","PASS: shared full-dashboard renderer; engine charging, regen, battery and combined drive animate after SOC settles; boost fixture captured");
    }
    private void repeatClose(Activity primary,android.view.View rail,android.view.View compact,Intent intent,Bundle result)throws Exception{
        // Dual-view state is a teardown test fixture, not a menu-accessible mode.
        getTargetContext().getSharedPreferences("panes",0).edit().putBoolean("dashboard_primary",false).commit();
        java.lang.reflect.Field screenField=primary.getClass().getDeclaredField("dashboardScreen");screenField.setAccessible(true);Object screen=screenField.get(primary);
        java.lang.reflect.Field closing=screen.getClass().getDeclaredField("closing");closing.setAccessible(true);
        for(int cycle=0;cycle<6;cycle++){
            getTargetContext().getSharedPreferences("panes",0).edit().putBoolean("dashboard_hidden",false).commit();
            Activity dashboard=startActivitySync(intent,ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle());waitForIdleSync();
            final int task=dashboard.getTaskId();
            runOnMainSync(()->rail.getAccessibilityNodeProvider().performAction(3,android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,null));
            long deadline=SystemClock.elapsedRealtime()+6000;
            while((!dashboard.isDestroyed()||closing.getBoolean(screen))&&SystemClock.elapsedRealtime()<deadline){SystemClock.sleep(50);waitForIdleSync();}
            if(!dashboard.isDestroyed()||closing.getBoolean(screen))throw new AssertionError("Close cycle stalled: "+cycle);
            for(ActivityManager.AppTask own:getTargetContext().getSystemService(ActivityManager.class).getAppTasks())if(own.getTaskInfo().taskId==task)throw new AssertionError("Stale dashboard task: "+cycle);
            String state=secondaryDisplayState(display);
            if(!state.contains("type=home")||state.contains("dev.vehicledashboard.MainActivity"))throw new AssertionError("Bad secondary task state: "+state);
            if(primary.isDestroyed()||primary.getDisplay().getDisplayId()!=0||compact.getVisibility()!=android.view.View.VISIBLE)throw new AssertionError("Main/compact changed on close");
        }
        result.putString("close_cycles","PASS: six real-helper open/close cycles; dashboard task absent after each; primary and compact unchanged");
    }
    private void connectCloseHelper(Activity primary)throws Exception{
        String nonce=java.util.UUID.randomUUID().toString();java.util.concurrent.atomic.AtomicReference<IBinder> connected=new java.util.concurrent.atomic.AtomicReference<>();
        Class<?> provider=Class.forName("com.syu.launcher.dualpane.BridgeProvider"),listener=Class.forName("com.syu.launcher.dualpane.BridgeProvider$Listener");
        java.lang.reflect.Method expect=provider.getDeclaredMethod("expect",String.class,listener);expect.setAccessible(true);
        Object callback=java.lang.reflect.Proxy.newProxyInstance(listener.getClassLoader(),new Class<?>[]{listener},(proxy,method,args)->{if(method.getName().equals("attached"))connected.set((IBinder)args[0]);return null;});
        expect.invoke(null,nonce,callback);
        closeHelperTransport=getUiAutomation().executeShellCommandRw("/system/bin/env CLASSPATH="+getTargetContext().getApplicationInfo().sourceDir+" /system/bin/app_process /system/bin com.syu.launcher.dualpane.ShellMain "+getTargetContext().getApplicationInfo().uid+" "+nonce);
        long deadline=SystemClock.elapsedRealtime()+10000;while(connected.get()==null&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(50);
        if(connected.get()==null)throw new AssertionError("Close helper did not connect");
        java.lang.reflect.Field shellField=primary.getClass().getDeclaredField("shell");shellField.setAccessible(true);Object shell=shellField.get(primary);
        java.lang.reflect.Field service=shell.getClass().getDeclaredField("service");service.setAccessible(true);
        runOnMainSync(()->{try{service.set(shell,connected.get());}catch(Exception e){throw new RuntimeException(e);}});
    }
    private void checkRailTouches(Activity primary,android.view.View rail,android.view.View compact,Bundle result)throws Exception{
        runOnMainSync(()->{
            long now=SystemClock.uptimeMillis();float x=rail.getWidth()/2f,y=rail.getHeight()*3.5f/6f;
            touch(rail,android.view.MotionEvent.ACTION_DOWN,now,now,x,y);touch(rail,android.view.MotionEvent.ACTION_UP,now,now+30,x,y);
            if(!getTargetContext().getSharedPreferences("panes",0).getBoolean("dashboard_hidden",false))throw new AssertionError("First MyPorsche tap was not immediate");
            touch(rail,android.view.MotionEvent.ACTION_DOWN,now+100,now+100,x,y);touch(rail,android.view.MotionEvent.ACTION_UP,now+100,now+130,x,y);
            if(getTargetContext().getSharedPreferences("panes",0).getBoolean("dashboard_hidden",true))throw new AssertionError("Rapid tap did not queue show intent");
        });
        waitForIdleSync();
        long deadline=SystemClock.elapsedRealtime()+6000;
        java.lang.reflect.Field screenField=primary.getClass().getDeclaredField("dashboardScreen");screenField.setAccessible(true);Object screen=screenField.get(primary);
        java.lang.reflect.Field closing=screen.getClass().getDeclaredField("closing");closing.setAccessible(true);
        while(closing.getBoolean(screen)&&SystemClock.elapsedRealtime()<deadline){SystemClock.sleep(50);waitForIdleSync();}
        if(closing.getBoolean(screen)||getTargetContext().getSharedPreferences("panes",0).getBoolean("dashboard_hidden",true))throw new AssertionError("Queued reopen was lost after teardown");
        java.lang.reflect.Method diagnostics=screen.getClass().getDeclaredMethod("diagnostics");diagnostics.setAccessible(true);
        String closeReport=(String)diagnostics.invoke(screen);
        if(!closeReport.contains("Native Home confirmed by helper"))throw new AssertionError("Real helper path not confirmed: "+closeReport);
        result.putString("helper_close",closeReport);
        final long heldAt=SystemClock.uptimeMillis();
        runOnMainSync(()->touch(rail,android.view.MotionEvent.ACTION_DOWN,heldAt,heldAt,rail.getWidth()/2f,rail.getHeight()*3.5f/6f));
        SystemClock.sleep(android.view.ViewConfiguration.getLongPressTimeout()+150);waitForIdleSync();
        if(compact.getVisibility()!=android.view.View.VISIBLE)throw new AssertionError("Physical long press failed");
        runOnMainSync(()->touch(rail,android.view.MotionEvent.ACTION_UP,heldAt,SystemClock.uptimeMillis(),rail.getWidth()/2f,rail.getHeight()*3.5f/6f));
        if(compact.getVisibility()!=android.view.View.VISIBLE)throw new AssertionError("Long-press release generated an extra action");
        Bitmap bitmap=snapshot(rail);saveFixture(bitmap,"rail-0.31.png");bitmap.recycle();
        java.lang.reflect.Field field=rail.getClass().getDeclaredField("icons");field.setAccessible(true);
        int margin=Math.round(8*primary.getResources().getDisplayMetrics().density);
        int expected=Math.min(Math.round(55*primary.getResources().getDisplayMetrics().density),Math.min(rail.getWidth()-2*margin,rail.getHeight()/6-2*margin));
        Object[] icons=(Object[])field.get(rail);
        for(int i=0;i<icons.length;i++){
            Rect bounds=((android.graphics.drawable.Drawable)icons[i]).getBounds();
            if(bounds.width()!=expected||bounds.height()!=expected)throw new AssertionError("Icon size does not fit 55dp target with margins");
            if(bounds.left<margin||rail.getWidth()-bounds.right<margin||bounds.top-i*rail.getHeight()/6<margin-1||(i+1)*rail.getHeight()/6-bounds.bottom<margin-1)throw new AssertionError("Icon margin below 8dp");
        }
        if(rail.getWidth()!=Math.round(117f*primary.getResources().getDisplayMetrics().density))throw new AssertionError("Rail width is not 117dp");
        String[] expectedNames={"Navigation","Music","360","MyPorsche","Media Share","Apps"};
        for(int i=0;i<6;i++){
            android.view.accessibility.AccessibilityNodeInfo node=rail.getAccessibilityNodeProvider().createAccessibilityNodeInfo(i);
            android.graphics.Rect bounds=new android.graphics.Rect();node.getBoundsInParent(bounds);
            if(node.getContentDescription()==null||bounds.width()<Math.round(48*primary.getResources().getDisplayMetrics().density)||bounds.height()<Math.round(48*primary.getResources().getDisplayMetrics().density))throw new AssertionError("Missing label or undersized target");
            if(!expectedNames[i].contentEquals(node.getContentDescription()))throw new AssertionError("Wrong rail order at "+i);
            if((i==4&&node.isLongClickable())||(i==5&&!node.isLongClickable()))throw new AssertionError("Settings long-press did not move to Apps");
            node.recycle();
        }
        result.putString("rail","PASS: immediate close; queued reopen; long press once; six icons up to 55dp with >=8dp margins; 117dp rail; labeled accessibility targets >=48dp");
        checkSwappedActions(primary,rail,result);
        checkDrawerDismiss(primary,result);
        checkCarSettings(primary,result);
    }
    private void toggleCompactFixture(Activity primary)throws Exception{
        java.lang.reflect.Method method=primary.getClass().getDeclaredMethod("toggleCompactDashboard");method.setAccessible(true);
        runOnMainSync(()->{try{method.invoke(primary);}catch(Exception e){throw new RuntimeException(e);}});
    }
    private void checkDashboardPlacement(Activity primary,android.view.View rail,android.view.View compact,Intent intent,Bundle result)throws Exception{
        android.content.SharedPreferences prefs=getTargetContext().getSharedPreferences("panes",0);
        if(compact.getVisibility()==android.view.View.VISIBLE)toggleCompactFixture(primary);
        prefs.edit().putBoolean("dashboard_primary",false).putBoolean("dashboard_hidden",false).commit();
        Activity secondary=startActivitySync(intent,ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle());waitForIdleSync();
        final int tap=android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,hold=android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK;
        runOnMainSync(()->rail.getAccessibilityNodeProvider().performAction(3,hold,null));
        long end=SystemClock.elapsedRealtime()+6000;
        while((!secondary.isDestroyed()||compact.getVisibility()!=android.view.View.VISIBLE)&&SystemClock.elapsedRealtime()<end){SystemClock.sleep(50);waitForIdleSync();}
        if(!secondary.isDestroyed()||compact.getVisibility()!=android.view.View.VISIBLE||!prefs.getBoolean("dashboard_primary",false))throw new AssertionError("Hold did not move secondary to primary");
        String state=secondaryDisplayState(display);if(state.contains("dev.vehicledashboard.MainActivity")||!state.contains("type=home"))throw new AssertionError("Moving to primary did not restore native secondary Home");
        runOnMainSync(()->rail.getAccessibilityNodeProvider().performAction(3,tap,null));
        if(compact.getVisibility()!=android.view.View.GONE||!prefs.getBoolean("dashboard_hidden",false))throw new AssertionError("Tap did not hide primary");
        runOnMainSync(()->rail.getAccessibilityNodeProvider().performAction(3,hold,null));
        if(prefs.getBoolean("dashboard_primary",true)||!prefs.getBoolean("dashboard_hidden",false)||compact.getVisibility()!=android.view.View.GONE)throw new AssertionError("Hidden display switch lost state");
        runOnMainSync(()->rail.getAccessibilityNodeProvider().performAction(3,tap,null));
        if(prefs.getBoolean("dashboard_hidden",true)||compact.getVisibility()!=android.view.View.GONE)throw new AssertionError("Tap did not request secondary only");
        // Emulator displays are deliberately excluded by physical-display policy;
        // explicit test launch stands in for a connected hardware second screen.
        secondary=startActivitySync(intent,ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle());waitForIdleSync();
        runOnMainSync(()->{rail.getAccessibilityNodeProvider().performAction(3,hold,null);rail.getAccessibilityNodeProvider().performAction(3,tap,null);});
        end=SystemClock.elapsedRealtime()+6000;while(!secondary.isDestroyed()&&SystemClock.elapsedRealtime()<end){SystemClock.sleep(50);waitForIdleSync();}
        SystemClock.sleep(200);waitForIdleSync();
        if(!secondary.isDestroyed()||compact.getVisibility()!=android.view.View.GONE||!prefs.getBoolean("dashboard_hidden",false)||!prefs.getBoolean("dashboard_primary",false))throw new AssertionError("Hide during display handoff was lost");
        runOnMainSync(()->rail.getAccessibilityNodeProvider().performAction(3,tap,null));
        if(compact.getVisibility()!=android.view.View.VISIBLE)throw new AssertionError("Tap did not restore primary");
        runOnMainSync(()->rail.getAccessibilityNodeProvider().performAction(3,hold,null));
        if(compact.getVisibility()!=android.view.View.GONE||prefs.getBoolean("dashboard_primary",true)||prefs.getBoolean("dashboard_hidden",true))throw new AssertionError("Visible primary to secondary switch failed");
        runOnMainSync(()->rail.getAccessibilityNodeProvider().performAction(3,tap,null));
        if(!prefs.getBoolean("dashboard_hidden",false))throw new AssertionError("Pending secondary show cannot be hidden");
        runOnMainSync(()->{rail.getAccessibilityNodeProvider().performAction(3,hold,null);rail.getAccessibilityNodeProvider().performAction(3,hold,null);});
        if(compact.getVisibility()!=android.view.View.GONE||prefs.getBoolean("dashboard_primary",true)||!prefs.getBoolean("dashboard_hidden",false))throw new AssertionError("Rapid hidden switching changed visibility");
        runOnMainSync(()->{rail.getAccessibilityNodeProvider().performAction(3,hold,null);rail.getAccessibilityNodeProvider().performAction(3,tap,null);primary.finish();});
        waitForIdleSync();SystemClock.sleep(400);
        Intent launcher=new Intent().setComponent(new ComponentName(getTargetContext(),"com.syu.launcher.dualpane.MainActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity restored=startActivitySync(launcher,ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());waitForIdleSync();
        java.lang.reflect.Field frame=restored.getClass().getDeclaredField("compactFrame");frame.setAccessible(true);
        if(!prefs.getBoolean("dashboard_primary",false)||((android.view.View)frame.get(restored)).getVisibility()!=android.view.View.VISIBLE)throw new AssertionError("Primary visibility/target not restored after launcher restart");
        java.lang.reflect.Method toggle=restored.getClass().getDeclaredMethod("toggleDashboardScreen");toggle.setAccessible(true);
        runOnMainSync(()->{try{toggle.invoke(restored);restored.finish();}catch(Exception e){throw new RuntimeException(e);}});waitForIdleSync();SystemClock.sleep(400);
        Activity hidden=startActivitySync(launcher,ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());waitForIdleSync();
        if(!prefs.getBoolean("dashboard_primary",false)||!prefs.getBoolean("dashboard_hidden",false)||((android.view.View)frame.get(hidden)).getVisibility()!=android.view.View.GONE)throw new AssertionError("Hidden primary not restored after launcher restart");
        result.putString("dashboard_placement","PASS: hold moves secondary->primary after native Home handoff; tap hides/shows selected target; hidden switch preserves hidden; hide during async close wins; primary->secondary drops column; pending show can be canceled; primary target and shown/hidden survive activity restart");
    }
    private void checkBattery(Activity primary,Bundle result)throws Exception{
        android.view.View bar=primary.findViewById(android.R.id.content).findViewWithTag("launcher-status-bar");
        android.widget.TextView percent=bar.findViewWithTag("status-battery-percent");
        android.view.View icon=bar.findViewWithTag("status-battery-icon");
        if(percent==null||icon==null)throw new AssertionError("Missing battery indicator");
        java.lang.reflect.Method change=bar.getClass().getDeclaredMethod("batteryChanged",Integer.class,int.class);change.setAccessible(true);
        for(int dir:new int[]{1,-1,0}){
            runOnMainSync(()->{try{change.invoke(bar,100,dir);}catch(Exception e){throw new RuntimeException(e);}});
            waitForIdleSync();
            if(!"100%".contentEquals(percent.getText())||percent.getLayout().getEllipsisCount(0)!=0)throw new AssertionError("Battery text clipped");
            int[] b=new int[2],p=new int[2],i=new int[2];bar.getLocationOnScreen(b);percent.getLocationOnScreen(p);icon.getLocationOnScreen(i);
            if(p[0]+percent.getWidth()>b[0]+bar.getWidth()||i[0]+icon.getWidth()>p[0])throw new AssertionError("Battery bounds");
            saveFixture(snapshot(primary.getWindow().getDecorView()),"status-battery-"+dir+".png");
        }
        runOnMainSync(()->{try{change.invoke(bar,null,0);}catch(Exception e){throw new RuntimeException(e);}});
        if(!"—".contentEquals(percent.getText()))throw new AssertionError("Missing battery should be unknown");
        result.putString("status_battery","PASS: percentage, charging/discharging/neutral fixtures, single-line bounds, missing data");
    }
    private void checkStatusBar(Activity primary,Bundle result)throws Exception{
        waitForIdleSync();SystemClock.sleep(500);
        android.view.ViewGroup bar=primary.findViewById(android.R.id.content).findViewWithTag("launcher-status-bar");
        float density=primary.getResources().getDisplayMetrics().density;
        if(bar==null||bar.getHeight()!=Math.round((Math.round(34*density)+10)*1.35f))throw new AssertionError("Status height not +35%");
        if(bar.getChildCount()!=3||Math.abs(bar.getChildAt(0).getWidth()-bar.getChildAt(2).getWidth())>1)throw new AssertionError("Unequal status zones");
        android.widget.TextView track=bar.findViewWithTag("status-track");
        if(bar.findViewWithTag("status-artist")!=null)throw new AssertionError("Second track line still present");
        if(track.getTextSize()<20*primary.getResources().getDisplayMetrics().scaledDensity-.5f)throw new AssertionError("Track text too small");
        for(String tag:new String[]{"status-weather","status-location","status-track","status-date","status-time"}){
            android.view.View v=bar.findViewWithTag(tag);if(v==null||v.getHeight()==0)throw new AssertionError("Missing status field "+tag);
            int[] a=new int[2],b=new int[2];v.getLocationOnScreen(a);bar.getLocationOnScreen(b);
            if(a[1]<b[1]||a[1]+v.getHeight()>b[1]+bar.getHeight())throw new AssertionError("Clipped status field "+tag);
            if(((android.widget.TextView)v).getLineCount()!=1||Math.abs(a[1]+v.getHeight()/2f-b[1]-bar.getHeight()/2f)>1)throw new AssertionError("Status field not on single centered row: "+tag);
        }
        java.lang.reflect.Field source=bar.getClass().getDeclaredField("data");source.setAccessible(true);Object data=source.get(bar);
        java.lang.reflect.Method refresh=data.getClass().getDeclaredMethod("media");refresh.setAccessible(true);
        ComponentName access=new ComponentName(getTargetContext(),"com.syu.launcher.dualpane.MediaAccessService");
        boolean alreadyAllowed=getTargetContext().getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(access);
        android.media.session.MediaSession playing=null,paused=null;
        try{
            shellCommand("cmd notification disallow_listener "+access.flattenToString());SystemClock.sleep(300);
            runOnMainSync(()->{try{refresh.invoke(data);}catch(Exception e){throw new RuntimeException(e);}});
            if(!track.getText().toString().contains("enable media access"))throw new AssertionError("No-access placeholder missing");
            shellCommand("cmd notification allow_listener "+access.flattenToString());SystemClock.sleep(1000);
            playing=new android.media.session.MediaSession(getTargetContext(),"status-playing-test");
            paused=new android.media.session.MediaSession(getTargetContext(),"status-paused-test");
            playing.setMetadata(new android.media.MediaMetadata.Builder().putString(android.media.MediaMetadata.METADATA_KEY_TITLE,"Status test track").putString(android.media.MediaMetadata.METADATA_KEY_ARTIST,"Test artist").build());
            paused.setMetadata(new android.media.MediaMetadata.Builder().putString(android.media.MediaMetadata.METADATA_KEY_TITLE,"Paused track").build());
            playing.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(android.media.session.PlaybackState.STATE_PLAYING,0,1).build());playing.setActive(true);
            paused.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(android.media.session.PlaybackState.STATE_PAUSED,0,0).build());paused.setActive(true);
            SystemClock.sleep(500);runOnMainSync(()->{try{refresh.invoke(data);}catch(Exception e){throw new RuntimeException(e);}});
            if(!"Status test track · Test artist".contentEquals(track.getText()))throw new AssertionError("Playing metadata not on one line: "+track.getText());
            paused.release();paused=null;playing.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(android.media.session.PlaybackState.STATE_PAUSED,1000,0).build());
            SystemClock.sleep(300);runOnMainSync(()->{try{refresh.invoke(data);}catch(Exception e){throw new RuntimeException(e);}});
            if(!track.getText().toString().contains(" · Paused · "))throw new AssertionError("Paused status missing");
            java.lang.reflect.Method condition=data.getClass().getDeclaredMethod("condition",int.class);condition.setAccessible(true);
            if(!"Clear".equals(condition.invoke(null,0))||!"Snow".equals(condition.invoke(null,85))||!"Storm".equals(condition.invoke(null,95))||!"—".equals(condition.invoke(null,-1)))throw new AssertionError("Weather mapping failed");
            android.view.View icon=bar.findViewWithTag("status-weather-icon");if(icon==null)throw new AssertionError("Weather icon missing");
            java.lang.reflect.Method iconCondition=icon.getClass().getDeclaredMethod("condition",int.class);iconCondition.setAccessible(true);
            Bitmap previous=null;
            for(int code:new int[]{0,2,3,45,61,71,95,-1}){
                runOnMainSync(()->{try{iconCondition.invoke(icon,code);}catch(Exception e){throw new RuntimeException(e);}});
                Bitmap next=snapshot(icon);if(previous!=null){if(previous.sameAs(next))throw new AssertionError("Weather icons did not change at "+code);previous.recycle();}previous=next;
            }
            if(previous!=null)previous.recycle();
            result.putString("status_bar","PASS: 35% height retained; all fields on one centered line; inline track/artist and date/time; eight distinct vector weather states; media access/priority/paused tests");
        }finally{if(playing!=null)playing.release();if(paused!=null)paused.release();if(!alreadyAllowed)shellCommand("cmd notification disallow_listener "+access.flattenToString());}
    }
    private void checkCarSettings(Activity primary,Bundle result)throws Exception{
        // Earlier cases deliberately open system/other apps. Restore the host
        // before measuring a real rendered settings window, not an obscured one.
        shellCommand("am start -n com.syu.launcher.dualpane/.MainActivity");
        SystemClock.sleep(500);waitForIdleSync();
        java.lang.reflect.Method open=primary.getClass().getDeclaredMethod("settings");open.setAccessible(true);
        java.lang.reflect.Method edit=primary.getClass().getDeclaredMethod("editPaneDpi",int.class);edit.setAccessible(true);
        java.lang.reflect.Method save=primary.getClass().getDeclaredMethod("savePaneDpi",int.class,int.class);save.setAccessible(true);
        java.lang.reflect.Field field=primary.getClass().getDeclaredField("settingsDialog");field.setAccessible(true);
        java.lang.reflect.Field railField=primary.getClass().getDeclaredField("railWindow");railField.setAccessible(true);
        android.content.SharedPreferences prefs=getTargetContext().getSharedPreferences("panes",0);
        int original=prefs.getInt("pane_dpi_1",0),music=prefs.getInt("pane_dpi_0",0);
        runOnMainSync(()->{try{open.invoke(primary);}catch(Exception e){throw new RuntimeException(e);}});waitForIdleSync();SystemClock.sleep(250);
        Dialog dialog=(Dialog)field.get(primary);android.view.View decor=dialog.getWindow().getDecorView();float density=primary.getResources().getDisplayMetrics().density;
        if(decor.getWidth()!=primary.getWindow().getDecorView().getWidth())throw new AssertionError("Settings not full width");
        if(((android.widget.PopupWindow)railField.get(primary)).isShowing())throw new AssertionError("Rail overlays settings");
        for(int i=0;i<4;i++){
            android.view.View tab=decor.findViewWithTag("settings-tab-"+i);
            if(tab==null||tab.getHeight()<Math.round(68*density))throw new AssertionError("Missing/undersized settings tab");
            runOnMainSync(tab::performClick);waitForIdleSync();
        }
        runOnMainSync(()->decor.findViewWithTag("settings-tab-0").performClick());waitForIdleSync();SystemClock.sleep(200);waitForIdleSync();
        android.view.View row=decor.findViewWithTag("settings-row");
        if(row==null||row.getHeight()<Math.round(88*density))throw new AssertionError("Settings row too small: "+(row==null?"missing":row.getHeight()));
        runOnMainSync(()->{try{edit.invoke(primary,1);}catch(Exception e){throw new RuntimeException(e);}});waitForIdleSync();SystemClock.sleep(200);waitForIdleSync();
        android.widget.EditText input=decor.findViewWithTag("settings-dpi-input");
        if(input==null||input.getHeight()<Math.round(64*density))throw new AssertionError("DPI editor not inline/large");
        runOnMainSync(()->{input.setText("1");decor.findViewWithTag("settings-dpi-apply").performClick();});
        if(input.getError()==null||prefs.getInt("pane_dpi_1",0)!=original)throw new AssertionError("Invalid DPI saved");
        runOnMainSync(()->{input.setText("160");decor.findViewWithTag("settings-dpi-apply").performClick();});waitForIdleSync();
        if(prefs.getInt("pane_dpi_1",0)!=160||prefs.getInt("pane_dpi_0",0)!=music||field.get(primary)!=dialog)throw new AssertionError("DPI apply/pane isolation failed");
        runOnMainSync(()->{try{save.invoke(primary,1,original);}catch(Exception e){throw new RuntimeException(e);}decor.findViewWithTag("settings-done").performClick();});waitForIdleSync();SystemClock.sleep(200);
        if(dialog.isShowing()||field.get(primary)!=null||!((android.widget.PopupWindow)railField.get(primary)).isShowing())throw new AssertionError("Done did not restore launcher rail: showing="+dialog.isShowing()+" field="+field.get(primary)+" rail="+((android.widget.PopupWindow)railField.get(primary)).isShowing()+" hostVisible="+primary.getWindow().getDecorView().getWindowVisibility()+" focus="+primary.hasWindowFocus());
        result.putString("car_settings","PASS: fullscreen, four 68dp tabs, 88dp rows, rail hidden/restored, inline 64dp DPI editor validates and saves only selected pane");
    }
    private void checkDrawerDismiss(Activity primary,Bundle result)throws Exception{
        // A short gesture may legitimately click a tile. Keep unrelated app
        // onboarding from stealing focus during the following layout tests.
        ActivityMonitor tileLaunches=new ActivityMonitor(){
            @Override public ActivityResult onStartActivity(Intent intent){return new ActivityResult(Activity.RESULT_CANCELED,null);}
        };
        addMonitor(tileLaunches);
        try{
        java.lang.reflect.Method show=primary.getClass().getDeclaredMethod("showApps");show.setAccessible(true);
        java.lang.reflect.Field drawerField=primary.getClass().getDeclaredField("appDrawer");drawerField.setAccessible(true);
        runOnMainSync(()->{try{show.invoke(primary);}catch(Exception e){throw new RuntimeException(e);}});
        waitForIdleSync();SystemClock.sleep(300);
        Dialog drawer=(Dialog)drawerField.get(primary);
        java.lang.reflect.Field search=drawer.getClass().getDeclaredField("search");search.setAccessible(true);
        if(search.get(drawer)!=null||containsDrawerControls(drawer.getWindow().getDecorView()))throw new AssertionError("Drawer still contains search or Close");
        java.lang.reflect.Field pagesField=drawer.getClass().getDeclaredField("pages");pagesField.setAccessible(true);
        android.view.ViewGroup pages=(android.view.ViewGroup)pagesField.get(drawer);
        android.view.ViewGroup grid=(android.view.ViewGroup)pages.getChildAt(0);
        android.view.ViewGroup row=(android.view.ViewGroup)grid.getChildAt(0);
        if(grid.getChildCount()!=2||row.getChildCount()!=7)throw new AssertionError("Expected 7 x 2 reference grid");
        android.view.ViewGroup tile=(android.view.ViewGroup)row.getChildAt(0);
        int iconSize=Math.round(119*primary.getResources().getDisplayMetrics().density);
        if(tile.getChildAt(0).getWidth()!=iconSize||tile.getChildAt(0).getHeight()!=iconSize)throw new AssertionError("Expected 119dp framed icon");
        android.view.View icon=tile.getChildAt(0),label=tile.getChildAt(1);
        if(icon.getTop()<tile.getPaddingTop()||icon.getRight()>tile.getWidth()-tile.getPaddingRight()||label.getBottom()>tile.getHeight()-tile.getPaddingBottom())throw new AssertionError("Enlarged drawer tile clipped");
        Bitmap drawerImage=snapshot(drawer.getWindow().getDecorView());saveFixture(drawerImage,"drawer-0.53.png");drawerImage.recycle();
        result.putString("drawer_style","PASS: seven columns, two rows, 119dp framed icons (+35% rounded); icon and labels fit tile at 1920x720 / 240dpi");
        java.lang.reflect.Field pagerField=drawer.getClass().getDeclaredField("pager");pagerField.setAccessible(true);
        android.view.View pager=(android.view.View)pagerField.get(drawer);
        java.lang.reflect.Field pageField=drawer.getClass().getDeclaredField("page"),countField=drawer.getClass().getDeclaredField("pageCount");pageField.setAccessible(true);countField.setAccessible(true);
        int[] xy=new int[2];pager.getLocationInWindow(xy);
        float x=xy[0]+pager.getWidth()*.7f,y=xy[1]+pager.getHeight()*.35f;
        if(countField.getInt(drawer)>1){
            runOnMainSync(()->drawerSwipe(drawer,x,y,x-pager.getWidth()*.45f,y+3,false));
            waitForIdleSync();SystemClock.sleep(300);
            if(!drawer.isShowing()||pageField.getInt(drawer)!=1)throw new AssertionError("Horizontal swipe no longer pages");
        }
        float density=primary.getResources().getDisplayMetrics().density;
        runOnMainSync(()->drawerSwipe(drawer,x,y,x+2,y+30*density,false));
        if(!drawer.isShowing())throw new AssertionError("Short drag dismissed drawer");
        runOnMainSync(()->drawerSwipe(drawer,x,y,x+2,y+90*density,true));
        if(!drawer.isShowing())throw new AssertionError("Canceled drag dismissed drawer");
        runOnMainSync(()->drawerSwipe(drawer,x,y,x+2,y-90*density,false));
        if(!drawer.isShowing())throw new AssertionError("Upward swipe dismissed drawer");
        runOnMainSync(()->drawerSwipe(drawer,x,y,x+2,y+90*density,false));
        waitForIdleSync();
        if(drawer.isShowing()||drawerField.get(primary)!=null)throw new AssertionError("Downward swipe did not dismiss and clear drawer");
        result.putString("drawer_dismiss","PASS: search/Close absent; horizontal paging retained; short/upward/canceled drags stay open; downward swipe dismisses");
        }finally{removeMonitor(tileLaunches);}
    }
    private boolean containsDrawerControls(android.view.View view){
        if(view instanceof android.widget.EditText)return true;
        if(view instanceof android.widget.TextView&&"Close".contentEquals(((android.widget.TextView)view).getText()))return true;
        if(view instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)view;for(int i=0;i<group.getChildCount();i++)if(containsDrawerControls(group.getChildAt(i)))return true;}
        return false;
    }
    private void drawerSwipe(Dialog dialog,float x,float y,float endX,float endY,boolean cancel){
        long now=SystemClock.uptimeMillis();
        for(int i=0;i<=5;i++){
            int action=i==0?android.view.MotionEvent.ACTION_DOWN:i==5?(cancel?android.view.MotionEvent.ACTION_CANCEL:android.view.MotionEvent.ACTION_UP):android.view.MotionEvent.ACTION_MOVE;
            android.view.MotionEvent event=android.view.MotionEvent.obtain(now,now+i*35,action,x+(endX-x)*i/5,y+(endY-y)*i/5,0);
            dialog.dispatchTouchEvent(event);event.recycle();
        }
    }
    private void checkSwappedActions(Activity primary,android.view.View rail,Bundle result)throws Exception{
        java.lang.reflect.Field drawer=primary.getClass().getDeclaredField("appDrawer");drawer.setAccessible(true);
        java.lang.reflect.Field settings=primary.getClass().getDeclaredField("settingsDialog");settings.setAccessible(true);
        runOnMainSync(()->{
            try{
                long now=SystemClock.uptimeMillis();float x=rail.getWidth()/2f,y=rail.getHeight()*5.5f/6f;
                touch(rail,android.view.MotionEvent.ACTION_DOWN,now,now,x,y);
                touch(rail,android.view.MotionEvent.ACTION_UP,now,now+30,x,y);
                Dialog dialog=(Dialog)drawer.get(primary);
                if(dialog==null||!dialog.isShowing())throw new AssertionError("Bottom row did not open Apps");
                dialog.dismiss();
                // Exercise physical touch dispatch, not the independent accessibility path.
                y=rail.getHeight()*5.5f/6f;
                touch(rail,android.view.MotionEvent.ACTION_DOWN,now+100,now+100,x,y);
                touch(rail,android.view.MotionEvent.ACTION_UP,now+100,now+100+android.view.ViewConfiguration.getLongPressTimeout()+100,x,y);
                dialog=(Dialog)settings.get(primary);
                if(dialog==null||!dialog.isShowing())throw new AssertionError("Apps hold did not open launcher settings");
                dialog.dismiss();
            }catch(ReflectiveOperationException e){throw new RuntimeException(e);}
        });
        ActivityMonitor monitor=addMonitor(new IntentFilter(android.provider.Settings.ACTION_SETTINGS),new ActivityResult(Activity.RESULT_CANCELED,null),true);
        try{
            final long heldAt=SystemClock.uptimeMillis();
            runOnMainSync(()->touch(rail,android.view.MotionEvent.ACTION_DOWN,heldAt,heldAt,rail.getWidth()/2f,rail.getHeight()*5.5f/6f));
            SystemClock.sleep(android.view.ViewConfiguration.getLongPressTimeout()+150);waitForIdleSync();
            Dialog heldDialog=(Dialog)settings.get(primary);
            if(heldDialog==null||!heldDialog.isShowing())throw new AssertionError("Settings timer-driven held touch did not open local settings");
            if(monitor.getHits()!=0)throw new AssertionError("Long hold launched Android settings");
            runOnMainSync(()->touch(rail,android.view.MotionEvent.ACTION_UP,heldAt,SystemClock.uptimeMillis(),rail.getWidth()/2f,rail.getHeight()*5.5f/6f));
            if(settings.get(primary)!=heldDialog||!heldDialog.isShowing())throw new AssertionError("Settings hold release generated a second action");
            runOnMainSync(heldDialog::dismiss);
            runOnMainSync(()->{
                long now=SystemClock.uptimeMillis();float x=rail.getWidth()/2f,y=rail.getHeight()*4.5f/6f;
                touch(rail,android.view.MotionEvent.ACTION_DOWN,now,now,x,y);
                touch(rail,android.view.MotionEvent.ACTION_UP,now,now+30,x,y);
            });
            if(monitor.getHits()!=0)throw new AssertionError("Media Share still opens Android settings");
            runOnMainSync(()->{
                if(rail.getAccessibilityNodeProvider().performAction(4,android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK,null))throw new AssertionError("Share has stale settings long action");
                if(!rail.getAccessibilityNodeProvider().performAction(5,android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK,null))throw new AssertionError("Apps missing accessible settings action");
            });
            Dialog accessible=(Dialog)settings.get(primary);
            if(accessible==null||!accessible.isShowing())throw new AssertionError("Accessible Apps hold did not open settings");
            runOnMainSync(accessible::dismiss);
        }finally{removeMonitor(monitor);}
        result.putString("swapped_actions","PASS: Apps tap opens drawer; timed and delayed-UP holds plus accessibility open settings; hold release does not also click; Media Share never opens system settings");
    }
    private void checkMediaShare(Activity primary,android.view.View rail,Bundle result)throws Exception{
        java.lang.reflect.Field panesField=primary.getClass().getDeclaredField("panes");panesField.setAccessible(true);
        Object[] panes=(Object[])panesField.get(primary);
        java.lang.reflect.Field live=panes[0].getClass().getDeclaredField("live"),component=panes[0].getClass().getDeclaredField("component"),surfaceField=panes[0].getClass().getDeclaredField("surface");
        live.setAccessible(true);component.setAccessible(true);surfaceField.setAccessible(true);
        boolean[] oldLive={live.getBoolean(panes[0]),live.getBoolean(panes[1])};Object[] oldComponents={component.get(panes[0]),component.get(panes[1])};
        java.util.List<Intent> requests=new java.util.ArrayList<>();
        ActivityMonitor monitor=new ActivityMonitor(){public ActivityResult onStartActivity(Intent intent){
            if("mm.technomation.hconnect.action.CAST_DUET_PANE".equals(intent.getAction())){requests.add(new Intent(intent));return new ActivityResult(Activity.RESULT_CANCELED,null);}return null;
        }};addMonitor(monitor);
        try{
            runOnMainSync(()->{try{live.setBoolean(panes[0],false);live.setBoolean(panes[1],false);}catch(Exception e){throw new RuntimeException(e);}
                rail.getAccessibilityNodeProvider().performAction(4,android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,null);});
            if(!requests.isEmpty())throw new AssertionError("Shared without a live YouTube pane");
            for(int pane=0;pane<2;pane++){
                final int selected=pane;
                android.view.SurfaceView surface=(android.view.SurfaceView)surfaceField.get(panes[pane]);
                Rect rect=new Rect();surface.getLocalVisibleRect(rect);int[] xy=new int[2];surface.getLocationOnScreen(xy);rect.offset(xy[0],xy[1]);
                Point size=new Point();surface.getDisplay().getRealSize(size);rect.intersect(0,0,size.x,size.y);
                int[] expected={rect.left,rect.top,rect.right,rect.bottom,size.x,size.y};
                runOnMainSync(()->{try{for(int i=0;i<2;i++)live.setBoolean(panes[i],i==selected);
                    component.set(panes[selected],new ComponentName("com.google.android.youtube","TestActivity"));
                    long now=SystemClock.uptimeMillis();float x=rail.getWidth()/2f,y=rail.getHeight()*4.5f/6f;
                    touch(rail,android.view.MotionEvent.ACTION_DOWN,now,now,x,y);touch(rail,android.view.MotionEvent.ACTION_UP,now,now+30,x,y);
                }catch(Exception e){throw new RuntimeException(e);}});
                if(requests.size()!=pane+1)throw new AssertionError("Share tap did not immediately dispatch");
                Intent sent=requests.get(pane);
                if(!"mm.technomation.hconnect".equals(sent.getPackage())||!java.util.Arrays.equals(expected,sent.getIntArrayExtra("paneBounds")))throw new AssertionError("Wrong HConnect package or bounds");
            }
            android.view.accessibility.AccessibilityNodeInfo share=rail.getAccessibilityNodeProvider().createAccessibilityNodeInfo(4),apps=rail.getAccessibilityNodeProvider().createAccessibilityNodeInfo(5);
            if(!"Media Share".contentEquals(share.getContentDescription())||share.isLongClickable()||!apps.isLongClickable())throw new AssertionError("Rail metadata");
            share.recycle();apps.recycle();
        }finally{removeMonitor(monitor);runOnMainSync(()->{try{for(int i=0;i<2;i++){live.setBoolean(panes[i],oldLive[i]);component.set(panes[i],oldComponents[i]);}}catch(Exception e){throw new RuntimeException(e);}});}
        result.putString("media_share","PASS: no-live guard; physical tap dispatches package-scoped HConnect intent with exact pane/screen bounds for either hosted YouTube pane; no real capture launched");
    }
    private void touch(android.view.View view,int action,long down,long time,float x,float y){android.view.MotionEvent event=android.view.MotionEvent.obtain(down,time,action,x,y,0);try{view.onTouchEvent(event);}finally{event.recycle();}}
    private void configurationTest(Bundle result)throws Exception{
        Application app=(Application)getTargetContext().getApplicationContext();
        final java.util.List<String> events=new java.util.concurrent.CopyOnWriteArrayList<>();
        final java.util.concurrent.atomic.AtomicInteger created=new java.util.concurrent.atomic.AtomicInteger(),destroyed=new java.util.concurrent.atomic.AtomicInteger();
        Application.ActivityLifecycleCallbacks callbacks=new Application.ActivityLifecycleCallbacks(){
            public void onActivityCreated(Activity a,Bundle b){created.incrementAndGet();events.add("create "+a.getClass().getName()+" @"+System.identityHashCode(a));}
            public void onActivityDestroyed(Activity a){destroyed.incrementAndGet();events.add("destroy "+a.getClass().getName()+" changing="+a.isChangingConfigurations()+" configMask=0x"+Integer.toHexString(a.getChangingConfigurations()));}
            public void onActivityStarted(Activity a){}public void onActivityResumed(Activity a){}public void onActivityPaused(Activity a){}public void onActivityStopped(Activity a){}public void onActivitySaveInstanceState(Activity a,Bundle b){}
        };
        int original=getTargetContext().getSystemService(UiModeManager.class).getNightMode();
        try{
            shellCommand("cmd uimode night no");SystemClock.sleep(300);
            getTargetContext().getSharedPreferences("panes",0).edit().putBoolean("enabled",false).putBoolean("dashboard_primary",false).putBoolean("compact_dashboard",false).commit();
            app.registerActivityLifecycleCallbacks(callbacks);
            Activity primary=startActivitySync(new Intent().setComponent(new ComponentName(getTargetContext(),"com.syu.launcher.dualpane.MainActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());
            Activity dashboard=startActivitySync(new Intent().setComponent(new ComponentName(getTargetContext(),"dev.vehicledashboard.MainActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("secondary_only",true),ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle());
            waitForIdleSync();SystemClock.sleep(400);
            int before=created.get(),pid=android.os.Process.myPid();
            for(String night:new String[]{"yes","no","yes","no"}){
                shellCommand("cmd uimode night "+night);SystemClock.sleep(600);waitForIdleSync();
                if(configurationExpect.equals("preserve"))runOnMainSync(()->{
                    int expected=night.equals("yes")?android.content.res.Configuration.UI_MODE_NIGHT_YES:android.content.res.Configuration.UI_MODE_NIGHT_NO;
                    for(Activity a:new Activity[]{primary,dashboard})if((a.getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)!=expected)throw new AssertionError("Night configuration not delivered: "+night+" "+a.getClass().getName());
                });
            }
            int after=created.get();
            if(configurationExpect.equals("recreate")&&(after<=before||!primary.isDestroyed()||!dashboard.isDestroyed()))throw new AssertionError("No baseline recreation: "+events);
            if(configurationExpect.equals("preserve")&&(after!=before||primary.isDestroyed()||dashboard.isDestroyed()))throw new AssertionError("Unexpected recreation: "+events);
            if(android.os.Process.myPid()!=pid)throw new AssertionError("Process changed");
            result.putString("configuration",configurationExpect+": 4 night-mode transitions; activity creates "+before+" -> "+after+"; destroyed="+destroyed.get()+"; PID unchanged="+pid+"\n"+events);
        }finally{app.unregisterActivityLifecycleCallbacks(callbacks);shellCommand("cmd uimode night "+(original==0?"auto":original==1?"no":original==2?"yes":"custom_schedule"));}
    }
    private String shellCommand(String command)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(command))){byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);}return out.toString("UTF-8");
    }
    private String secondaryDisplayState(int id)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand("dumpsys activity activities"))){
            byte[] buffer=new byte[4096];int count;while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
        }
        String dump=out.toString("UTF-8"),marker="Display #"+id;
        int start=dump.indexOf(marker);if(start<0)return "No "+marker;
        int end=dump.indexOf("Display #",start+marker.length());return dump.substring(start,end<0?dump.length():end);
    }
    private String checkLayouts(Activity primary,android.view.View rail,android.view.View compact)throws Exception{
        java.lang.reflect.Field panesField=primary.getClass().getDeclaredField("panes");panesField.setAccessible(true);
        Object[] panes=(Object[])panesField.get(primary);
        android.view.View music=(android.view.View)panes[0],map=(android.view.View)panes[1];
        android.view.View dashboard=((android.view.ViewGroup)compact).getChildAt(0);
        java.lang.reflect.Field layoutField=primary.getClass().getDeclaredField("layout");layoutField.setAccessible(true);
        Object layout=layoutField.get(primary);
        java.lang.reflect.Field splitField=layout.getClass().getDeclaredField("split"),videoField=layout.getClass().getDeclaredField("musicVideo");
        splitField.setAccessible(true);videoField.setAccessible(true);
        java.lang.reflect.Method relayout=primary.getClass().getDeclaredMethod("layoutPanes");relayout.setAccessible(true);
        StringBuilder report=new StringBuilder();
        for(int scenario=0;scenario<4;scenario++){
            final int split=scenario==0?65:scenario==1?35:50;
            final boolean video=scenario==3;
            runOnMainSync(()->{try{splitField.setInt(layout,split);videoField.setBoolean(layout,video);relayout.invoke(primary);}catch(Exception e){throw new RuntimeException(e);}});
            waitForIdleSync();SystemClock.sleep(200);waitForIdleSync();
            int beforeMusic=music.getWidth(),beforeMap=map.getWidth();
            toggleCompactFixture(primary);
            waitForIdleSync();SystemClock.sleep(200);waitForIdleSync();
            int gap=compact.getPaddingRight(),expected=(beforeMusic+beforeMap-gap)/3;
            if(dashboard.getWidth()!=expected)throw new AssertionError("Dashboard not one third: "+dashboard.getWidth()+" != "+expected);
            if(Math.abs(music.getWidth()-expected)>1||Math.abs(map.getWidth()-expected)>1)throw new AssertionError("Three columns not equal");
            if(music.getWidth()+map.getWidth()+dashboard.getWidth()+gap!=beforeMusic+beforeMap)throw new AssertionError("Lost content width");
            report.append(video?"video":split+"/"+(100-split)).append(": ").append(beforeMusic).append('/').append(beforeMap).append(" -> ").append(music.getWidth()).append('/').append(map.getWidth()).append('/').append(dashboard.getWidth()).append("; ");
            int stableMusic=music.getWidth(),stableMap=map.getWidth();
            runOnMainSync(()->{try{for(int i=0;i<5;i++)relayout.invoke(primary);}catch(Exception e){throw new RuntimeException(e);}});
            waitForIdleSync();
            if(music.getWidth()!=stableMusic||map.getWidth()!=stableMap||dashboard.getWidth()!=expected)throw new AssertionError("Repeated layout shrank columns");
            toggleCompactFixture(primary);
            waitForIdleSync();SystemClock.sleep(200);waitForIdleSync();
            if(music.getWidth()!=beforeMusic||map.getWidth()!=beforeMap)throw new AssertionError("Closing compact did not restore original widths");
        }
        return report.toString();
    }
    private Bitmap snapshot(android.view.View view){final Bitmap[] result=new Bitmap[1];runOnMainSync(()->{result[0]=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);view.draw(new Canvas(result[0]));});return result[0];}
    private void saveFixture(Bitmap bitmap,String name){
        Canvas canvas=new Canvas(bitmap);Paint p=new Paint(3);p.setColor(0xffffb947);p.setTextSize(14);canvas.drawText("SIMULATED DATA · UI TEST",8,16,p);
        File fixture=new File(getTargetContext().getExternalFilesDir(null),name);
        // Reinstall tests can leave an old-UID screenshot in the app directory.
        // Replace only this generated fixture rather than reopening that inode.
        if(fixture.exists()&&!fixture.delete())throw new IllegalStateException("Cannot replace test fixture: "+name);
        try(FileOutputStream out=new FileOutputStream(fixture)){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}catch(IOException e){throw new RuntimeException(e);}
    }
}
