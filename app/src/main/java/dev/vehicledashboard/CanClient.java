package dev.vehicledashboard;

import android.content.*;
import android.os.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Wire format verified against firmware's com.syu.ipc interfaces. No reflection or hidden APIs. */
final class CanClient {
    interface Listener {void state(String message,boolean connected);void value(int code,int value);void error(String message);}
    private static final String MODULE="com.syu.ipc.IRemoteModule", CALLBACK="com.syu.ipc.IModuleCallback";
    private final Context context; private final Listener listener;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile boolean closed; private boolean bound; private volatile IBinder module,mainModule;
    private volatile Integer profile; private volatile int generation;
    private final int[] codes;
    private boolean includeMain=true;
    private final Binder callback=new Binder(){
        @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException {
            if(code==INTERFACE_TRANSACTION){if(reply!=null)reply.writeString(CALLBACK);return true;}
            if(code!=1)return super.onTransact(code,data,reply,flags);
            data.enforceInterface(CALLBACK);int update=data.readInt();int[] values=data.createIntArray();data.createFloatArray();data.createStringArray();
            if(update==1019){Integer bits=Model.turnBits(values);int gen=generation;if(bits!=null)ui.post(()->{if(!closed&&gen==generation&&module!=null&&Model.supportsProfile(profile))listener.value(Model.TURN_BITS,bits);});return true;}
            if(values!=null && values.length>0){int v=values[0];if(update==1000)profile=v;int gen=generation;
                ui.post(()->{if(!closed && gen==generation && module!=null)listener.value(update,v);});}
            return true;
        }
    };
    private final Binder mainCallback=new Binder(){
        @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
            if(code==INTERFACE_TRANSACTION){if(reply!=null)reply.writeString(CALLBACK);return true;}
            if(code!=1)return super.onTransact(code,data,reply,flags);
            data.enforceInterface(CALLBACK);int update=data.readInt();int[] ints=data.createIntArray();data.createFloatArray();data.createStringArray();
            if((update==101||update==40)&&ints!=null&&ints.length>0){int value=ints[0],key=update==101?Model.SPEED:Model.AMBIENT_TEMP,gen=generation;ui.post(()->{if(!closed&&gen==generation&&mainModule!=null)listener.value(key,value);});}return true;
        }
    };
    CanClient(Context c,Listener l){context=c;listener=l;codes=new int[1+13+20+6+1+4+1+Model.CLIMATE_CODES.length];codes[0]=1000;int i=1;
        for(Model.Setting s:Model.SETTINGS)codes[i++]=s.feedback;
        for(int n=131;n<=150;n++)codes[i++]=n;
        for(int n=0;n<=5;n++)codes[i++]=n;
        codes[i++]=111;
        for(int n=152;n<=155;n++)codes[i++]=n; // Current journey, read-only.
        codes[i++]=1019;for(int n:Model.CLIMATE_CODES)codes[i++]=n;
    }
    /** Narrow read-only subscription for the shared status-bar battery feed. */
    CanClient(Context c,Listener l,int[] requestedCodes){context=c;listener=l;codes=requestedCodes.clone();includeMain=false;}
    void start(){
        listener.state("Connecting to MainServer…",false);
        try{Intent intent=new Intent("com.syu.ms.toolkit").setComponent(new ComponentName("com.syu.ms","app.ToolkitService"));
            bound=context.bindService(intent,connection,Context.BIND_AUTO_CREATE);
            if(!bound)listener.state("MainServer unavailable · open Preview to explore",false);
        }catch(SecurityException e){listener.state("MainServer denied access · original app unchanged",false);}
    }
    private final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName name,IBinder toolkit){if(closed)return;int gen=++generation;
            worker.execute(()->{try{Parcel in=Parcel.obtain(),out=Parcel.obtain();IBinder remote;
                try{in.writeInterfaceToken("com.syu.ipc.IRemoteToolkit");in.writeInt(7);
                    if(!toolkit.transact(1,in,out,0))throw new RemoteException("Toolkit protocol unavailable");out.readException();remote=out.readStrongBinder();
                }finally{in.recycle();out.recycle();}
                if(remote==null)throw new RemoteException("CAN module unavailable");if(closed||gen!=generation)return;module=remote;
                ui.post(()->{if(!closed&&gen==generation)listener.state("Connected · waiting for vehicle data",true);});
                for(int code:codes){if(closed||gen!=generation)return;subscribe(remote,3,code);}
                if(!includeMain)return;
                // Main module GPS feed is optional; unavailable speed must not disable CAN.
                Parcel speedIn=Parcel.obtain(),speedOut=Parcel.obtain();
                try{speedIn.writeInterfaceToken("com.syu.ipc.IRemoteToolkit");speedIn.writeInt(0);
                    if(toolkit.transact(1,speedIn,speedOut,0)){speedOut.readException();IBinder speedRemote=speedOut.readStrongBinder();
                        if(!closed&&gen==generation&&speedRemote!=null){mainModule=speedRemote;subscribe(speedRemote,3,101,mainCallback);subscribe(speedRemote,3,40,mainCallback);}}
                }catch(Exception unavailable){mainModule=null;}finally{speedIn.recycle();speedOut.recycle();}
            }catch(Exception e){ui.post(()->{if(!closed&&gen==generation){module=null;listener.state("Connection failed: "+e.getClass().getSimpleName(),false);}});}});
        }
        public void onServiceDisconnected(ComponentName name){generation++;module=null;mainModule=null;profile=null;if(!closed)listener.state("Disconnected · values cleared",false);}
        public void onBindingDied(ComponentName name){onServiceDisconnected(name);}
        public void onNullBinding(ComponentName name){if(!closed)listener.state("MainServer returned no interface",false);}
    };
    private void subscribe(IBinder remote,int transaction,int code)throws RemoteException{
        subscribe(remote,transaction,code,callback);
    }
    private void subscribe(IBinder remote,int transaction,int code,IBinder cb)throws RemoteException{
        Parcel p=Parcel.obtain();try{p.writeInterfaceToken(MODULE);p.writeStrongBinder(cb);p.writeInt(code);if(transaction==3)p.writeInt(cb==callback&&Model.isClimateCode(code)?0:1);
            if(!remote.transact(transaction,p,null,IBinder.FLAG_ONEWAY))throw new RemoteException("Subscription rejected");}finally{p.recycle();}
    }
    void send(Model.Setting s,int value){worker.execute(()->{try{
        IBinder remote=module;if(closed||remote==null||!Model.supportsProfile(profile)||!s.valid(value))throw new IllegalStateException("Vehicle not ready");
        Parcel p=Parcel.obtain();try{p.writeInterfaceToken(MODULE);p.writeInt(0);p.writeIntArray(new int[]{s.id,value});p.writeFloatArray(null);p.writeStringArray(null);
            if(!remote.transact(1,p,null,IBinder.FLAG_ONEWAY))throw new RemoteException("Command rejected");}finally{p.recycle();}
    }catch(Exception e){ui.post(()->{if(!closed)listener.error("Could not send change: "+e.getClass().getSimpleName());});}});}
    void close(){closed=true;generation++;IBinder old=module,oldMain=mainModule;module=null;mainModule=null;profile=null;
        worker.execute(()->{if(old!=null)for(int code:codes)try{subscribe(old,4,code);}catch(Exception ignored){} if(oldMain!=null)try{subscribe(oldMain,4,101,mainCallback);subscribe(oldMain,4,40,mainCallback);}catch(Exception ignored){} });
        if(bound){context.unbindService(connection);bound=false;}worker.shutdown();}
}
