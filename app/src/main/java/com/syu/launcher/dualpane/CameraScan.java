package com.syu.launcher.dualpane;

import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.*;
import android.util.Size;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Sequential, leased shell-side probe. Never changes vendor state or requests priority. */
final class CameraScan {
    private final CameraManager manager;
    private final Handler handler;
    private final Map<String,Boolean> available=new HashMap<>();
    private final StringBuilder report=new StringBuilder();
    private String[] ids=new String[0];
    private int index,formatIndex;
    private long started,lease,waiting;
    private boolean running,registered;
    private Attempt attempt;
    private File file;
    private String fileError="";
    private static final int[] FORMATS={ImageFormat.YUV_420_888,ImageFormat.PRIVATE};
    private final CameraManager.AvailabilityCallback availability=new CameraManager.AvailabilityCallback(){
        @Override public void onCameraAvailable(String id){available.put(id,true);}
        @Override public void onCameraUnavailable(String id){available.put(id,false);}
    };
    CameraScan(CameraManager manager,Handler handler){this.manager=manager;this.handler=handler;}
    boolean busy(){return running||(attempt!=null&&!attempt.closed);}
    void start()throws Exception{
        if(busy())throw new IllegalStateException("Previous camera operation is still closing");
        report.setLength(0);available.clear();file=null;fileError="";index=0;formatIndex=0;attempt=null;
        started=SystemClock.elapsedRealtime();lease=started+4000;waiting=started;running=true;
        try{
            File directory=new File("/sdcard/DualPane");
            if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Cannot create "+directory);
            file=new File(directory,"camera-diagnostics-"+new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(new Date())+"-"+UUID.randomUUID().toString().substring(0,8)+".txt");
            if(!file.createNewFile())throw new IOException("Cannot create report");
        }catch(IOException e){fileError=e.toString();file=null;}
        log("START DualPane camera scan; SDK="+Build.VERSION.SDK_INT+" model="+Build.MODEL+"\nRead-only metadata + active capture probes, one at a time. No image files saved.\nAvailability is not an atomic ownership guarantee. Busy/unknown cameras are skipped.\nFrame delivery does not identify scene, direction, stitching, or picture quality.");
        try{
            ids=manager.getCameraIdList();log("Enumerated IDs="+Arrays.toString(ids));
            try{log("Concurrent camera combinations="+manager.getConcurrentCameraIds());}catch(Exception e){log("Concurrent query: "+CameraDiagnostics.error(e));}
            manager.registerAvailabilityCallback(availability,handler);registered=true;
            handler.postDelayed(next,500);handler.postDelayed(tick,250);
        }catch(Exception e){stop("Enumeration failed: "+CameraDiagnostics.error(e));throw e;}
    }
    String snapshot(){if(running)lease=SystemClock.elapsedRealtime()+4000;return (running?"RUNNING":"FINISHED")+"\nProgress: "+Math.min(index+1,ids.length)+" / "+ids.length+(running&&attempt!=null?" · "+attempt.tag()+" · "+attempt.stage:"")+"\nReport: "+(file==null?"NOT SAVED — "+fileError:file.getAbsolutePath())+"\n"+report;}
    void stop(String reason){
        if(!running)return;running=false;handler.removeCallbacks(next);handler.removeCallbacks(tick);
        log("STOP: "+reason);
        if(attempt!=null)attempt.close();
        if(registered){manager.unregisterAvailabilityCallback(availability);registered=false;}
    }
    private void log(String message){
        String line=String.format(Locale.US,"[%6d ms] %s\n",SystemClock.elapsedRealtime()-started,message);
        if(report.length()<180000)report.append(line);
        if(file!=null)try(FileOutputStream out=new FileOutputStream(file,true)){out.write(line.getBytes(java.nio.charset.StandardCharsets.UTF_8));}
        catch(IOException e){fileError=e.toString();file=null;}
    }
    private final Runnable tick=new Runnable(){public void run(){
        if(!running)return;long now=SystemClock.elapsedRealtime();
        if(now>lease){stop("UI heartbeat expired; scan cancelled");return;}
        Attempt a=attempt;
        if(a!=null&&!a.closed){
            if(a.finishing&&now-a.closingAt>3000){stop("Camera close callback timed out; not opening another camera");return;}
            if(!a.finishing&&now-a.began>12000){
                if(a.device==null){log(a.tag()+" TIMEOUT stage="+a.stage+"; no device callback; aborting remaining scan");stop("Open stalled; waiting for late callback to close");return;}
                a.finish("TIMEOUT stage="+a.stage+" completed="+a.completed+" images="+a.images+" failures="+a.failures);
            }
        }
        handler.postDelayed(this,250);
    }};
    private final Runnable next=()->nextAttempt();
    private void nextAttempt(){
        if(!running)return;
        if(index>=ids.length){stop("Completed all enumerated camera IDs");return;}
        String id=ids[index];Boolean free=available.get(id);
        if(free==null&&SystemClock.elapsedRealtime()-waiting<3000){handler.postDelayed(next,150);return;}
        if(!Boolean.TRUE.equals(free)){log("ID="+id+" SKIP "+(free==null?"UNKNOWN availability":"BUSY"));advanceCamera();return;}
        try{
            if(formatIndex==0)log(CameraDiagnostics.describe(manager,id));
            StreamConfigurationMap map=manager.getCameraCharacteristics(id).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            int format=FORMATS[formatIndex];Size size=map==null?null:CameraDiagnostics.best(map.getOutputSizes(format));
            if(size==null){log("ID="+id+" format="+format+" SKIP unsupported output");advanceFormat();return;}
            attempt=new Attempt(id,format,size);attempt.open();
        }catch(Exception e){log("ID="+id+" metadata/setup ERROR "+CameraDiagnostics.error(e));advanceCamera();}
    }
    private void advanceCamera(){index++;formatIndex=0;waiting=SystemClock.elapsedRealtime();handler.postDelayed(next,300);}
    private void advanceFormat(){
        if(!running)return;
        if(++formatIndex>=FORMATS.length){advanceCamera();return;}
        waiting=SystemClock.elapsedRealtime();handler.postDelayed(next,500);
    }
    private final class Attempt {
        final String id;final int format;final Size size;final long began=SystemClock.elapsedRealtime();
        CameraDevice device;CameraCaptureSession session;ImageReader reader;
        String stage="CREATING_OUTPUT";boolean finishing,closed;long closingAt;
        int completed,images,failures;
        Attempt(String id,int format,Size size){this.id=id;this.format=format;this.size=size;}
        String tag(){return "ID="+id+" "+(format==ImageFormat.PRIVATE?"PRIVATE":"YUV_420_888")+" "+size;}
        boolean current(){return running&&attempt==this&&!finishing&&!closed;}
        void stage(String next){stage=next;log(tag()+" "+next);}
        void open(){
            try{
                reader=ImageReader.newInstance(size.getWidth(),size.getHeight(),format,3);
                reader.setOnImageAvailableListener(r->{
                    try(Image image=r.acquireLatestImage()){
                        if(image!=null&&current()){
                            images++;if(images==1)log(tag()+" FIRST_IMAGE after="+(SystemClock.elapsedRealtime()-began)+"ms timestamp="+image.getTimestamp());
                            if(images>=3&&completed>=3)finish("PASS frame delivery; completed="+completed+" images="+images);
                        }
                    }catch(Exception e){if(current())finish("IMAGE_ERROR "+CameraDiagnostics.error(e));}
                },handler);
                if(!Boolean.TRUE.equals(available.get(id))){closed=true;reader.close();log(tag()+" SKIP availability changed before open");advanceFormat();return;}
                stage("OPEN_REQUESTED");manager.openCamera(id,new CameraDevice.StateCallback(){
                    @Override public void onOpened(CameraDevice camera){
                        device=camera;if(!current()){camera.close();return;}stage("OPENED");
                        try{
                            stage("CONFIGURING");camera.createCaptureSession(Collections.singletonList(reader.getSurface()),new CameraCaptureSession.StateCallback(){
                                @Override public void onConfigured(CameraCaptureSession configured){
                                    if(!current()){configured.close();return;}session=configured;stage("CONFIGURED");
                                    try{
                                        CaptureRequest.Builder request=camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);request.addTarget(reader.getSurface());
                                        configured.setRepeatingRequest(request.build(),capture,handler);stage("REPEATING_REQUESTED");
                                    }catch(Exception e){finish("REPEATING_ERROR "+CameraDiagnostics.error(e));}
                                }
                                @Override public void onConfigureFailed(CameraCaptureSession s){s.close();if(current())finish("CONFIGURE_FAILED");}
                            },handler);
                        }catch(Exception e){finish("SESSION_ERROR "+CameraDiagnostics.error(e));}
                    }
                    @Override public void onDisconnected(CameraDevice camera){device=camera;if(current())finish("DISCONNECTED / reclaimed");else camera.close();}
                    @Override public void onError(CameraDevice camera,int error){device=camera;if(current())finish("DEVICE_ERROR "+CameraDiagnostics.deviceError(error)+" ("+error+")");else camera.close();}
                    @Override public void onClosed(CameraDevice camera){
                        boolean wasClosed=closed;closed=true;if(reader!=null){reader.close();reader=null;}log(tag()+" CLOSED");
                        if(!wasClosed&&running&&attempt==Attempt.this)advanceFormat();
                    }
                },handler);
            }catch(Exception e){
                log(tag()+" OPEN_ERROR "+CameraDiagnostics.error(e));closed=true;if(reader!=null){reader.close();reader=null;}advanceFormat();
            }
        }
        final CameraCaptureSession.CaptureCallback capture=new CameraCaptureSession.CaptureCallback(){
            @Override public void onCaptureStarted(CameraCaptureSession s,CaptureRequest r,long timestamp,long frame){if(current()&&stage.equals("REPEATING_REQUESTED"))stage("CAPTURE_STARTED");}
            @Override public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest r,TotalCaptureResult result){
                if(!current())return;completed++;if(completed==1)stage("FIRST_CAPTURE_RESULT");
                if(images>=3&&completed>=3)finish("PASS frame delivery; completed="+completed+" images="+images);
            }
            @Override public void onCaptureFailed(CameraCaptureSession s,CaptureRequest r,CaptureFailure failure){if(current()&&++failures<=5)log(tag()+" CAPTURE_FAILED reason="+failure.getReason()+" frame="+failure.getFrameNumber()+" captured="+failure.wasImageCaptured());}
            @Override public void onCaptureBufferLost(CameraCaptureSession s,CaptureRequest r,android.view.Surface target,long frame){if(current()&&++failures<=5)log(tag()+" BUFFER_LOST frame="+frame);}
        };
        void finish(String result){if(!current())return;log(tag()+" "+result);close();}
        void close(){
            if(closed||finishing)return;finishing=true;closingAt=SystemClock.elapsedRealtime();
            if(session!=null){session.close();session=null;}
            if(device!=null)device.close();
            // During pending open keep the reader alive until the late device is closed.
        }
    }
}
