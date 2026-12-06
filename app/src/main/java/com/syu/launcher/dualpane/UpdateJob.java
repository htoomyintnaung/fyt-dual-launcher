package com.syu.launcher.dualpane;
import android.app.job.*;
import android.content.*;
public final class UpdateJob extends JobService {
    private static final int ID=3901;
    static void schedule(Context c){JobScheduler scheduler=c.getSystemService(JobScheduler.class);if(!c.getSharedPreferences("updates",0).getBoolean("automatic",true)){scheduler.cancel(ID);return;}
        JobInfo info=new JobInfo.Builder(ID,new ComponentName(c,UpdateJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(12*60*60*1000L).setPersisted(true).setBackoffCriteria(30*60*1000L,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build();
        if(scheduler.getPendingJob(ID)==null)scheduler.schedule(info);
    }
    @Override public boolean onStartJob(JobParameters p){UpdateManager.get(this).check(false,()->jobFinished(p,false));return true;}
    @Override public boolean onStopJob(JobParameters p){return true;}
}
