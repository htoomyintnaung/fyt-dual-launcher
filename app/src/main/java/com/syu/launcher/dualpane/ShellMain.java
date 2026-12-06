package com.syu.launcher.dualpane;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.hardware.display.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import java.io.*;
import java.util.concurrent.*;

/** Entrypoint launched by authorized ADB, never by the ordinary application UID. */
public final class ShellMain {
    public static void main(String[] args){
        try{
            int uid=android.os.Process.myUid();
            if(uid!=2000&&uid!=0)throw new SecurityException("Start this helper through authorized ADB, not the app UID");
            if(args.length!=2)throw new IllegalArgumentException("Expected owner UID and launch nonce");
            Looper.prepareMainLooper();
            Class<?> thread=Class.forName("android.app.ActivityThread");
            Object activityThread=thread.getMethod("systemMain").invoke(null);
            Context system=(Context)thread.getMethod("getSystemContext").invoke(activityThread);
            Context shell=system.createPackageContext("com.android.shell",Context.CONTEXT_IGNORE_SECURITY);
            int owner=Integer.parseInt(args[0]);
            if(shell.getPackageManager().getApplicationInfo("com.syu.launcher.dualpane",0).uid!=owner)throw new SecurityException("Owner UID mismatch");
            DisplayService service=new DisplayService(shell,owner);
            Bundle extras=new Bundle();extras.putBinder("service",service);
            // app_process has no registered ApplicationThread. Use the external-provider
            // route used by shell, not Context's ordinary application acquisition path.
            Object am=ActivityManager.class.getMethod("getService").invoke(null);
            Binder providerToken=new Binder();
            Object holder=Hidden.call(am,"getContentProviderExternal",new Class<?>[]{String.class,int.class,IBinder.class,String.class},BridgeProtocol.AUTHORITY,owner/100000,providerToken,"DualPane");
            if(holder==null)throw new IllegalStateException("Launcher provider unavailable");
            Bundle reply;
            try{
                Object provider=Hidden.field(holder,"provider");
                AttributionSource attribution=new AttributionSource.Builder(uid).setPackageName("com.android.shell").build();
                reply=(Bundle)Hidden.call(provider,"call",new Class<?>[]{AttributionSource.class,String.class,String.class,String.class,Bundle.class},attribution,BridgeProtocol.AUTHORITY,"attach",args[1],extras);
            }finally{Hidden.call(am,"removeContentProviderExternal",new Class<?>[]{String.class,IBinder.class},BridgeProtocol.AUTHORITY,providerToken);}
            if(reply==null||reply.getBinder("lifetime")==null)throw new SecurityException("UI did not accept helper");
            service.custody=new TaskCustody.Remote(reply.getBinder("custody"));
            reply.getBinder("lifetime").linkToDeath(service::shutdown,0);
            System.out.println("DualPane helper ready · uid="+uid);
            // Also exit if the ADB shell transport disappears while the UI stays alive.
            new Thread(()->{try{while(System.in.read()!=-1){}}catch(IOException ignored){}service.shutdown();},"ADB-lifetime").start();
            Looper.loop();
        }catch(Throwable e){System.err.println("DualPane helper: "+Hidden.error(e));System.exit(1);}
    }

    private static final class DisplayService extends Binder {
        final Context context;final int owner;
        final Handler main=new Handler(Looper.getMainLooper());
        final VirtualDisplay[] displays=new VirtualDisplay[2];
        final Surface[] surfaces=new Surface[2];
        final ComponentName[] apps=new ComponentName[2];
        // Public, own content, touch, trusted, own focus. Deliberately NOT
        // DESTROY_CONTENT_ON_REMOVAL (256): Android must preserve tasks on helper death.
        static final int DISPLAY_FLAGS=1|8|64|1024|8192;
        TaskCustody.Remote custody;
        boolean stopped;
        DirectCameraEngine camera;
        CameraScan scan;
        private DirectCameraEngine camera(){if(camera==null)camera=new DirectCameraEngine(context,main);return camera;}
        DisplayService(Context c,int uid){context=c;owner=uid;attachInterface(null,BridgeProtocol.DESCRIPTOR);}
        @Override protected boolean onTransact(int code,Parcel request,Parcel reply,int flags)throws RemoteException{
            if(code==INTERFACE_TRANSACTION){reply.writeString(BridgeProtocol.DESCRIPTOR);return true;}
            if(Binder.getCallingUid()!=owner)throw new SecurityException("Display helper belongs to a different app");
            request.enforceInterface(BridgeProtocol.DESCRIPTOR);
            long identity=Binder.clearCallingIdentity();
            try{
                // Decode before queueing: Binder parcels cannot outlive the transaction.
                if(code==BridgeProtocol.HELLO){
                    requirePermissions();reply.writeNoException();reply.writeInt(android.os.Process.myUid());reply.writeString("Trusted own-content displays; preserved task sessions");reply.writeInt(android.os.Process.myPid());return true;
                }
                if(code==BridgeProtocol.STOP){onMain(()->{retire();return null;});reply.writeNoException();main.postDelayed(()->android.os.Process.killProcess(android.os.Process.myPid()),200);return true;}
                if(code==BridgeProtocol.CAMERA_SCAN_START){
                    onMain(()->{if(scan!=null&&scan.busy())throw new IllegalStateException("Camera scan is running or closing");camera().close();if(scan==null)scan=new CameraScan(camera().manager(),main);scan.start();return null;});reply.writeNoException();return true;
                }
                if(code==BridgeProtocol.CAMERA_SCAN_STATUS){
                    String report=onMain(()->scan==null?"FINISHED\nNo scan started":scan.snapshot());reply.writeNoException();reply.writeString(report);return true;
                }
                if(code==BridgeProtocol.CAMERA_SCAN_STOP){
                    onMain(()->{if(scan!=null)scan.stop("Cancelled by launcher / safety or lifecycle event");return null;});reply.writeNoException();return true;
                }
                if(code==BridgeProtocol.CAMERA_INFO){
                    String info=onMain(()->camera().inventory());reply.writeNoException();reply.writeString(info);return true;
                }
                if(code==BridgeProtocol.CAMERA_SIZE){
                    String id=request.readString();android.util.Size size=onMain(()->camera().size(id));
                    reply.writeNoException();reply.writeInt(size.getWidth());reply.writeInt(size.getHeight());return true;
                }
                if(code==BridgeProtocol.CAMERA_OPEN){
                    String id=request.readString();Surface surface=Surface.CREATOR.createFromParcel(request);
                    try{onMain(()->{if(scan!=null&&scan.busy())throw new IllegalStateException("Camera diagnostics is active or closing");camera().open(id,surface);return null;});}catch(Exception e){surface.release();throw e;}
                    reply.writeNoException();return true;
                }
                if(code==BridgeProtocol.CAMERA_CLOSE){
                    onMain(()->{if(camera!=null)camera.close();return null;});reply.writeNoException();return true;
                }
                if(code==BridgeProtocol.CAMERA_STATE){
                    String status=onMain(()->camera==null?"CLOSED":camera.heartbeat());reply.writeNoException();reply.writeString(status);return true;
                }
                if(code==BridgeProtocol.SECONDARY_STATE){
                    int id=request.readInt();String report=SecondaryDisplayProbe.snapshot(context,id);
                    reply.writeNoException();reply.writeString(report);return true;
                }
                if(code==BridgeProtocol.SECONDARY_HOME){
                    int display=request.readInt(),task=request.readInt();
                    String report=SecondaryHomeHandoff.request(context,owner,display,task);
                    reply.writeNoException();reply.writeString(report);return true;
                }
                int pane=request.readInt();if(pane<0||pane>1)throw new IllegalArgumentException("Invalid pane");
                switch(code){
                    case BridgeProtocol.CREATE:{
                        int w=request.readInt(),h=request.readInt(),dpi=request.readInt();validate(w,h,dpi);
                        Surface s=Surface.CREATOR.createFromParcel(request);
                        int id;
                        try{id=onMain(()->{try{close(pane);VirtualDisplay d=((DisplayManager)context.getSystemService(Context.DISPLAY_SERVICE)).createVirtualDisplay("DualPane-"+owner+"-"+pane,w,h,dpi,s,DISPLAY_FLAGS);if(d==null)throw new IllegalStateException("Display creation denied");displays[pane]=d;surfaces[pane]=s;return d.getDisplay().getDisplayId();}catch(Exception e){s.release();throw e;}});}
                        catch(Exception e){throw e;}
                        reply.writeNoException();reply.writeInt(id);return true;
                    }
                    case BridgeProtocol.RESIZE:{int w=request.readInt(),h=request.readInt(),dpi=request.readInt();validate(w,h,dpi);onMain(()->{display(pane).resize(w,h,dpi);return null;});break;}
                    case BridgeProtocol.LAUNCH:
                    case BridgeProtocol.RESTORE:{String flat=request.readString();ComponentName app=ComponentName.unflattenFromString(flat==null?"":flat);if(app==null)throw new IllegalArgumentException("Invalid component");onMain(()->{launch(pane,app,code==BridgeProtocol.RESTORE);return null;});break;}
                    case BridgeProtocol.STATE:{boolean shown=request.readInt()!=0;onMain(()->{if(displays[pane]!=null){try{Hidden.call(displays[pane],"setDisplayState",new Class<?>[]{boolean.class},shown);}catch(NoSuchMethodException absent){display(pane).setSurface(shown?surfaces[pane]:null);}}return null;});break;}
                    case BridgeProtocol.CLOSE:{onMain(()->{close(pane);return null;});break;}
                    case BridgeProtocol.CLOSE_WAIT:{
                        int oldId=onMain(()->{int id=displays[pane]==null?-1:displayId(pane);close(pane);return id;});
                        // Tasks were moved out, not finished. Wait only for the old display
                        // to disappear and for no task to remain attached to that display.
                        long deadline=SystemClock.elapsedRealtime()+3000;
                        while(oldId>=0&&!onMain(()->{
                            if(context.getSystemService(DisplayManager.class).getDisplay(oldId)!=null)return false;
                            for(ActivityManager.RunningTaskInfo task:tasks())if(taskDisplay(task)==oldId)return false;
                            return true;
                        })){
                            if(SystemClock.elapsedRealtime()>=deadline)throw new IllegalStateException("App window is still closing; try opening it again");
                            Thread.sleep(50);
                        }
                        break;
                    }
                    case BridgeProtocol.SURFACE:{Surface s=request.readInt()!=0?Surface.CREATOR.createFromParcel(request):null;onMain(()->{try{display(pane).setSurface(s);if(surfaces[pane]!=null)surfaces[pane].release();surfaces[pane]=s;return null;}catch(Exception e){if(s!=null)s.release();throw e;}});break;}
                    case BridgeProtocol.TOUCH:{MotionEvent event=MotionEvent.CREATOR.createFromParcel(request);try{onMain(()->{inject(pane,event);return null;});}finally{event.recycle();}break;}
                    case BridgeProtocol.KEY:{int key=request.readInt();if(key!=KeyEvent.KEYCODE_BACK)throw new SecurityException("Only pane Back is supported");onMain(()->{long now=SystemClock.uptimeMillis();inject(pane,new KeyEvent(now,now,KeyEvent.ACTION_DOWN,key,0));inject(pane,new KeyEvent(now,now,KeyEvent.ACTION_UP,key,0));return null;});break;}
                    case BridgeProtocol.STATUS:{String state=onMain(()->status(pane));reply.writeNoException();reply.writeString(state);return true;}
                    default:return false;
                }
                reply.writeNoException();return true;
            }catch(Exception e){reply.writeException(new IllegalStateException(Hidden.error(e)));return true;}
            finally{Binder.restoreCallingIdentity(identity);}
        }
        private void requirePermissions(){for(String p:new String[]{"android.permission.ADD_TRUSTED_DISPLAY","android.permission.INJECT_EVENTS","android.permission.INTERNAL_SYSTEM_WINDOW","android.permission.MANAGE_ACTIVITY_TASKS"})if(context.checkPermission(p,android.os.Process.myPid(),android.os.Process.myUid())!=PackageManager.PERMISSION_GRANTED)throw new SecurityException("Helper lacks "+p);}
        private void validate(int w,int h,int dpi){if(w<1||h<1||w>8192||h>8192||dpi<72||dpi>1000)throw new IllegalArgumentException("Invalid display dimensions");}
        private <T>T onMain(Callable<T> work)throws Exception{
            if(stopped)throw new IllegalStateException("Helper is stopping");
            FutureTask<T> task=new FutureTask<>(work);main.post(task);
            // No timeout that would recycle surfaces/events while the queued operation still uses them.
            try{return task.get();}catch(ExecutionException e){throw new IllegalStateException(Hidden.error(e));}
        }
        private VirtualDisplay display(int pane){if(displays[pane]==null)throw new IllegalStateException("Pane display is not ready");return displays[pane];}
        private int displayId(int pane){return display(pane).getDisplay().getDisplayId();}
        private java.util.List<ActivityManager.RunningTaskInfo> tasks(){return ((ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE)).getRunningTasks(100);}
        private int taskDisplay(ActivityManager.RunningTaskInfo task)throws Exception{return (Integer)Hidden.field(task,"displayId");}
        private void launch(int pane,ComponentName app,boolean restore)throws Exception{
            int id=displayId(pane);
            android.content.pm.ActivityInfo info=context.getPackageManager().getActivityInfo(app,0);
            if(!info.enabled||!info.exported||app.getPackageName().equals("com.syu.launcher.dualpane"))throw new SecurityException("App is not an external launchable activity");
            if(restoreOwnedTasks(app,id)||(restore&&restoreTask(app,id))){apps[pane]=app;rememberHosted(pane);return;}
            for(ActivityManager.RunningTaskInfo task:tasks()){
                boolean matches=(task.baseActivity!=null&&app.getPackageName().equals(task.baseActivity.getPackageName()))||(task.topActivity!=null&&app.getPackageName().equals(task.topActivity.getPackageName()));
                if(matches&&taskDisplay(task)!=id)throw new IllegalStateException("App is already running on another screen. Close it there first; DualPane will not move it.");
            }
            // cmd uses shell attribution correctly, unlike an unattached app_process Context.startActivity.
            java.lang.Process child=new ProcessBuilder("/system/bin/cmd","activity","start-activity","--user","current","--display",String.valueOf(id),"-n",app.flattenToString(),"-f","0x18000000").redirectErrorStream(true).start();
            if(!child.waitFor(8,TimeUnit.SECONDS)){child.destroyForcibly();throw new IOException("Activity launch timed out");}
            ByteArrayOutputStream output=new ByteArrayOutputStream();byte[] buffer=new byte[1024];int n;
            try(InputStream input=child.getInputStream()){while((n=input.read(buffer))!=-1&&output.size()<8192)output.write(buffer,0,n);}
            String result=output.toString("UTF-8");
            if(child.exitValue()!=0||result.contains("Error:")||result.contains("Exception"))throw new IOException(result);
            apps[pane]=app;
            rememberHosted(pane);
        }
        private Object taskManager()throws Exception{return Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null);}
        private void rememberHosted(int pane)throws Exception{
            if(custody==null)throw new IllegalStateException("Task recovery store unavailable");
            for(ActivityManager.RunningTaskInfo task:tasks())if(taskDisplay(task)==displayId(pane)&&(Integer)Hidden.field(task,"userId")==owner/100000)custody.remember(task);
        }
        private boolean restoreOwnedTasks(ComponentName app,int target)throws Exception{
            if(custody==null)throw new IllegalStateException("Task recovery store unavailable");
            boolean restored=false;
            for(TaskCustody.Entry entry:custody.entries()){
                if(entry.user!=owner/100000||!entry.base.getPackageName().equals(app.getPackageName()))continue;
                ActivityManager.RunningTaskInfo found=null;
                for(ActivityManager.RunningTaskInfo task:tasks())if(task.taskId==entry.id){found=task;break;}
                if(found==null||!entry.base.equals(found.baseActivity)||(Integer)Hidden.field(found,"userId")!=entry.user){custody.forget(entry.id);continue;}
                int source=taskDisplay(found);
                if(source==target){restored=true;continue;}
                if(source!=Display.DEFAULT_DISPLAY)throw new IllegalStateException("Previous app task is still moving out of its old display; tap to retry");
                moveIndependentTask(found,Display.DEFAULT_DISPLAY,target);
                restored=true;
            }
            return restored;
        }
        private void moveIndependentTask(ActivityManager.RunningTaskInfo selected,int source,int target)throws Exception{
            Object atm=taskManager();
            java.util.List<?> roots=(java.util.List<?>)Hidden.call(atm,"getAllRootTaskInfosOnDisplay",new Class<?>[]{int.class},source);
            for(Object root:roots){
                int rootId=(Integer)Hidden.field(root,"taskId");int[] children=(int[])Hidden.field(root,"childTaskIds");
                if(rootId!=selected.taskId)continue;
                if(children!=null)for(int child:children)if(child!=selected.taskId)throw new IllegalStateException("Cannot move a grouped app task safely");
                Hidden.call(atm,"moveRootTaskToDisplay",new Class<?>[]{int.class,int.class},rootId,target);
                for(ActivityManager.RunningTaskInfo task:tasks())if(task.taskId==selected.taskId&&taskDisplay(task)==target)return;
                throw new IllegalStateException("Android did not confirm task move; keeping original display");
            }
            throw new IllegalStateException("App is not an independent task; keeping original display");
        }
        private void parkTasks(int pane)throws Exception{
            int source=displayId(pane);
            for(ActivityManager.RunningTaskInfo task:tasks())if(taskDisplay(task)==source){
                if((Integer)Hidden.field(task,"userId")!=owner/100000)throw new SecurityException("Unexpected user on owned display");
                // Journal before moving. A dead UI cannot answer, but preserving the task
                // takes priority; earlier launch records remain in private storage.
                try{if(custody!=null)custody.remember(task);}catch(Exception e){android.util.Log.w("DualPane","Task journal unavailable during parking",e);}
                moveIndependentTask(task,source,Display.DEFAULT_DISPLAY);
            }
            for(ActivityManager.RunningTaskInfo task:tasks())if(taskDisplay(task)==source)throw new IllegalStateException("Owned display still has a task; not releasing it");
        }
        private boolean restoreTask(ComponentName app,int targetDisplay)throws Exception{
            ActivityManager.RunningTaskInfo selected=null;
            for(ActivityManager.RunningTaskInfo task:tasks()){
                String base=task.baseActivity==null?null:task.baseActivity.getPackageName();
                if(!TaskRestorePolicy.matches(app.getPackageName(),base,(Integer)Hidden.field(task,"userId"),owner/100000))continue;
                int source=taskDisplay(task);
                if(source==targetDisplay)return true;
                if(source==Display.DEFAULT_DISPLAY&&selected==null)selected=task;
            }
            if(selected==null)return false; // No standalone task: perform an ordinary launch.
            Object atm=Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null);
            java.util.List<?> roots=(java.util.List<?>)Hidden.call(atm,"getAllRootTaskInfosOnDisplay",new Class<?>[]{int.class},Display.DEFAULT_DISPLAY);
            for(Object root:roots){
                int rootId=(Integer)Hidden.field(root,"taskId");
                int source=(Integer)Hidden.field(root,"displayId");
                int[] children=(int[])Hidden.field(root,"childTaskIds");
                if(!TaskRestorePolicy.independentRoot(selected.taskId,rootId,source,children))continue;
                Hidden.call(atm,"moveRootTaskToDisplay",new Class<?>[]{int.class,int.class},rootId,targetDisplay);
                for(ActivityManager.RunningTaskInfo task:tasks())if(task.taskId==selected.taskId&&taskDisplay(task)==targetDisplay)return true;
                throw new IllegalStateException("Android did not confirm the app's return to the pane; tap to retry");
            }
            throw new IllegalStateException("Cannot restore this grouped or split-screen task safely. Make the app a normal full-screen window, then tap again.");
        }
        private String status(int pane)throws Exception{
            if(displays[pane]==null)return "CLOSED";int id=displayId(pane);
            for(ActivityManager.RunningTaskInfo task:tasks())if(taskDisplay(task)==id&&apps[pane]!=null&&task.baseActivity!=null&&apps[pane].getPackageName().equals(task.baseActivity.getPackageName())){if(custody!=null)custody.remember(task);return "LIVE|"+id+"|"+task.taskId;}
            return "WAIT|"+id;
        }
        private void inject(int pane,InputEvent event)throws Exception{
            Hidden.call(event,"setDisplayId",new Class<?>[]{int.class},displayId(pane));
            Class<?> type=Class.forName("android.hardware.input.InputManager");Object input=type.getMethod("getInstance").invoke(null);
            Object accepted=Hidden.call(input,"injectInputEvent",new Class<?>[]{InputEvent.class,int.class},event,0);
            if(Boolean.FALSE.equals(accepted))throw new IllegalStateException("Input injection rejected");
        }
        private void close(int pane)throws Exception{if(displays[pane]!=null){parkTasks(pane);displays[pane].release();displays[pane]=null;}if(surfaces[pane]!=null){surfaces[pane].release();surfaces[pane]=null;}apps[pane]=null;}
        private void retire(){
            if(stopped)return;
            if(scan!=null)scan.stop("Shell helper shutting down");if(camera!=null)camera.release();
            for(int i=0;i<2;i++)try{close(i);}catch(Exception e){android.util.Log.w("DualPane","Explicit parking failed; Android display-removal reparenting will preserve tasks",e);}
            stopped=true;
        }
        void shutdown(){main.post(()->{retire();android.os.Process.killProcess(android.os.Process.myPid());});}
    }
}
