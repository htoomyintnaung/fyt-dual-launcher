package com.syu.launcher.dualpane;

import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;

/** Activity-side preview. One serialized bridge queue, generation-guarded callbacks. */
final class DirectCameraPreview extends FrameLayout implements TextureView.SurfaceTextureListener {
    private final MainActivity host;
    private final TextureView texture;
    private final TextView status;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final HandlerThread thread=new HandlerThread("DualPane-camera");
    private final Handler worker;
    private IBinder service;
    private String id,label;
    private volatile int generation;
    private volatile boolean active,disposed;
    private int width,height;
    private final Runnable poll=new Runnable(){public void run(){
        if(!active||disposed)return;
        final int token=generation;final IBinder remote=service;
        worker.post(()->{
            if(!current(token))return;
            try{
                Parcel p=BridgeProtocol.call(remote,BridgeProtocol.CAMERA_STATE,null);
                String state=p.readString();p.recycle();
                main.post(()->{
                    if(!current(token))return;
                    if(state!=null&&state.startsWith("LIVE|"))status.setText(label+" · raw camera "+id);
                    else if(state!=null&&state.startsWith("ERROR|"))error(token,state.substring(6));
                    if(current(token))main.postDelayed(this,500);
                });
            }catch(Exception e){main.post(()->error(token,Hidden.error(e)));}
        });
    }};
    DirectCameraPreview(MainActivity host){
        super(host);this.host=host;setBackgroundColor(0xff000000);
        texture=new TextureView(host);texture.setSurfaceTextureListener(this);addView(texture,new LayoutParams(-1,-1));
        status=host.text("",14,0xffeeeeee);status.setBackgroundColor(0xdd000000);status.setPadding(host.dp(12),host.dp(8),host.dp(12),host.dp(8));
        addView(status,new LayoutParams(-1,-2,Gravity.BOTTOM));
        setVisibility(GONE);thread.start();worker=new Handler(thread.getLooper());
    }
    void start(IBinder remote,String cameraId,String title){
        stop();if(disposed)return;
        service=remote;id=cameraId;label=title;active=true;setVisibility(VISIBLE);bringToFront();
        status.setText("Opening "+title+" · camera "+id+"…");
        if(texture.isAvailable())attach(texture.getSurfaceTexture());
    }
    private boolean current(int token){return !disposed&&active&&generation==token;}
    private void attach(SurfaceTexture buffer){
        final int token=++generation;final IBinder remote=service;final String cameraId=id;
        worker.post(()->{
            if(!current(token))return;
            try{
                Parcel p=BridgeProtocol.call(remote,BridgeProtocol.CAMERA_SIZE,r->r.writeString(cameraId));
                final int w=p.readInt(),h=p.readInt();p.recycle();
                main.post(()->{
                    if(!current(token)||!texture.isAvailable()||texture.getSurfaceTexture()!=buffer)return;
                    try{
                        width=w;height=h;buffer.setDefaultBufferSize(w,h);transform();
                        final Surface surface=new Surface(buffer);
                        worker.post(()->{
                            try{
                                if(!current(token))return;
                                BridgeProtocol.run(remote,BridgeProtocol.CAMERA_OPEN,r->{r.writeString(cameraId);surface.writeToParcel(r,0);});
                                main.post(()->{if(current(token))main.post(poll);});
                            }catch(Exception e){main.post(()->error(token,Hidden.error(e)));}
                            finally{surface.release();}
                        });
                    }catch(Exception e){error(token,Hidden.error(e));}
                });
            }catch(Exception e){main.post(()->error(token,Hidden.error(e)));}
        });
    }
    private void error(int token,String reason){
        if(!current(token))return;
        active=false;generation++;main.removeCallbacks(poll);releaseRemote();
        // Hide the last frame so a disconnected image is never presented as live.
        texture.setVisibility(INVISIBLE);
        status.setText("Camera unavailable\n"+reason+"\nTap Music to return. No automatic retry until the next turn.");
        host.log("Direct camera "+id+": "+reason);
    }
    void stop(){
        active=false;generation++;main.removeCallbacks(poll);
        releaseRemote();setVisibility(GONE);texture.setVisibility(VISIBLE);
    }
    private void releaseRemote(){
        final IBinder remote=service;
        if(remote!=null&&!disposed)worker.post(()->{try{BridgeProtocol.run(remote,BridgeProtocol.CAMERA_CLOSE,null);}catch(Exception ignored){}});
    }
    void inventory(IBinder remote,java.util.function.Consumer<String> result){
        worker.post(()->{
            String text;
            try{Parcel p=BridgeProtocol.call(remote,BridgeProtocol.CAMERA_INFO,null);text=p.readString();p.recycle();}
            catch(Exception e){text=Hidden.error(e);}
            final String message=text;main.post(()->{if(!disposed)result.accept(message);});
        });
    }
    void dispose(){stop();disposed=true;main.removeCallbacksAndMessages(null);worker.post(thread::quitSafely);}
    private void transform(){
        if(width<=0||height<=0||texture.getWidth()==0||texture.getHeight()==0)return;
        // Fit the whole camera frame, preserving aspect ratio and field of view.
        float w=texture.getWidth(),h=texture.getHeight(),scale=Math.min(w/width,h/height);
        Matrix m=new Matrix();m.setScale(width*scale/w,height*scale/h,w/2,h/2);texture.setTransform(m);
    }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture s,int w,int h){if(active)attach(s);}
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w,int h){transform();}
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s){
        generation++;main.removeCallbacks(poll);releaseRemote();return true;
    }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s){}
}
