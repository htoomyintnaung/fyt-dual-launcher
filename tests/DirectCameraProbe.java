package com.syu.launcher.dualpane;
import android.content.*;
import android.os.*;
import android.media.*;
import android.graphics.ImageFormat;
import android.util.Size;

/** Emulator-only real Camera2 test under shell UID; never opens head-unit channels. */
public final class DirectCameraProbe {
    static int frames;
    public static void main(String[] args)throws Exception{
        if(!Build.HARDWARE.contains("ranchu")&&!Build.HARDWARE.contains("goldfish"))throw new SecurityException("Emulator only");
        if(android.os.Process.myUid()!=2000)throw new SecurityException("Shell UID required");
        Looper.prepareMainLooper();
        Class<?> at=Class.forName("android.app.ActivityThread");
        Object thread=at.getMethod("systemMain").invoke(null);
        Context system=(Context)at.getMethod("getSystemContext").invoke(thread);
        Context shell=system.createPackageContext("com.android.shell",Context.CONTEXT_IGNORE_SECURITY);
        Handler h=new Handler(Looper.getMainLooper());
        DirectCameraEngine engine=new DirectCameraEngine(shell,h);
        System.out.println(engine.inventory());
        String id=engine.ids()[0];Size size=engine.size(id);
        ImageReader reader=ImageReader.newInstance(size.getWidth(),size.getHeight(),ImageFormat.YUV_420_888,3);
        reader.setOnImageAvailableListener(r->{try(Image image=r.acquireLatestImage()){if(image!=null)frames++;}},h);
        h.postDelayed(()->engine.open(id,reader.getSurface()),500);
        for(int i=1;i<=5;i++)h.postDelayed(()->System.out.println("HEARTBEAT "+engine.heartbeat()+" frames="+frames),500+i*500);
        h.postDelayed(()->{
            String state=engine.heartbeat();
            if(!state.startsWith("LIVE|")||frames==0){System.err.println("FAIL live capture: "+state+" frames="+frames);engine.release();System.exit(2);}
            System.out.println("PASS live shell camera capture");
            // Now intentionally stop renewing the lease.
        },3500);
        h.postDelayed(()->{
            String state=engine.heartbeat();
            if(!state.contains("lease expired")){System.err.println("FAIL lease: "+state);engine.release();System.exit(3);}
            System.out.println("PASS lease expiry: "+state);
            engine.close();
            if(!"CLOSED".equals(engine.heartbeat()))throw new AssertionError("Close");
            engine.open("63",reader.getSurface());
            if(!engine.heartbeat().startsWith("ERROR|"))throw new AssertionError("Missing ID");
            System.out.println("PASS invalid channel fails closed");
            engine.release();reader.close();System.out.println("DIRECT_CAMERA_PROBE_PASS frames="+frames);System.exit(0);
        },7000);
        Looper.loop();
    }
}
