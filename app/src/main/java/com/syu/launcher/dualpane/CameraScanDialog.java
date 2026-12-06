package com.syu.launcher.dualpane;

import android.app.AlertDialog;
import android.content.*;
import android.os.*;
import android.widget.*;
import java.util.concurrent.*;

/** UI polling is a safety lease; loss of the UI stops the shell scan. */
final class CameraScanDialog {
    private final MainActivity host;
    private final IBinder remote;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AlertDialog dialog;
    private final TextView output;
    private final Runnable dismissed;
    private boolean closed,active=true;
    private String report="Starting camera diagnostics…";
    CameraScanDialog(MainActivity host,IBinder remote,Runnable dismissed){
        this.host=host;this.remote=remote;this.dismissed=dismissed;
        output=host.text(report,13,0xffdddddd);output.setTextIsSelectable(true);output.setPadding(host.dp(20),host.dp(10),host.dp(20),host.dp(10));
        ScrollView scroll=new ScrollView(host);scroll.addView(output);
        dialog=new AlertDialog.Builder(host).setTitle("Camera diagnostics · run only while parked").setView(scroll)
            .setPositiveButton("Stop",null).setNegativeButton("Close",null).setNeutralButton("Copy report",null).create();
        dialog.setOnDismissListener(d->dispose());
    }
    void show(){
        dialog.show();dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK));dialog.getWindow().setLayout(host.dp(900),host.dp(390));
        dialog.getButton(-1).setOnClickListener(v->cancel("Stopped by user"));
        dialog.getButton(-2).setOnClickListener(v->dialog.dismiss());
        dialog.getButton(-3).setOnClickListener(v->{host.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Camera diagnostics",report));Toast.makeText(host,"Report copied",Toast.LENGTH_SHORT).show();});
        worker.execute(()->{try{BridgeProtocol.run(remote,BridgeProtocol.CAMERA_SCAN_START,null);ui.post(poll);}catch(Exception e){ui.post(()->failed(e));}});
    }
    boolean active(){return active&&!closed;}
    private final Runnable poll=new Runnable(){public void run(){
        if(closed)return;
        worker.execute(()->{
            try{Parcel p=BridgeProtocol.call(remote,BridgeProtocol.CAMERA_SCAN_STATUS,null);String text=p.readString();p.recycle();
                ui.post(()->{if(closed)return;report=text;output.setText(report);active=text!=null&&text.startsWith("RUNNING");dialog.getButton(-1).setEnabled(active);if(active)ui.postDelayed(this,700);});
            }catch(Exception e){ui.post(()->failed(e));}
        });
    }};
    void cancel(String why){
        if(closed||!active)return;active=false;ui.removeCallbacks(poll);output.setText(report+"\n"+why);
        worker.execute(()->{try{BridgeProtocol.run(remote,BridgeProtocol.CAMERA_SCAN_STOP,null);ui.post(poll);}catch(Exception e){ui.post(()->failed(e));}});
    }
    private void failed(Exception e){if(closed)return;active=false;report+="\nBridge error: "+Hidden.error(e)+"\nIf connected, the helper stops when its heartbeat expires.";output.setText(report);dialog.getButton(-1).setEnabled(false);}
    void dismiss(){dialog.dismiss();}
    private void dispose(){
        if(closed)return;closed=true;active=false;ui.removeCallbacksAndMessages(null);
        worker.execute(()->{try{BridgeProtocol.run(remote,BridgeProtocol.CAMERA_SCAN_STOP,null);}catch(Exception ignored){}});worker.shutdown();dismissed.run();
    }
}
