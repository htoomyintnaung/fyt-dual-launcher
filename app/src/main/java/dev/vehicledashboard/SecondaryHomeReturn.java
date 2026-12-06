package dev.vehicledashboard;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import java.util.ArrayList;
import java.util.List;

/** Return only the dashboard's display to a real SECONDARY_HOME, never main HOME. */
public final class SecondaryHomeReturn {
    private static final ComponentName STOCK=new ComponentName("com.android.launcher3",
        "com.android.launcher3.secondarydisplay.SecondaryDisplayLauncher");
    static String request(Activity activity){
        if(activity.getDisplay()==null||activity.getDisplay().getDisplayId()<=0)return "No secondary display";
        int display=activity.getDisplay().getDisplayId();
        try{
            ComponentName target=resolveTarget(activity);
            if(target==null)return "No unambiguous second-screen home; no home handoff";
            Intent home=homeIntent(target.getPackageName());
            activity.startActivity(home,ActivityOptions.makeCustomAnimation(activity,0,0).setLaunchDisplayId(display).toBundle());
            return "Requested implicit SECONDARY_HOME in "+target.getPackageName()+" on display "+display+" (resolved "+target.getClassName()+")";
        }catch(RuntimeException error){return "Second-screen home request failed: "+error.getClass().getSimpleName()+": "+error.getMessage();}
    }
    public static ComponentName resolveTarget(android.content.Context context){
            PackageManager pm=context.getPackageManager();
            Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_SECONDARY_HOME);
            List<ComponentName> candidates=new ArrayList<>();
            for(ResolveInfo info:pm.queryIntentActivities(query,0)){
                ActivityInfo a=info.activityInfo;
                if(a!=null&&a.enabled&&a.exported&&a.applicationInfo.enabled&&!a.packageName.equals("com.syu.launcher.dualpane"))
                    candidates.add(new ComponentName(a.packageName,a.name));
            }
            ComponentName target=candidates.contains(STOCK)?STOCK:candidates.size()==1?candidates.get(0):null;
            if(target==null){
                ResolveInfo resolved=pm.resolveActivity(query,0);
                if(resolved!=null&&resolved.activityInfo!=null){
                    ComponentName chosen=new ComponentName(resolved.activityInfo.packageName,resolved.activityInfo.name);
                    if(candidates.contains(chosen))target=chosen;
                }
            }
            if(target==null)return null;
            // Firmware ActivityRecord.setActivityType rejects explicitly named Home
            // activities from normal app UIDs. Keep component=null, like its Home key.
            Intent home=homeIntent(target.getPackageName());
            ResolveInfo resolved=pm.resolveActivity(home,0);
            if(resolved==null||resolved.activityInfo==null||!target.equals(new ComponentName(resolved.activityInfo.packageName,resolved.activityInfo.name)))
                return null;
            return target;
    }
    static Intent homeIntent(String packageName){
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_SECONDARY_HOME)
            .setPackage(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    }
}
