package com.syu.launcher.dualpane;

import android.content.ComponentName;
import android.os.*;
import android.view.*;
import java.util.concurrent.atomic.AtomicInteger;

/** All remote calls run off the UI thread; only two owned displays are managed. */
final class VirtualDisplayBackend implements Backend {
    private final MainActivity host;private final IBinder service;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final HandlerThread thread=new HandlerThread("DualPane-displays");
    private final Handler worker;
    private final ComponentName[] wanted=new ComponentName[2]; // UI thread
    private final int[] versions={0,0}; // UI callback generation
    private final boolean[] restoreRequested={false,false}; // explicit pane tap only
    private final Slot[] slots={new Slot(),new Slot()}; // worker only
    private final AtomicInteger moves=new AtomicInteger();
    private final WorkGate captures=new WorkGate(); // main thread only
    private final boolean[] checkPending={false,false}; // main thread only
    private boolean visible=true;
    private volatile boolean released;
    private final Runnable refreshJob=this::capture;
    private final Runnable poll=new Runnable(){public void run(){if(released)return;if(visible)for(int p=0;p<2;p++)if(wanted[p]!=null)check(p,versions[p]);main.postDelayed(this,1500);}};
    private static final class Slot {int id=-1,w,h,dpi,surfaceGeneration=-1;ComponentName app;Surface surface;boolean shown;int generation=-1;}

    VirtualDisplayBackend(MainActivity a,IBinder remote){
        host=a;service=remote;thread.start();worker=new Handler(thread.getLooper());
        worker.post(()->{try{Parcel p=BridgeProtocol.call(service,BridgeProtocol.HELLO,null);int uid=p.readInt();String description=p.readString();p.recycle();main.post(()->{if(!released)host.log("Helper UID "+uid+": "+description);});}catch(Exception e){fatal(e);}});
        main.postDelayed(poll,1500);
    }
    @Override public void launch(int pane,ComponentName app){request(pane,app,false);}
    @Override public void restore(int pane,ComponentName app){request(pane,app,true);}
    private void request(int pane,ComponentName app,boolean restore){wanted[pane]=app;restoreRequested[pane]=restore;versions[pane]++;host.panes[pane].message((restore?"Restoring ":"Opening ")+host.panes[pane].appLabel+"…",false);refresh();}
    @Override public void closePane(int pane){wanted[pane]=null;restoreRequested[pane]=false;versions[pane]++;host.panes[pane].message("Ready to open",false);worker.post(()->{try{close(pane);}catch(Exception e){fatal(e);}});}
    @Override public void releaseApp(String packageName,Runnable complete,java.util.function.Consumer<String> failed){
        if(released){failed.accept("Window helper is disconnected");return;}
        boolean[] matches=new boolean[2];
        for(int p=0;p<2;p++){
            ComponentName selected=host.panes[p].component;
            matches[p]=(wanted[p]!=null&&packageName.equals(wanted[p].getPackageName()))||(selected!=null&&packageName.equals(selected.getPackageName()));
            if(matches[p]){wanted[p]=null;restoreRequested[p]=false;versions[p]++;host.panes[p].message("Releasing to normal app…",false);}
        }
        // Queue after any in-flight launch/resize. Null wanted state prevents new captures
        // from re-creating a display after this acknowledgement.
        worker.post(()->{
            if(released){main.post(()->failed.accept("Window helper disconnected during release"));return;}
            try{
                for(int p=0;p<2;p++)if(matches[p]){
                    final int pane=p;
                    BridgeProtocol.run(service,BridgeProtocol.CLOSE_WAIT,out->out.writeInt(pane));
                    slots[p]=new Slot();
                }
                main.post(()->{if(released)failed.accept("Window helper disconnected during release");else complete.run();});
            }catch(Exception e){main.post(()->failed.accept(Hidden.error(e)));}
        });
    }
    private void close(int pane)throws Exception{if(slots[pane].id!=-1)BridgeProtocol.run(service,BridgeProtocol.CLOSE,p->p.writeInt(pane));slots[pane]=new Slot();}
    @Override public void parkForUpdate(Runnable complete,java.util.function.Consumer<String> failed){
        if(released){failed.accept("Window backend already disconnected. Return to the launcher and retry.");return;}
        // Stop producers before queueing the barrier, then wait behind all queued moves.
        released=true;main.removeCallbacksAndMessages(null);
        for(int i=0;i<2;i++){wanted[i]=null;versions[i]++;}
        worker.post(()->{
            try{for(int i=0;i<2;i++){final int pane=i;BridgeProtocol.run(service,BridgeProtocol.CLOSE_WAIT,p->p.writeInt(pane));slots[i]=new Slot();}
                main.post(complete);
            }catch(Exception e){main.post(()->failed.accept("Could not confirm hosted tasks are parked: "+Hidden.error(e)));}
            finally{thread.quitSafely();}
        });
    }
    @Override public void refresh(){if(!released){main.removeCallbacks(refreshJob);main.postDelayed(refreshJob,40);}}
    private void capture(){
        if(released||!captures.begin())return;
        for(int pane=0;pane<2;pane++){
            final int index=pane,version=versions[pane];final ComponentName app=wanted[pane];
            final boolean restore=restoreRequested[pane];
            PaneView view=host.panes[pane];final Surface surface=view.outputSurface;
            final int w=view.surface.getWidth(),h=view.surface.getHeight(),dpi=host.paneDpi(pane);
            final boolean ready=view.surfaceReady&&surface!=null&&surface.isValid()&&w>0&&h>0;
            final int surfaceGeneration=view.surfaceSerial;
            final boolean show=visible&&view.isShown();
            worker.post(()->{
                if(released)return;
                try{
                    Slot slot=slots[index];
                    if(app==null){close(index);return;}
                    if(!ready){
                        if(slot.id!=-1){BridgeProtocol.run(service,BridgeProtocol.STATE,p->{p.writeInt(index);p.writeInt(0);});BridgeProtocol.run(service,BridgeProtocol.SURFACE,p->{p.writeInt(index);p.writeInt(0);});slot.surface=null;slot.shown=false;}return;
                    }
                    if(slot.generation!=version){
                        // An explicit restore may arrive before polling notices that the
                        // task moved out. Reuse the existing display for the same app;
                        // never destroy a still-hosted task just because its rail was tapped.
                        if(restore&&app.equals(slot.app)&&slot.id!=-1)slot.generation=version;
                        else{close(index);slot=slots[index];}
                    }
                    if(slot.id==-1){
                        Parcel r=BridgeProtocol.call(service,BridgeProtocol.CREATE,p->{p.writeInt(index);p.writeInt(w);p.writeInt(h);p.writeInt(dpi);surface.writeToParcel(p,0);});
                        slot.id=r.readInt();r.recycle();slot.w=w;slot.h=h;slot.dpi=dpi;slot.generation=version;slot.shown=true;slot.surface=surface;slot.surfaceGeneration=surfaceGeneration;
                    }else if(slot.w!=w||slot.h!=h||slot.dpi!=dpi){BridgeProtocol.run(service,BridgeProtocol.RESIZE,p->{p.writeInt(index);p.writeInt(w);p.writeInt(h);p.writeInt(dpi);});slot.w=w;slot.h=h;slot.dpi=dpi;}
                    if(slot.surface!=surface||slot.surfaceGeneration!=surfaceGeneration){BridgeProtocol.run(service,BridgeProtocol.SURFACE,p->{p.writeInt(index);p.writeInt(1);surface.writeToParcel(p,0);});slot.surface=surface;slot.surfaceGeneration=surfaceGeneration;}
                    if(!app.equals(slot.app)||restore){
                        BridgeProtocol.run(service,restore?BridgeProtocol.RESTORE:BridgeProtocol.LAUNCH,p->{p.writeInt(index);p.writeString(app.flattenToString());});slot.app=app;
                        if(restore)main.post(()->{if(!released&&versions[index]==version){restoreRequested[index]=false;host.paneRestored(index);}});
                        message(index,version,"Waiting for app on display "+slot.id+"…",true);
                    }
                    if(slot.shown!=show){BridgeProtocol.run(service,BridgeProtocol.STATE,p->{p.writeInt(index);p.writeInt(show?1:0);});slot.shown=show;}
                }catch(Exception e){android.util.Log.w("DualPane","Pane "+index+": "+Hidden.error(e));message(index,version,Hidden.error(e),false);try{close(index);}catch(Exception ignored){}}
            });
        }
        worker.post(()->main.post(()->{boolean retry=captures.complete();if(!released&&retry)refresh();}));
    }
    private void check(int pane,int version){
        if(released||checkPending[pane])return;checkPending[pane]=true;
        worker.post(()->{
        try{
        if(released||slots[pane].id==-1)return;
        try{Parcel r=BridgeProtocol.call(service,BridgeProtocol.STATUS,p->p.writeInt(pane));String state=r.readString();r.recycle();
            if(state!=null&&state.startsWith("LIVE|")){String[] parts=state.split("\\|");message(pane,version,"Live · display "+parts[1]+" · task "+parts[2],true);}
            else message(pane,version,"No app task. Tap "+(pane==0?"Music":"Navigation")+" on the rail to retry.",false);
        }catch(Exception e){fatal(e);}
        }finally{main.post(()->checkPending[pane]=false);}
    });}
    private void message(int pane,int version,String text,boolean live){main.post(()->{if(!released&&versions[pane]==version)host.panes[pane].message(text,live);});}
    @Override public void touch(int pane,MotionEvent original){
        if(released)return;boolean move=original.getActionMasked()==MotionEvent.ACTION_MOVE;
        if(move&&moves.get()>=8)return;MotionEvent event=MotionEvent.obtain(original);if(move)moves.incrementAndGet();
        worker.post(()->{try{if(!released&&slots[pane].id!=-1)BridgeProtocol.run(service,BridgeProtocol.TOUCH,p->{p.writeInt(pane);event.writeToParcel(p,0);});}catch(Exception e){fatal(e);}finally{event.recycle();if(move)moves.decrementAndGet();}});
    }
    @Override public void back(int pane){worker.post(()->{try{if(!released&&slots[pane].id!=-1)BridgeProtocol.run(service,BridgeProtocol.KEY,p->{p.writeInt(pane);p.writeInt(KeyEvent.KEYCODE_BACK);});}catch(Exception e){fatal(e);}});}
    @Override public void visible(boolean value){visible=value;refresh();}
    private void fatal(Throwable e){main.post(()->{if(!released){release();host.backendFailed(Hidden.error(e));}});}
    @Override public void release(){
        if(released)return;released=true;main.removeCallbacksAndMessages(null);
        for(PaneView p:host.panes)p.message("Windows disabled",false);
        worker.post(()->{for(int i=0;i<2;i++)try{close(i);}catch(Exception ignored){}thread.quitSafely();});
    }
}
