package com.syu.launcher.dualpane;
import android.content.*;
public final class UpdateReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){if(Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction()))UpdateManager.get(c).replaced();}
}
