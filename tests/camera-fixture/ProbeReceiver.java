package com.syu.fourcamera2;
import android.content.*;
/** Emulator-only protocol probe, never a camera implementation. */
public final class ProbeReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if("FOURCAMERA2_BROADCAST_VOICE_RECV".equals(intent.getAction())){
            android.util.Log.i("CameraProbe","voice="+intent.getIntExtra("VOICE_KEY_TYPE",-1));return;
        }
        android.util.Log.i("CameraProbe","type="+intent.getIntExtra("KEY_TYPE",-1)
            +" show="+intent.getBooleanExtra("SHOW",false)
            +" x="+intent.getIntExtra("POS_X",-1)+" bottom="+intent.getIntExtra("POS_Y",-1)
            +" w="+intent.getIntExtra("POS_W",-1)+" h="+intent.getIntExtra("POS_H",-1));
    }
}
