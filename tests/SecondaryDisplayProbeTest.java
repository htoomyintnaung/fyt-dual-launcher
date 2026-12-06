package com.syu.launcher.dualpane;
import android.content.Context;
import android.os.*;
public final class SecondaryDisplayProbeTest {
    public static void main(String[] args)throws Exception{
        if(!Build.HARDWARE.contains("ranchu")&&!Build.HARDWARE.contains("goldfish"))throw new SecurityException("Emulator only");
        if(android.os.Process.myUid()!=2000)throw new SecurityException("Shell UID required");
        Looper.prepareMainLooper();
        Class<?> at=Class.forName("android.app.ActivityThread");Object thread=at.getMethod("systemMain").invoke(null);
        Context system=(Context)at.getMethod("getSystemContext").invoke(thread);
        Context shell=system.createPackageContext("com.android.shell",Context.CONTEXT_IGNORE_SECURITY);
        try{SecondaryDisplayProbe.snapshot(shell,0);throw new AssertionError("Primary display was accepted");}catch(IllegalArgumentException expected){}
        String report=SecondaryDisplayProbe.snapshot(shell,Integer.parseInt(args[0]));
        if(!report.contains("activityType=2")||!report.contains("secondarydisplay.SecondaryDisplayLauncher"))throw new AssertionError(report);
        System.out.println("PASS: primary rejected; secondary Home task and type observed\n"+report);
        System.exit(0);
    }
}
