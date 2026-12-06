package dev.dualpane.test.overscan;
public final class ProbeActivity extends android.app.Activity {
    @Override public void onCreate(android.os.Bundle state){
        super.onCreate(state);
        if(!android.os.Build.HARDWARE.contains("ranchu")&&!android.os.Build.HARDWARE.contains("goldfish")){
            finish();return;
        }
        try{
            java.lang.reflect.Method method=Class.forName("OverscanFrameProbe").getDeclaredMethod("run",android.content.Context.class,int.class);
            method.setAccessible(true);method.invoke(null,this,0);
        }catch(Exception e){throw new RuntimeException(e);}
    }
}
