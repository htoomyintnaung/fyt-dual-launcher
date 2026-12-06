package com.syu.launcher.dualpane.survivaltest;
import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.media.ImageReader;
import android.os.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.*;

public final class TaskSurvivalTest extends Instrumentation {
    private static final String TOKEN="com.syu.launcher.dualpane.DisplayBridge.v1";
    private final String[] packages={"dev.dualpane.sessionmusic","dev.dualpane.sessionmaps"};
    private final ImageReader[] readers=new ImageReader[2];
    private final ArrayList<ParcelFileDescriptor[]> transports=new ArrayList<>();
    private IBinder helper;private int helperPid;
    private Activity dpiHost;
    private boolean recoverProcess;
    private final int[] ids=new int[2],taskIds=new int[2];private final String[] sessions=new String[2];
    interface Write {void write(Parcel p);}
    public void onCreate(Bundle args){super.onCreate(args);recoverProcess="true".equals(args.getString("recover_process","false"));start();}
    public void onStart(){
        Bundle result=new Bundle();StringBuilder evidence=new StringBuilder();
        try{
            if(!recoverProcess)for(String pkg:packages)shell("am force-stop "+pkg);
            for(int pane=0;pane<2;pane++){
                readers[pane]=ImageReader.newInstance(900,650,PixelFormat.RGBA_8888,3);
                readers[pane].setOnImageAvailableListener(r->{try(android.media.Image image=r.acquireLatestImage()){}},new Handler(Looper.getMainLooper()));
            }
            if(recoverProcess){
                for(int pane=0;pane<2;pane++){String state=probe(pane);sessions[pane]=field(state,"session");taskIds[pane]=Integer.parseInt(field(state,"task"));}
                connect();createAndLaunch();verify(0,ids[0]);verify(1,ids[1]);
                evidence.append("New launcher process + private persisted custody: recovered both original task IDs and sessions\n");
            }else{
            connect();
            shell("am start -n "+packages[0]+"/dev.dualpane.sessionfixture.SessionActivity");
            boolean rejected=false;try{createAndLaunch();}catch(Exception expected){if(expected.toString().contains("already running on another screen"))rejected=true;else throw expected;}
            if(!rejected)throw new AssertionError("Unowned standalone task was silently claimed");
            evidence.append("Unowned standalone app: automatic claim rejected\n");
            shell("am force-stop "+packages[0]);createAndLaunch();
            for(int pane=0;pane<2;pane++){String state=probe(pane);sessions[pane]=field(state,"session");taskIds[pane]=Integer.parseInt(field(state,"task"));evidence.append("Initial ").append(state).append('\n');}
            for(int cycle=0;cycle<3;cycle++){
                if(cycle==1){run(8,null);helper=null;} // Whole-helper retirement with both apps live.
                else for(int pane=0;pane<2;pane++){final int p=pane;run(6,out->out.writeInt(p));}
                verify(0,0);verify(1,0);
                if(helper!=null){run(8,null);helper=null;}
                connect();createAndLaunch();verify(0,ids[0]);verify(1,ids[1]);
                evidence.append("Cycle ").append(cycle+1).append(": both same task IDs and in-memory sessions survived park -> helper replacement -> return\n");
            }
            // Abrupt helper death: no orderly CLOSE/STOP transaction at all.
            shell("kill -9 "+helperPid);helper=null;
            SystemClock.sleep(1500);verify(0,0);verify(1,0);
            connect();createAndLaunch();verify(0,ids[0]);verify(1,ids[1]);
            evidence.append("SIGKILL helper: Android moved both tasks to display 0; same IDs/sessions restored by new helper\n");
            // CLOSE_WAIT (normal app-drawer release) must also preserve the running task.
            run(20,out->out.writeInt(0));verify(0,0);verify(1,ids[1]);
            evidence.append("CLOSE_WAIT: music survived outside; maps remained in pane\n");
            verifyUpdateHandoff();verify(0,0);verify(1,0);
            evidence.append("Update preflight barrier: both original task IDs and in-memory sessions confirmed on display 0 before install callback\n");
            verifyPaneDpi(evidence);
            }
            result.putString("result","PASS\n"+evidence);
        }catch(Throwable e){result.putString("error",android.util.Log.getStackTraceString(e)+"\n"+evidence);}
        finally{
            if(helper!=null)try{run(8,null);}catch(Exception ignored){}
            for(ParcelFileDescriptor[] pair:transports)for(ParcelFileDescriptor fd:pair)try{fd.close();}catch(Exception ignored){}
            for(ImageReader reader:readers)if(reader!=null)reader.close();
        }
        finish(result.containsKey("error")?Activity.RESULT_CANCELED:Activity.RESULT_OK,result);
    }
    private void connect()throws Exception{
        String nonce=UUID.randomUUID().toString();AtomicReference<IBinder> connected=new AtomicReference<>();
        Class<?> provider=Class.forName("com.syu.launcher.dualpane.BridgeProvider"),listener=Class.forName("com.syu.launcher.dualpane.BridgeProvider$Listener");
        Method expect=provider.getDeclaredMethod("expect",String.class,listener);expect.setAccessible(true);
        Object callback=Proxy.newProxyInstance(listener.getClassLoader(),new Class<?>[]{listener},(proxy,method,args)->{if(method.getName().equals("attached"))connected.set((IBinder)args[0]);return null;});
        expect.invoke(null,nonce,callback);
        String command="/system/bin/env CLASSPATH="+getTargetContext().getApplicationInfo().sourceDir+" /system/bin/app_process /system/bin com.syu.launcher.dualpane.ShellMain "+getTargetContext().getApplicationInfo().uid+" "+nonce;
        ParcelFileDescriptor[] transport=getUiAutomation().executeShellCommandRw(command);transports.add(transport);
        StringBuffer output=new StringBuffer();new Thread(()->{try(BufferedReader input=new BufferedReader(new InputStreamReader(new ParcelFileDescriptor.AutoCloseInputStream(transport[0])))){String line;while((line=input.readLine())!=null)output.append(line).append('\n');}catch(Exception ignored){}},"helper-test-output").start();
        long deadline=SystemClock.elapsedRealtime()+15000;
        while(connected.get()==null&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(50);
        helper=connected.get();if(helper==null)throw new AssertionError("Helper did not attach: "+output);
        Parcel hello=call(1,null);hello.readInt();String description=hello.readString();helperPid=hello.readInt();hello.recycle();
        if(helperPid<=0)throw new AssertionError("No helper PID: "+description);
    }
    private void verifyUpdateHandoff()throws Exception{
        getTargetContext().getSharedPreferences("panes",0).edit().putBoolean("enabled",false).putBoolean("dashboard_auto",false).commit();
        Activity primary=startActivitySync(new Intent().setClassName(getTargetContext(),"com.syu.launcher.dualpane.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        dpiHost=primary;
        Class<?> hostClass=primary.getClass(),backendClass=Class.forName("com.syu.launcher.dualpane.VirtualDisplayBackend");
        Constructor<?> ctor=backendClass.getDeclaredConstructor(hostClass,IBinder.class);ctor.setAccessible(true);
        Field field=hostClass.getDeclaredField("backend");field.setAccessible(true);
        Method park=hostClass.getDeclaredMethod("parkForUpdate",Runnable.class,java.util.function.Consumer.class);park.setAccessible(true);
        java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);AtomicReference<String> failure=new AtomicReference<>();
        runOnMainSync(()->{try{field.set(primary,ctor.newInstance(primary,helper));park.invoke(null,(Runnable)done::countDown,(java.util.function.Consumer<String>)error->{failure.set(error);done.countDown();});}catch(Exception e){failure.set(e.toString());done.countDown();}});
        if(!done.await(15,java.util.concurrent.TimeUnit.SECONDS)||failure.get()!=null)throw new AssertionError("Update task parking failed: "+failure.get());
    }
    private void verifyPaneDpi(StringBuilder evidence)throws Exception{
        Activity primary=dpiHost;
        // Parking brings fixture tasks to the foreground; restore the host surface first.
        shell("am start -n com.syu.launcher.dualpane/.MainActivity");
        SystemClock.sleep(500);waitForIdleSync();
        Class<?> host=primary.getClass(),type=Class.forName("com.syu.launcher.dualpane.VirtualDisplayBackend");
        Constructor<?> ctor=type.getDeclaredConstructor(host,IBinder.class);ctor.setAccessible(true);
        Field backend=host.getDeclaredField("backend");backend.setAccessible(true);
        Method save=host.getDeclaredMethod("savePaneDpi",int.class,int.class);save.setAccessible(true);
        Method density=host.getDeclaredMethod("paneDpi",int.class);density.setAccessible(true);
        Method launch=type.getDeclaredMethod("restore",int.class,ComponentName.class);launch.setAccessible(true);
        Method release=type.getDeclaredMethod("release");release.setAccessible(true);
        android.content.SharedPreferences prefs=getTargetContext().getSharedPreferences("panes",0);
        prefs.edit().remove("pane_dpi_0").remove("pane_dpi_1").commit();
        android.hardware.display.DisplayManager manager=primary.getSystemService(android.hardware.display.DisplayManager.class);
        java.util.Map<Integer,Integer> physical=new java.util.HashMap<>();
        for(android.view.Display display:manager.getDisplays())physical.put(display.getDisplayId(),displayDpi(display));
        AtomicReference<Object> target=new AtomicReference<>();
        runOnMainSync(()->{try{
            target.set(ctor.newInstance(primary,helper));backend.set(primary,target.get());
            for(int p=0;p<2;p++)launch.invoke(target.get(),p,new ComponentName(packages[p],"dev.dualpane.sessionfixture.SessionActivity"));
        }catch(Exception e){throw new RuntimeException(e);}});
        int system=primary.getResources().getDisplayMetrics().densityDpi;
        try{
            SystemClock.sleep(1800);waitForIdleSync();
            for(int p=0;p<2;p++){ids[p]=Integer.parseInt(field(probe(p),"display"));if(ids[p]==0)throw new AssertionError("Pane not embedded");verify(p,ids[p]);}
            assertDensity(manager,system,system);
            runOnMainSync(()->{try{save.invoke(primary,1,160);}catch(Exception e){throw new RuntimeException(e);}});
            assertDensity(manager,system,160);verify(0,ids[0]);verify(1,ids[1]);
            runOnMainSync(()->{try{save.invoke(primary,0,320);}catch(Exception e){throw new RuntimeException(e);}});
            assertDensity(manager,320,160);verify(0,ids[0]);verify(1,ids[1]);
            if(prefs.getInt("pane_dpi_0",0)!=320||prefs.getInt("pane_dpi_1",0)!=160)throw new AssertionError("Overrides not saved independently");
            if((Integer)density.invoke(primary,0)!=320||(Integer)density.invoke(primary,1)!=160)throw new AssertionError("Saved DPI not resolved");
            runOnMainSync(()->{try{save.invoke(primary,1,0);}catch(Exception e){throw new RuntimeException(e);}});
            assertDensity(manager,320,system);
            if(prefs.contains("pane_dpi_1"))throw new AssertionError("Reset not removed");
            for(java.util.Map.Entry<Integer,Integer> entry:physical.entrySet())
                if(displayDpi(manager.getDisplay(entry.getKey()))!=entry.getValue())throw new AssertionError("Physical display changed");
            evidence.append("Pane DPI: real backend applied Maps 160 / Music 320 independently; same display IDs, task IDs and fixture sessions; reset Maps to system; other displays unchanged; preferences independent\n");
        }finally{
            runOnMainSync(()->{try{save.invoke(primary,0,0);save.invoke(primary,1,0);release.invoke(target.get());backend.set(primary,null);}catch(Exception e){throw new RuntimeException(e);}});
            SystemClock.sleep(700);
        }
    }
    private static int displayDpi(android.view.Display display){
        if(display==null)throw new AssertionError("Display missing");
        android.util.DisplayMetrics metrics=new android.util.DisplayMetrics();display.getRealMetrics(metrics);return metrics.densityDpi;
    }
    private void assertDensity(android.hardware.display.DisplayManager manager,int music,int maps){
        long end=SystemClock.elapsedRealtime()+5000;
        while(SystemClock.elapsedRealtime()<end){
            if(displayDpi(manager.getDisplay(ids[0]))==music&&displayDpi(manager.getDisplay(ids[1]))==maps)return;
            SystemClock.sleep(50);
        }
        throw new AssertionError("Density mismatch: wanted "+music+"/"+maps+" actual "+displayDpi(manager.getDisplay(ids[0]))+"/"+displayDpi(manager.getDisplay(ids[1])));
    }
    private void createAndLaunch()throws Exception{
        for(int pane=0;pane<2;pane++){
            final int p=pane;Parcel response=call(2,out->{out.writeInt(p);out.writeInt(900);out.writeInt(650);out.writeInt(240);readers[p].getSurface().writeToParcel(out,0);});ids[p]=response.readInt();response.recycle();
            run(4,out->{out.writeInt(p);out.writeString(packages[p]+"/dev.dualpane.sessionfixture.SessionActivity");});
        }
        SystemClock.sleep(700);
    }
    private void verify(int pane,int display)throws Exception{
        String state=probe(pane);
        if(!sessions[pane].equals(field(state,"session"))||taskIds[pane]!=Integer.parseInt(field(state,"task"))||display!=Integer.parseInt(field(state,"display")))throw new AssertionError("Session/task/display changed: "+state+" expected "+sessions[pane]+" task="+taskIds[pane]+" display="+display);
    }
    private String probe(int pane)throws Exception{
        String output=shell("dumpsys activity "+packages[pane]);Matcher matcher=Pattern.compile("SESSION_PROBE[^\\r\\n]*").matcher(output);
        if(!matcher.find())throw new AssertionError("Missing session: "+output);return matcher.group();
    }
    private String field(String line,String name){Matcher m=Pattern.compile("(?:^| )"+name+"=([^ ]+)").matcher(line);if(!m.find())throw new AssertionError("Missing "+name+": "+line);return m.group(1);}
    private Parcel call(int code,Write writer)throws Exception{
        Parcel in=Parcel.obtain(),out=Parcel.obtain();try{in.writeInterfaceToken(TOKEN);if(writer!=null)writer.write(in);if(!helper.transact(code,in,out,0))throw new AssertionError("Missing operation "+code);out.readException();return out;}catch(Exception e){out.recycle();throw e;}finally{in.recycle();}
    }
    private void run(int code,Write writer)throws Exception{Parcel reply=call(code,writer);reply.recycle();}
    private String shell(String command)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream input=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(command))){byte[] buffer=new byte[4096];int n;while((n=input.read(buffer))!=-1)out.write(buffer,0,n);}return out.toString("UTF-8");
    }
}
