package com.syu.launcher.dualpane.dashboardtest;
import android.content.Context;
import android.os.Looper;
import java.lang.reflect.*;

/** Emulator-only shell probe, packaged only into the instrumentation APK. */
public final class HomeHandoffProbe {
    public static void main(String[] args)throws Exception{
        Looper.prepareMainLooper();Class<?> thread=Class.forName("android.app.ActivityThread");Object instance=thread.getMethod("systemMain").invoke(null);
        Context system=(Context)thread.getMethod("getSystemContext").invoke(instance),shell=system.createPackageContext("com.android.shell",Context.CONTEXT_IGNORE_SECURITY);
        Class<?> handoff=Class.forName("com.syu.launcher.dualpane.SecondaryHomeHandoff");Method request=handoff.getDeclaredMethod("request",Context.class,int.class,int.class,int.class);request.setAccessible(true);
        int owner=Integer.parseInt(args[0]),display=Integer.parseInt(args[1]),task=Integer.parseInt(args[2]);
        try{request.invoke(null,shell,owner,0,task);throw new AssertionError("Primary display accepted");}catch(InvocationTargetException expected){if(!(expected.getCause() instanceof IllegalArgumentException))throw expected;}
        try{request.invoke(null,shell,owner,display,Integer.MAX_VALUE);throw new AssertionError("Foreign task accepted");}catch(InvocationTargetException expected){if(!(expected.getCause() instanceof SecurityException))throw expected;}
        System.out.println(request.invoke(null,shell,owner,display,task));System.out.println("SCOPE_GUARDS_PASS");
    }
}
