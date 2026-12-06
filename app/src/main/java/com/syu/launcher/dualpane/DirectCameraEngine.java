package com.syu.launcher.dualpane;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.AttributionSource;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.os.*;
import android.util.Size;
import android.view.Surface;
import java.util.*;

/** Shell-side camera owner. All methods/callbacks run on the helper main looper.
 * No stock process killing, property writes, camera priority overrides or CAN writes.
 */
final class DirectCameraEngine {
    private final CameraManager manager;
    private final Handler handler;
    private final Map<String,Boolean> available=new HashMap<>();
    private CameraDevice device;
    private CameraCaptureSession session;
    private Surface output;
    private int generation;
    private long lease;
    private long lastFrame;
    private String stage="CLOSED";
    private String state="CLOSED";
    private final CameraManager.AvailabilityCallback availability=new CameraManager.AvailabilityCallback(){
        @Override public void onCameraAvailable(String id){available.put(id,true);}
        @Override public void onCameraUnavailable(String id){available.put(id,false);}
    };
    private final Runnable watchdog=new Runnable(){public void run(){
        if(output==null)return;
        if(SystemClock.elapsedRealtime()>lease){fail("Camera lease expired");return;}
        if(SystemClock.elapsedRealtime()-lastFrame>4000){fail("Timeout after 4 seconds without capture results; stage="+stage+". Run camera diagnostics for image-delivery tests.");return;}
        handler.postDelayed(this,500);
    }};
    DirectCameraEngine(Context context,Handler handler){
        if(android.os.Process.myUid()!=2000)throw new SecurityException("Direct camera requires the authorized shell UID");
        this.handler=handler;
        // ActivityThread.systemMain() retains android's attribution even after
        // createPackageContext("com.android.shell"). Use our real shell identity,
        // never the foreground app's identity or the system UID.
        Context attributed=new ContextWrapper(context){
            @Override public String getPackageName(){return "com.android.shell";}
            @Override public String getOpPackageName(){return "com.android.shell";}
            @Override public String getAttributionTag(){return null;}
            @Override public Object getSystemService(String name){
                // This camera-only context has no Application/Activity tasks.
                // Don't let optional desktop rotation inspect android's tasks.
                if(Context.ACTIVITY_SERVICE.equals(name))return null;
                return super.getSystemService(name);
            }
            @Override public AttributionSource getAttributionSource(){
                return new AttributionSource.Builder(android.os.Process.myUid()).setPackageName("com.android.shell").build();
            }
        };
        try{
            if(Build.VERSION.SDK_INT>=36){
                // systemMain fabricates an "android" Application, but this is a
                // standalone shell process, not that application. Android 16
                // desktop-rotation policy otherwise queries Settings as android
                // and fails UID validation. No application is the correct state
                // here; its optional desktop policy then uses defaults.
                Class<?> at=Class.forName("android.app.ActivityThread");
                Object thread=at.getMethod("currentActivityThread").invoke(null);
                java.lang.reflect.Field initial=at.getDeclaredField("mInitialApplication");
                initial.setAccessible(true);initial.set(thread,null);
            }
            // ContextWrapper.getSystemService would otherwise reuse the original
            // ContextImpl's cached manager and lose the corrected attribution.
            manager=CameraManager.class.getConstructor(Context.class).newInstance(attributed);
        }catch(Exception e){throw new IllegalStateException("Shell CameraManager unavailable: "+Hidden.error(e),e);}
        manager.registerAvailabilityCallback(availability,handler);
    }
    String[] ids() throws CameraAccessException {return manager.getCameraIdList();}
    CameraManager manager(){return manager;}
    String inventory() throws CameraAccessException {
        StringBuilder result=new StringBuilder("Camera2 channels visible to shell:\n");
        for(String id:manager.getCameraIdList()){
            result.append(id).append(" · ").append(available.get(id)==null?"checking":available.get(id)?"available":"in use");
            try{Size s=size(id);result.append(" · selected preview ").append(s.getWidth()).append("×").append(s.getHeight()).append('\n').append(CameraDiagnostics.describe(manager,id));}
            catch(Exception e){result.append(" · ").append(Hidden.error(e));}
            result.append('\n');
        }
        return result.toString();
    }
    Size size(String id) throws Exception {
        if(!DirectCameraSpec.validId(id))throw new IllegalArgumentException("Invalid raw camera ID");
        if(!Arrays.asList(manager.getCameraIdList()).contains(id))throw new IllegalArgumentException("Camera "+id+" not exposed by HAL");
        CameraCharacteristics characteristics=manager.getCameraCharacteristics(id);
        StreamConfigurationMap map=characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        Size[] sizes=map==null?null:map.getOutputSizes(SurfaceTexture.class);
        if(sizes==null||sizes.length==0)throw new IllegalStateException("No preview stream for camera "+id);
        Size best=sizes[0];
        for(Size s:sizes)if(DirectCameraSpec.score(s.getWidth(),s.getHeight())<DirectCameraSpec.score(best.getWidth(),best.getHeight()))best=s;
        return best;
    }
    void open(String id,Surface surface) {
        close();
        output=surface;
        final int token=generation;
        try{
            size(id);
            if(!surface.isValid())throw new IllegalStateException("Preview surface lost");
            if(available.get(id)==null)throw new IllegalStateException("Camera "+id+" availability not yet known; no open attempted. Run diagnostics.");
            if(!available.get(id))throw new IllegalStateException("Camera "+id+" reported unavailable; no open attempted. Owner not identified; stock camera was not stopped.");
            stage="OPEN_REQUESTED";state="OPENING|"+id;lastFrame=SystemClock.elapsedRealtime();lease=lastFrame+2500;
            handler.post(watchdog);
            CameraDevice.StateCallback callback=new CameraDevice.StateCallback(){
                @Override public void onOpened(CameraDevice opened){
                    if(token!=generation){opened.close();return;}device=opened;stage="CONFIGURING";
                    try{
                        opened.createCaptureSession(Collections.singletonList(output),new CameraCaptureSession.StateCallback(){
                            @Override public void onConfigured(CameraCaptureSession configured){
                                if(token!=generation){configured.close();return;}session=configured;stage="CONFIGURED";
                                try{
                                    CaptureRequest.Builder b=opened.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                                    b.addTarget(output);
                                    configured.setRepeatingRequest(b.build(),new CameraCaptureSession.CaptureCallback(){
                                        @Override public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest r,TotalCaptureResult result){
                                            if(token==generation){stage="CAPTURE_RESULTS";state="LIVE|"+id;lastFrame=SystemClock.elapsedRealtime();}
                                        }
                                        @Override public void onCaptureFailed(CameraCaptureSession s,CaptureRequest r,CaptureFailure f){if(token==generation)stage="CAPTURE_FAILED reason="+f.getReason()+" frame="+f.getFrameNumber();}
                                        @Override public void onCaptureBufferLost(CameraCaptureSession s,CaptureRequest r,Surface target,long frame){if(token==generation)stage="BUFFER_LOST frame="+frame;}
                                    },handler);
                                    stage="REPEATING_REQUESTED";
                                }catch(Exception e){if(token==generation)fail(CameraDiagnostics.error(e));}
                            }
                            @Override public void onConfigureFailed(CameraCaptureSession s){s.close();if(token==generation)fail("Camera stream configuration failed");}
                        },handler);
                    }catch(Exception e){if(token==generation)fail(Hidden.error(e));}
                }
                @Override public void onDisconnected(CameraDevice c){c.close();if(token==generation)fail("Camera disconnected / reclaimed");}
                @Override public void onError(CameraDevice c,int error){c.close();if(token==generation)fail("Camera error "+CameraDiagnostics.deviceError(error)+" ("+error+") stage="+stage);}
            };
            manager.openCamera(id,callback,handler);
        }catch(Exception e){android.util.Log.w("DualPaneCamera","Open failed",e);fail(CameraDiagnostics.error(e));}
    }
    String heartbeat(){if(output!=null)lease=SystemClock.elapsedRealtime()+2500;return state;}
    private void fail(String reason){close();state="ERROR|"+reason;}
    void close(){
        generation++;handler.removeCallbacks(watchdog);
        if(session!=null){session.close();session=null;}
        if(device!=null){device.close();device=null;}
        if(output!=null){output.release();output=null;}
        state="CLOSED";
    }
    void release(){close();manager.unregisterAvailabilityCallback(availability);}
}
