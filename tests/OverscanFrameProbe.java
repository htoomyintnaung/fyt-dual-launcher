import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/** Research-only shell probe, emulator only. Never packaged in launcher. */
public final class OverscanFrameProbe {
    public static void main(String[] args)throws Exception{
        Class<?> properties=Class.forName("android.os.SystemProperties");
        if(!"1".equals(properties.getMethod("get",String.class).invoke(null,"ro.kernel.qemu")))
            throw new SecurityException("Emulator-only window probe");
        Looper.prepareMainLooper();
        Class<?> thread=Class.forName("android.app.ActivityThread");
        Object main=thread.getMethod("systemMain").invoke(null);
        Context context=((Context)thread.getMethod("getSystemContext").invoke(main))
            .createPackageContext("com.android.shell",Context.CONTEXT_IGNORE_SECURITY);
        Rect display=new Rect(0,0,1920,720), frame=new Rect();
        Gravity.apply(51,1100,996,display,20,-321,frame);
        System.out.println("Firmware Gravity input: "+frame);
        Gravity.applyDisplay(51,display,frame);
        System.out.println("Firmware Gravity fitted: "+frame);
        run(context,0);
        Looper.loop();
    }
    static void run(Context context,int index){
        WindowManager wm=(WindowManager)context.getSystemService(Context.WINDOW_SERVICE);
        View view=new View(context);
        WindowManager.LayoutParams p=new WindowManager.LayoutParams();
        p.type=android.os.Process.myUid()==2000?2008:2038;
        p.flags=16778536|(index==1?512:0);p.gravity=51;p.format=PixelFormat.OPAQUE;
        p.x=20;p.y=-321;p.width=1100;p.height=996;p.setTitle("DualPane overscan research "+index);
        try{
            wm.addView(view,p);
            new Handler().postDelayed(()->{
                int[] xy=new int[2];view.getLocationOnScreen(xy);
                System.out.println((index==0?"Stock camera flags":"With NO_LIMITS")+
                    ": requested=(20,-321 1100x996), actual=("+xy[0]+","+xy[1]+" "+
                    view.getWidth()+"x"+view.getHeight()+")");
                wm.removeViewImmediate(view);
                if(index==0)run(context,1);else System.exit(0);
            },1200);
        }catch(Exception e){System.err.println("Window probe: "+e);System.exit(1);}
    }
}
