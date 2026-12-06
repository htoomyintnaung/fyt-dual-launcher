package com.syu.launcher.dualpane;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;

/** Shell-only rendezvous. The launch nonce expires and is consumed once. */
public final class BridgeProvider extends ContentProvider {
    interface Listener {void attached(IBinder service);}
    private static String nonce;
    private static long deadline;
    private static Listener listener;
    private static final Binder lifetime=new Binder();
    private TaskCustody custody;
    static synchronized void expect(String value,Listener l){nonce=value;listener=l;deadline=SystemClock.elapsedRealtime()+90000;}
    static synchronized void cancel(){nonce=null;listener=null;deadline=0;}
    @Override public boolean onCreate(){custody=new TaskCustody(getContext());return true;}
    @Override public Bundle call(String method,String arg,Bundle extras){
        int caller=Binder.getCallingUid();
        if(caller!=2000&&caller!=0)throw new SecurityException("Only authorized Android shell may attach");
        final IBinder service;final Listener callback;
        synchronized(BridgeProvider.class){
            if(!"attach".equals(method)||nonce==null||!nonce.equals(arg)||SystemClock.elapsedRealtime()>deadline||extras==null)
                throw new SecurityException("No matching active shell launch");
            service=extras.getBinder("service");if(service==null)throw new IllegalArgumentException("Missing helper");
            callback=listener;cancel();
        }
        new Handler(Looper.getMainLooper()).post(()->callback.attached(service));
        Bundle answer=new Bundle();answer.putBinder("lifetime",lifetime);answer.putBinder("custody",custody);return answer;
    }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String sort){throw new UnsupportedOperationException();}
    @Override public String getType(Uri u){return null;}
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
