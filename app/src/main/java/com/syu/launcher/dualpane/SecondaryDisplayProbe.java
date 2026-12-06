package com.syu.launcher.dualpane;

import android.app.ActivityManager;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.view.Display;

/** Read-only task snapshot. No shell commands, task moves or display changes. */
final class SecondaryDisplayProbe {
    static String snapshot(Context context,int id)throws Exception{
        if(id<=0)throw new IllegalArgumentException("Secondary display required");
        Display display=context.getSystemService(DisplayManager.class).getDisplay(id);
        if(display==null)return "Display "+id+" removed";
        StringBuilder out=new StringBuilder("Display "+id+" "+display.getName()+" state="+display.getState()+" flags="+display.getFlags()+"\n");
        int count=0;
        for(ActivityManager.RunningTaskInfo task:context.getSystemService(ActivityManager.class).getRunningTasks(100)){
            if((Integer)Hidden.field(task,"displayId")!=id)continue;
            out.append("task=").append(task.taskId).append(" base=").append(task.baseActivity).append(" top=").append(task.topActivity);
            try{out.append(" visible=").append(Hidden.field(task,"isVisible"));}catch(Exception ignored){out.append(" visible=unknown");}
            try{Object config=Hidden.field(task,"configuration"),window=Hidden.field(config,"windowConfiguration");
                out.append(" activityType=").append(Hidden.call(window,"getActivityType",new Class<?>[0]));
            }catch(Exception ignored){out.append(" activityType=unknown");}
            out.append('\n');count++;
        }
        return out.append("tasks=").append(count).append(" (activityType 2=HOME, 1=standard; task visibility is not proof of rendered pixels)").toString();
    }
}
