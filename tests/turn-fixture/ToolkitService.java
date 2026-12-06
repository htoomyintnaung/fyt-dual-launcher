package app;
import android.app.Service;
import android.content.*;
import android.os.*;
import java.util.concurrent.CopyOnWriteArrayList;
/** Emulator-only MainServer stub. No production component accepts these test broadcasts. */
public final class ToolkitService extends Service {
    static int flags=65536;
    static final CopyOnWriteArrayList<IBinder> callbacks=new CopyOnWriteArrayList<>();
    static void emit(IBinder cb){Parcel p=Parcel.obtain();try{
        p.writeInterfaceToken("com.syu.ipc.IModuleCallback");p.writeInt(134);p.writeIntArray(new int[]{flags});p.writeFloatArray(null);p.writeStringArray(null);
        cb.transact(1,p,null,IBinder.FLAG_ONEWAY);
    }catch(Exception ignored){callbacks.remove(cb);}finally{p.recycle();}}
    public static final class Input extends BroadcastReceiver {
        @Override public void onReceive(Context c,Intent i){flags=i.getIntExtra("flags",65536);android.util.Log.i("TurnProbe","flags="+flags);for(IBinder cb:callbacks)emit(cb);}
    }
    private final Binder module=new Binder(){
        @Override protected boolean onTransact(int code,Parcel p,Parcel reply,int options)throws RemoteException{
            p.enforceInterface("com.syu.ipc.IRemoteModule");
            if(code==3||code==4){IBinder cb=p.readStrongBinder();int update=p.readInt();if(update!=134)throw new SecurityException("Unexpected subscription");
                if(code==3){int initial=p.readInt();callbacks.addIfAbsent(cb);if(initial!=0)emit(cb);}else callbacks.remove(cb);return true;}
            throw new SecurityException("Fixture is read-only; unexpected transaction "+code);
        }
    };
    private final Binder toolkit=new Binder(){
        @Override protected boolean onTransact(int code,Parcel p,Parcel reply,int options)throws RemoteException{
            if(code!=1)return false;p.enforceInterface("com.syu.ipc.IRemoteToolkit");if(p.readInt()!=0)throw new SecurityException("Only Main module is implemented");
            reply.writeNoException();reply.writeStrongBinder(module);return true;
        }
    };
    @Override public IBinder onBind(Intent intent){return toolkit;}
}
