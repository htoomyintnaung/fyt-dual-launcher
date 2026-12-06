package com.syu.launcher.dualpane;

import android.app.ActivityManager;
import android.content.*;
import android.hardware.display.DisplayManager;
import android.os.SystemClock;
import android.view.Display;
import java.io.*;
import java.util.concurrent.TimeUnit;

/** Scoped Home handoff only; never removes tasks, kills apps, or changes display power. */
final class SecondaryHomeHandoff {
    private static final ComponentName DASHBOARD=new ComponentName("com.syu.launcher.dualpane","dev.vehicledashboard.MainActivity");
    static String request(Context context,int owner,int displayId,int dashboardTask)throws Exception{
        if(displayId<=0||dashboardTask<0)throw new IllegalArgumentException("Secondary dashboard task required");
        Display display=context.getSystemService(DisplayManager.class).getDisplay(displayId);
        if(display==null||!display.isValid()||display.getState()!=Display.STATE_ON||display.getName().startsWith("DualPane-"))throw new IllegalArgumentException("Not an active dashboard display");
        ActivityManager manager=context.getSystemService(ActivityManager.class);boolean owned=false;
        for(ActivityManager.RunningTaskInfo task:manager.getRunningTasks(100))if(task.taskId==dashboardTask&&DASHBOARD.equals(task.baseActivity)&&(Integer)Hidden.field(task,"displayId")==displayId&&(Integer)Hidden.field(task,"userId")==owner/100000)owned=true;
        if(!owned)throw new SecurityException("Requested task is not this launcher's secondary dashboard");
        ComponentName home=dev.vehicledashboard.SecondaryHomeReturn.resolveTarget(context);
        if(home==null)throw new IllegalStateException("No unambiguous secondary Home");
        // Firmware supports --activityType. Shell can explicitly request HOME task
        // classification; still use the stock implicit, package-scoped Home intent.
        java.lang.Process process=new ProcessBuilder("/system/bin/cmd","activity","start-activity","--user",String.valueOf(owner/100000),"--display",String.valueOf(displayId),"--activityType","2","-a",Intent.ACTION_MAIN,"-c",Intent.CATEGORY_SECONDARY_HOME,"-p",home.getPackageName(),"-f","0x10200000").redirectErrorStream(true).start();
        if(!process.waitFor(3,TimeUnit.SECONDS)){process.destroyForcibly();throw new IOException("Secondary Home launch timed out");}
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(InputStream in=process.getInputStream()){byte[] buffer=new byte[1024];int n;while((n=in.read(buffer))!=-1&&bytes.size()<8192)bytes.write(buffer,0,n);}
        String output=bytes.toString("UTF-8");if(process.exitValue()!=0||output.contains("Error:")||output.contains("Exception"))throw new IOException(output);
        long deadline=SystemClock.elapsedRealtime()+1500;
        do{
            for(ActivityManager.RunningTaskInfo task:manager.getRunningTasks(100)){
                if((Integer)Hidden.field(task,"displayId")!=displayId||(Integer)Hidden.field(task,"userId")!=owner/100000||!home.equals(task.topActivity))continue;
                Object config=Hidden.field(task,"configuration"),window=Hidden.field(config,"windowConfiguration");
                if((Integer)Hidden.call(window,"getActivityType",new Class<?>[0])==2&&Boolean.TRUE.equals(Hidden.field(task,"isVisible")))return "HOME_READY|"+displayId+"|"+task.taskId+"|"+home.flattenToString();
            }
            SystemClock.sleep(50);
        }while(SystemClock.elapsedRealtime()<deadline);
        return "HOME_UNCONFIRMED|"+displayId+"|"+output.trim();
    }
}
