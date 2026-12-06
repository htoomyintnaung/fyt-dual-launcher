package com.syu.launcher.dualpane;

import android.content.*;
import android.os.*;
import java.security.*;
import java.security.spec.*;
import java.util.*;

/** Authorization/bootstrap controller; cancellation closes the ADB transport. */
final class ShellAccess {
    private static final java.util.concurrent.ExecutorService retirement=java.util.concurrent.Executors.newSingleThreadExecutor(r->new Thread(r,"DualPane-retire"));
    interface Listener {void status(String message);void ready(IBinder service);void disconnected();}
    private final Context context;private final Listener listener;
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile AdbWire connection;
    private volatile int generation;
    private IBinder service;
    private boolean connecting;
    ShellAccess(Context c,Listener l){context=c;listener=l;}
    boolean ready(){return service!=null&&service.isBinderAlive();}
    boolean connecting(){return connecting;}
    IBinder binder(){return service;}
    void start(int port){
        stop();final int serial=generation;connecting=true;
        final java.util.concurrent.Future<?> retired=retirement.submit(()->{});
        String token=UUID.randomUUID().toString();
        BridgeProvider.expect(token,binder->{
            if(serial!=generation){return;}
            try{binder.linkToDeath(()->main.post(()->failed(serial,"Shell helper stopped")),0);}
            catch(RemoteException e){failed(serial,"Shell helper exited before connection");return;}
            service=binder;connecting=false;listener.status("Authorized shell helper connected");listener.ready(binder);
        });
        listener.status("Connecting to local ADB port "+port+"…");
        AdbWire adb=new AdbWire();connection=adb;
        main.postDelayed(()->{if(serial==generation&&connecting)failed(serial,"Timed out. Enable local TCP ADB and approve its authorization prompt.");},85000);
        new Thread(()->{
            try{
                // Previous activity's helper must acknowledge task parking before a new
                // helper attempts to reclaim those same tasks. Never block the UI thread.
                retired.get();if(serial!=generation)return;
                adb.connect(port,key(),s->post(serial,s));
                post(serial,"ADB authorized · starting display helper…");
                // APK is package-manager installed and readable to shell, not copied to writable shared storage.
                String command="CLASSPATH="+quote(context.getApplicationInfo().sourceDir)+" /system/bin/app_process /system/bin com.syu.launcher.dualpane.ShellMain "+context.getApplicationInfo().uid+" "+token;
                adb.shell(command,s->{String clean=s.trim();if(!clean.isEmpty())post(serial,clean.length()>1200?clean.substring(0,1200):clean);});
                main.post(()->failed(serial,"ADB helper exited. Reconnect shell access."));
            }catch(Exception e){main.post(()->failed(serial,"Shell access: "+Hidden.error(e)));}
            finally{adb.close();}
        },"DualPane-ADB").start();
    }
    private void post(int serial,String text){main.post(()->{if(serial==generation)listener.status(text);});}
    private void failed(int serial,String message){if(serial!=generation)return;stop();listener.status(message);listener.disconnected();}
    void stop(){
        generation++;connecting=false;BridgeProvider.cancel();
        IBinder old=service;service=null;
        AdbWire oldConnection=connection;connection=null;
        if(old!=null||oldConnection!=null)retirement.submit(()->{
            try{if(old!=null)BridgeProtocol.run(old,BridgeProtocol.STOP,null);}
            catch(Exception e){android.util.Log.w("DualPane","Helper retirement: "+Hidden.error(e));}
            finally{if(oldConnection!=null)oldConnection.close();}
        });
    }
    private synchronized KeyPair key()throws Exception{
        SharedPreferences p=context.getSharedPreferences("private_adb_identity",Context.MODE_PRIVATE);
        KeyFactory factory=KeyFactory.getInstance("RSA");
        if(p.contains("private"))return new KeyPair(factory.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(p.getString("public","")))),factory.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(p.getString("private","")))));
        KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA");generator.initialize(2048);KeyPair pair=generator.generateKeyPair();
        if(!p.edit().putString("private",Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded())).putString("public",Base64.getEncoder().encodeToString(pair.getPublic().getEncoded())).commit())throw new IllegalStateException("Cannot save private ADB identity");
        return pair;
    }
    static String quote(String text){return "'"+text.replace("'","'\\''")+"'";}
}
