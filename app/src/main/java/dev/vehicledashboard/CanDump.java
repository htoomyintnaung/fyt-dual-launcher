package dev.vehicledashboard;
import android.content.*;import android.os.*;
import java.io.*;import java.util.*;import java.util.concurrent.*;

/** Passive module-7 subscription, including firmware's adapter forwarding hooks. */
final class CanDump {
    final Context context;final CanLog log;final ExecutorService worker=Executors.newSingleThreadExecutor();
    volatile boolean active=true;boolean bound;volatile String state="Connecting to CAN module…";
    volatile String saveStatus="Auto-save after stop: "+CaptureStorage.PATH;
    private IBinder remote;private final List<Integer> subscribed=new ArrayList<>();
    static final String MODULE="com.syu.ipc.IRemoteModule",CALLBACK="com.syu.ipc.IModuleCallback";
    final Binder callback=new Binder(){protected boolean onTransact(int tx,Parcel p,Parcel reply,int flags)throws RemoteException{
        if(tx==INTERFACE_TRANSACTION){if(reply!=null)reply.writeString(CALLBACK);return true;}
        if(tx!=1)return super.onTransact(tx,p,reply,flags);
        p.enforceInterface(CALLBACK);int code=p.readInt();int[] ints=p.createIntArray();float[] floats=p.createFloatArray();String[] strings=p.createStringArray();
        if(active)log.record(code,ints,floats,strings);return true;
    }};
    CanDump(Context c,File file)throws IOException{context=c.getApplicationContext();log=new CanLog(file,CanLog.LIMIT,()->{saveStatus="Saving to shared storage…";try{saveStatus="Saved: "+CaptureStorage.save(context,file);}catch(Exception e){saveStatus="Shared save failed: "+e.getMessage()+". Private original retained; retry Export log.";}});}
    void start(){try{bound=context.bindService(new Intent("com.syu.ms.toolkit").setComponent(new ComponentName("com.syu.ms","app.ToolkitService")),connection,Context.BIND_AUTO_CREATE);
        if(!bound)stop("MainServer unavailable");}catch(Exception e){stop("Bind failed: "+e.getClass().getSimpleName());}}
    final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName n,IBinder toolkit){if(!active)return;worker.execute(()->{try{
            Parcel in=Parcel.obtain(),out=Parcel.obtain();try{in.writeInterfaceToken("com.syu.ipc.IRemoteToolkit");in.writeInt(7);if(!toolkit.transact(1,in,out,0))throw new RemoteException("Module lookup rejected");out.readException();remote=out.readStrongBinder();}finally{in.recycle();out.recycle();}
            if(remote==null)throw new RemoteException("No CAN module");
            // Enable packet forwarding FIRST. notifyCurrent=1 is required for these
            // two server-side flags. Other codes use 0 to avoid initial cache floods.
            for(int code:new int[]{1019,1024,1000}){if(!active)return;subscribed.add(code);subscribe(code,true,1);}
            for(int code=0;code<1200;code++){if(!active)return;if(code==1019||code==1024||code==1000)continue;subscribed.add(code);subscribe(code,true,0);if(code%32==0)Thread.sleep(2);}
            if(active){state="Recording all 1,200 CAN callback codes";log.event("subscriptions_ready",state);}
        }catch(Exception e){new Handler(Looper.getMainLooper()).post(()->stop("CAN capture failed: "+e.toString()));}});}
        public void onServiceDisconnected(ComponentName n){stop("MainServer disconnected; recording stopped");}
        public void onBindingDied(ComponentName n){stop("MainServer binding died; recording stopped");}
        public void onNullBinding(ComponentName n){stop("MainServer returned no interface");}
    };
    private void subscribe(int code,boolean add,int current)throws RemoteException{Parcel p=Parcel.obtain();try{p.writeInterfaceToken(MODULE);p.writeStrongBinder(callback);p.writeInt(code);if(add)p.writeInt(current);if(!remote.transact(add?3:4,p,null,IBinder.FLAG_ONEWAY))throw new RemoteException("Subscription rejected: "+code);}finally{p.recycle();}}
    void stop(String reason){if(!active)return;active=false;state=reason;log.stop(reason);
        worker.execute(()->{if(remote!=null)for(int code:subscribed)try{subscribe(code,false,0);}catch(Exception ignored){}subscribed.clear();remote=null;});worker.shutdown();
        if(bound){context.unbindService(connection);bound=false;}
    }
    String status(){return state+"\n"+log.received.get()+" callbacks · "+log.payloads.get()+" adapter payload callbacks\n"+(log.bytes/1024)+" KiB · dropped records: "+log.dropped.get()+"\n"+(!log.error.isEmpty()?log.error:log.done?"Private copy saved":log.closing?"Finishing file…":"Keep MyPorsche visible")+"\n"+saveStatus;}
}
