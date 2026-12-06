package com.syu.launcher.dualpane;
import android.content.*;
import android.os.*;
import android.media.*;
import android.graphics.ImageFormat;
import android.util.Size;

/** Actual emulator cameras: busy skip, frame delivery, cancellation and lease expiry. */
public final class CameraScanProbe {
    public static void main(String[] args)throws Exception{
        if(!Build.HARDWARE.contains("ranchu")&&!Build.HARDWARE.contains("goldfish"))throw new SecurityException("Emulator only");
        if(android.os.Process.myUid()!=2000)throw new SecurityException("Shell UID required");
        Looper.prepareMainLooper();Class<?> at=Class.forName("android.app.ActivityThread");Object thread=at.getMethod("systemMain").invoke(null);
        Context system=(Context)at.getMethod("getSystemContext").invoke(thread);
        Handler h=new Handler(Looper.getMainLooper());DirectCameraEngine owner=new DirectCameraEngine(system.createPackageContext("com.android.shell",Context.CONTEXT_IGNORE_SECURITY),h);
        String busy=owner.ids()[0];Size size=owner.size(busy);ImageReader reader=ImageReader.newInstance(size.getWidth(),size.getHeight(),ImageFormat.YUV_420_888,3);
        reader.setOnImageAvailableListener(r->{try(Image image=r.acquireLatestImage()){}},h);
        CameraScan scan=new CameraScan(owner.manager(),h);
        h.postDelayed(()->owner.open(busy,reader.getSurface()),500);
        h.postDelayed(()->{
            if(!owner.heartbeat().startsWith("LIVE|"))throw new AssertionError("Busy fixture failed: "+owner.heartbeat());
            try{scan.start();}catch(Exception e){throw new RuntimeException(e);}
            h.post(new Runnable(){public void run(){
                owner.heartbeat();String report=scan.snapshot();
                if(report.startsWith("RUNNING")){h.postDelayed(this,500);return;}
                System.out.println(report);
                if(!report.contains("ID="+busy+" SKIP BUSY")||!report.contains("PASS frame delivery")||!report.contains("FIRST_IMAGE")||report.contains("NOT SAVED"))throw new AssertionError("Probe results incomplete");
                owner.close();reader.close();System.out.println("PASS busy skip, frame delivery and saved report");
                h.postDelayed(()->{
                    try{scan.start();scan.stop("Explicit test cancellation");if(!scan.snapshot().contains("Explicit test cancellation"))throw new AssertionError("cancel");
                        System.out.println("PASS explicit cancellation");scan.start();
                        java.lang.reflect.Field lease=CameraScan.class.getDeclaredField("lease");lease.setAccessible(true);lease.setLong(scan,SystemClock.elapsedRealtime()-1);
                    }catch(Exception e){throw new RuntimeException(e);}
                    h.postDelayed(()->{String result=scan.snapshot();System.out.println(result);
                        if(!result.contains("UI heartbeat expired"))throw new AssertionError("lease expiry");
                        owner.release();System.out.println("CAMERA_SCAN_PROBE_PASS");System.exit(0);
                    },800);
                },800);
            }});
        },2000);
        h.postDelayed(()->{System.err.println("PROBE TIMEOUT");System.exit(2);},75000);
        Looper.loop();
    }
}
