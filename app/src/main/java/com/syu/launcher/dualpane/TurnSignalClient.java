package com.syu.launcher.dualpane;

import android.content.*;
import android.os.*;
import java.util.concurrent.*;

/** Only subscribes to module 0 / code 134. Never sends commands to MainServer or CAN. */
final class TurnSignalClient {
    interface Listener {void state(String text);void flags(int value);void lost();}
    private static final String MODULE="com.syu.ipc.IRemoteModule",CALLBACK="com.syu.ipc.IModuleCallback";
    private final Context context;private final Listener listener;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile boolean closed;private boolean bound;private volatile IBinder remote;private volatile int generation;
    private final Binder callback=new Binder(){
        @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
            if(code==INTERFACE_TRANSACTION){if(reply!=null)reply.writeString(CALLBACK);return true;}
            if(code!=1)return super.onTransact(code,data,reply,flags);
            data.enforceInterface(CALLBACK);int update=data.readInt();int[] values=data.createIntArray();data.createFloatArray();data.createStringArray();
            int gen=generation;
            if(update==134&&values!=null&&values.length>0){int value=values[0];ui.post(()->{if(!closed&&gen==generation&&remote!=null)listener.flags(value);});}
            return true;
        }
    };
    TurnSignalClient(Context context,Listener listener){this.context=context;this.listener=listener;}
    void start(){
        listener.state("Connecting to vehicle signals…");
        try{bound=context.bindService(new Intent("com.syu.ms.toolkit").setComponent(new ComponentName("com.syu.ms","app.ToolkitService")),connection,Context.BIND_AUTO_CREATE);
            if(!bound)listener.state("MainServer unavailable · automation inactive");
        }catch(SecurityException e){listener.state("MainServer access denied · automation inactive");}
    }
    private final ServiceConnection connection=new ServiceConnection(){
        @Override public void onServiceConnected(ComponentName name,IBinder toolkit){
            if(closed)return;
            final int gen=++generation;
            worker.execute(()->{try{
                Parcel in=Parcel.obtain(),out=Parcel.obtain();IBinder module;
                try{in.writeInterfaceToken("com.syu.ipc.IRemoteToolkit");in.writeInt(0);
                    if(!toolkit.transact(1,in,out,0))throw new RemoteException("Toolkit unavailable");out.readException();module=out.readStrongBinder();
                }finally{in.recycle();out.recycle();}
                if(module==null)throw new RemoteException("Main module unavailable");
                if(closed||gen!=generation)return;remote=module;
                subscribe(module,3);
                ui.post(()->{if(!closed&&gen==generation)listener.state("Connected · listening to Main / 134");});
            }catch(Exception e){ui.post(()->{if(!closed&&gen==generation){remote=null;listener.lost();listener.state("Signal connection failed · automation inactive");}});}});
        }
        @Override public void onServiceDisconnected(ComponentName name){generation++;remote=null;if(!closed){listener.lost();listener.state("Signal service disconnected · automation inactive");}}
        @Override public void onBindingDied(ComponentName name){onServiceDisconnected(name);}
        @Override public void onNullBinding(ComponentName name){onServiceDisconnected(name);}
    };
    private void subscribe(IBinder binder,int transaction)throws RemoteException{
        Parcel p=Parcel.obtain();try{p.writeInterfaceToken(MODULE);p.writeStrongBinder(callback);p.writeInt(134);if(transaction==3)p.writeInt(1);
            if(!binder.transact(transaction,p,null,IBinder.FLAG_ONEWAY))throw new RemoteException("Subscription rejected");
        }finally{p.recycle();}
    }
    void close(){
        closed=true;generation++;IBinder old=remote;remote=null;
        worker.execute(()->{if(old!=null)try{subscribe(old,4);}catch(Exception ignored){}});
        if(bound){context.unbindService(connection);bound=false;}worker.shutdown();
    }
}
