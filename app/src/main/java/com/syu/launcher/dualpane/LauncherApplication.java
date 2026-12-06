package com.syu.launcher.dualpane;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Diagnostics only: does not catch-and-continue or restart a failed process. */
public final class LauncherApplication extends Application {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean exporting=new AtomicBoolean(),crashing=new AtomicBoolean();
    private volatile String report="Stability report loading…",exportStatus="No stability report exported yet";
    private File journal;private String version;
    private long unexpectedExit;
    @Override public void onCreate(){
        super.onCreate();journal=new File(getFilesDir(),"last-java-crash.txt");
        UpdateJob.schedule(this);UpdateManager.get(this).check(false,null);
        try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){version="unknown";}
        Thread.UncaughtExceptionHandler androidHandler=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try{if(crashing.compareAndSet(false,true))CrashJournal.save(journal,"DualPane "+version+" · "+Build.MANUFACTURER+" "+Build.MODEL,thread,error);}catch(Throwable ignored){}
            finally{if(androidHandler!=null)androidHandler.uncaughtException(thread,error);else{android.os.Process.killProcess(android.os.Process.myPid());System.exit(10);}}
        });
        worker.execute(()->{
            collect();SharedPreferences prefs=getSharedPreferences("stability",0);
            if(journal.lastModified()>prefs.getLong("java_exported",0)||unexpectedExit>prefs.getLong("exit_exported",0)){
                try{exportStatus=save();prefs.edit().putLong("java_exported",journal.lastModified()).putLong("exit_exported",unexpectedExit).apply();}
                catch(Exception e){exportStatus="Auto-export failed: "+e.getMessage()+"; private crash evidence retained";}
            }else exportStatus=prefs.getString("last_export",exportStatus);
        });
    }
    String report(){return report+"\nExport: "+exportStatus;}
    void export(java.util.function.Consumer<String> callback){
        if(!exporting.compareAndSet(false,true)){callback.accept("Report export already running");return;}
        worker.execute(()->{collect();try{exportStatus=save();}catch(Exception e){exportStatus="Export failed: "+e.getMessage();}
            finally{exporting.set(false);}new Handler(Looper.getMainLooper()).post(()->callback.accept(exportStatus));});
    }
    private void collect(){
        try{collectDetails();}catch(Exception error){report="Stability collection failed: "+error+"\nCrash journal is retained in app storage.";}
    }
    private void collectDetails(){
        StringBuilder out=new StringBuilder("DualPane stability · version "+version+"\nGenerated epoch ms: "+System.currentTimeMillis()+"\nDevice: "+Build.MANUFACTURER+" "+Build.MODEL+" / Android "+Build.VERSION.RELEASE+"\nPID: "+android.os.Process.myPid()+"\n");
        Runtime runtime=Runtime.getRuntime();out.append("Java heap used/max MiB: ").append((runtime.totalMemory()-runtime.freeMemory())/1048576).append('/').append(runtime.maxMemory()/1048576).append('\n');
        ActivityManager manager=getSystemService(ActivityManager.class);ActivityManager.MemoryInfo memory=new ActivityManager.MemoryInfo();manager.getMemoryInfo(memory);
        out.append("System available/total MiB: ").append(memory.availMem/1048576).append('/').append(memory.totalMem/1048576).append(" lowMemory=").append(memory.lowMemory).append('\n');
        SharedPreferences panes=getSharedPreferences("panes",0);
        out.append("Windows enabled=").append(panes.getBoolean("enabled",false)).append(" compact=").append(panes.getBoolean("compact_dashboard",false)).append(" dashboard hidden=").append(panes.getBoolean("dashboard_hidden",false)).append('\n');
        out.append("\nAndroid process exits (not every exit means a crash):\n");
        try{
            List<ApplicationExitInfo> exits=manager.getHistoricalProcessExitReasons(null,0,8);
            if(exits.isEmpty())out.append("No process-exit history available.\n");
            for(ApplicationExitInfo exit:exits){
                int reason=exit.getReason();
                out.append(new Date(exit.getTimestamp())).append(" pid=").append(exit.getPid()).append(" process=").append(exit.getProcessName()).append(" reason=").append(reasonName(reason)).append(" (").append(reason).append(") status=").append(exit.getStatus()).append(" pssKiB=").append(exit.getPss()).append(" rssKiB=").append(exit.getRss()).append(" description=").append(exit.getDescription()).append('\n');
                if(reason==ApplicationExitInfo.REASON_CRASH||reason==ApplicationExitInfo.REASON_CRASH_NATIVE||reason==ApplicationExitInfo.REASON_ANR||reason==ApplicationExitInfo.REASON_LOW_MEMORY||reason==ApplicationExitInfo.REASON_SIGNALED||reason==ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE||reason==ApplicationExitInfo.REASON_DEPENDENCY_DIED)
                    unexpectedExit=Math.max(unexpectedExit,exit.getTimestamp());
            }
        }catch(Exception e){out.append("Exit history unavailable: ").append(e).append('\n');}
        out.append("\nLast recorded Java failure:\n");try{out.append(CrashJournal.read(journal));}catch(IOException e){out.append("Read failed: ").append(e);}
        report=out.toString();
    }
    private static String reasonName(int reason){
        switch(reason){case 0:return "unknown";case 1:return "self exit";case 2:return "signal";case 3:return "low memory";case 4:return "Java crash";case 5:return "native crash";case 6:return "ANR";case 7:return "initialization failure";case 8:return "permission change";case 9:return "excessive resource usage";case 10:return "user requested";case 11:return "user stopped";case 12:return "dependency died";case 13:return "other";case 14:return "freezer";case 15:return "package state changed";case 16:return "package updated";default:return "reason "+reason;}
    }
    private String save()throws IOException{
        ContentValues values=new ContentValues();String name="launcher-health-"+System.currentTimeMillis()+"-"+UUID.randomUUID().toString().substring(0,6)+".txt";
        values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);values.put(MediaStore.MediaColumns.MIME_TYPE,"text/plain");values.put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/DualPane/");values.put(MediaStore.MediaColumns.IS_PENDING,1);
        ContentResolver resolver=getContentResolver();Uri uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
        if(uri==null)throw new IOException("Downloads unavailable");
        try{try(OutputStream stream=resolver.openOutputStream(uri,"w")){if(stream==null)throw new IOException("No output stream");stream.write(report.getBytes(StandardCharsets.UTF_8));}
            values.clear();values.put(MediaStore.MediaColumns.IS_PENDING,0);if(resolver.update(uri,values,null,null)!=1)throw new IOException("Could not publish report");
            String path="/sdcard/Download/DualPane/"+name;getSharedPreferences("stability",0).edit().putString("last_export",path).apply();return path;
        }catch(Exception e){try{resolver.delete(uri,null,null);}catch(Exception ignored){}throw new IOException(e);}
    }
}
