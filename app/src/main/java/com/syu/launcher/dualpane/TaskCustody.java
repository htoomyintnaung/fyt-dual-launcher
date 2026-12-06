package com.syu.launcher.dualpane;

import android.content.*;
import android.os.*;
import android.provider.Settings;
import java.util.*;

/** Private, boot-scoped record of tasks actually hosted by our authorized helper. */
final class TaskCustody extends Binder {
    private static final String TOKEN="com.syu.launcher.dualpane.TaskCustody.v1";
    private static final int LIST=1,REMEMBER=2,FORGET=3;
    private final SharedPreferences prefs;
    TaskCustody(Context context){
        prefs=context.getSharedPreferences("hosted_tasks",Context.MODE_PRIVATE);
        int boot=Settings.Global.getInt(context.getContentResolver(),Settings.Global.BOOT_COUNT,-1);
        if(boot<0||prefs.getInt("boot",-2)!=boot)prefs.edit().clear().putInt("boot",boot).commit();
    }
    @Override protected synchronized boolean onTransact(int code,Parcel in,Parcel out,int flags)throws RemoteException{
        if(Binder.getCallingUid()!=2000&&Binder.getCallingUid()!=0)throw new SecurityException("Shell-only task custody");
        in.enforceInterface(TOKEN);
        if(code==LIST){
            ArrayList<String> entries=new ArrayList<>();
            for(Map.Entry<String,?> entry:prefs.getAll().entrySet())if(entry.getKey().startsWith("task:")&&entry.getValue() instanceof String)entries.add((String)entry.getValue());
            out.writeNoException();out.writeStringList(entries);return true;
        }
        if(code==REMEMBER){
            int id=in.readInt(),user=in.readInt();String component=in.readString();
            if(id<0||user<0||component==null||ComponentName.unflattenFromString(component)==null)throw new IllegalArgumentException("Invalid task");
            String value=id+"|"+user+"|"+component;
            if(value.equals(prefs.getString("task:"+id,null))){out.writeNoException();return true;}
            SharedPreferences.Editor edit=prefs.edit();
            // Task IDs increase within a boot; retain a small bounded recovery history.
            ArrayList<Integer> ids=new ArrayList<>();
            for(String key:prefs.getAll().keySet())if(key.startsWith("task:"))ids.add(Integer.parseInt(key.substring(5)));
            Collections.sort(ids);while(ids.size()>=32)edit.remove("task:"+ids.remove(0));
            if(!edit.putString("task:"+id,value).commit())throw new IllegalStateException("Cannot save task custody");
            out.writeNoException();return true;
        }
        if(code==FORGET){if(!prefs.edit().remove("task:"+in.readInt()).commit())throw new IllegalStateException("Cannot clear task custody");out.writeNoException();return true;}
        return false;
    }
    static final class Entry {
        final int id,user;final ComponentName base;
        Entry(String value){String[] fields=value.split("\\|",3);id=Integer.parseInt(fields[0]);user=Integer.parseInt(fields[1]);base=ComponentName.unflattenFromString(fields[2]);if(base==null)throw new IllegalArgumentException("Invalid custody entry");}
    }
    static final class Remote {
        final IBinder binder;
        Remote(IBinder binder){if(binder==null)throw new IllegalArgumentException("Missing custody store");this.binder=binder;}
        private Parcel call(int op,BridgeProtocol.Writer writer)throws Exception{
            Parcel in=Parcel.obtain(),out=Parcel.obtain();
            try{in.writeInterfaceToken(TOKEN);if(writer!=null)writer.write(in);if(!binder.transact(op,in,out,0))throw new IllegalStateException("Unknown custody operation");out.readException();return out;}
            catch(Exception e){out.recycle();throw e;}finally{in.recycle();}
        }
        java.util.List<Entry> entries()throws Exception{Parcel out=call(LIST,null);try{ArrayList<Entry> result=new ArrayList<>();for(String value:out.createStringArrayList())result.add(new Entry(value));return result;}finally{out.recycle();}}
        void remember(android.app.ActivityManager.RunningTaskInfo task)throws Exception{
            if(task.baseActivity==null)return;
            final int user=(Integer)Hidden.field(task,"userId");
            Parcel out=call(REMEMBER,p->{p.writeInt(task.taskId);p.writeInt(user);p.writeString(task.baseActivity.flattenToString());});out.recycle();
        }
        void forget(int id)throws Exception{Parcel out=call(FORGET,p->p.writeInt(id));out.recycle();}
    }
}
