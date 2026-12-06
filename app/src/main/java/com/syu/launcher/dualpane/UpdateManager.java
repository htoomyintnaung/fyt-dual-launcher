package com.syu.launcher.dualpane;

import android.content.*;
import android.content.pm.*;
import android.os.*;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** A single, bounded download worker. Never installs from a background check. */
final class UpdateManager {
    private static UpdateManager singleton;
    static synchronized UpdateManager get(Context c){if(singleton==null)singleton=new UpdateManager(c.getApplicationContext());return singleton;}
    final Context context;
    final SharedPreferences prefs;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean checking=new AtomicBoolean(),preparing=new AtomicBoolean();
    private final Set<Runnable> listeners=new HashSet<>(); // main thread only
    private final File folder,apk;
    volatile JSONObject ready;
    volatile String status="Updates are checked automatically every 12 hours while online.";
    private UpdateManager(Context c){
        context=c;prefs=c.getSharedPreferences("updates",0);folder=new File(c.getFilesDir(),"updates");folder.mkdirs();apk=new File(folder,"pending.apk");
        status=prefs.getString("status",status);
        // Retire only our recorded session from older builds; new installs use an intent.
        int oldSession=prefs.getInt("session",-1);
        if(oldSession>=0)worker.execute(()->{try{c.getPackageManager().getPackageInstaller().abandonSession(oldSession);}catch(Exception ignored){}});
        prefs.edit().remove("session").remove("token").apply();
        worker.execute(()->{if(apk.isFile())try{JSONObject cached=new JSONObject(prefs.getString("ready","{}"));verify(cached);ready=cached;state("Version "+cached.optString("versionName")+" downloaded and verified. Open Updates while parked to install.");}catch(Exception e){apk.delete();prefs.edit().remove("ready").apply();}});
    }
    void listen(Runnable r){listeners.add(r);r.run();}
    void unlisten(Runnable r){listeners.remove(r);}
    private void state(String value){status=value;prefs.edit().putString("status",value).apply();main.post(()->{for(Runnable r:new ArrayList<>(listeners))r.run();});}
    String version(){try{return context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName;}catch(Exception e){return "unknown";}}
    private static final int SIGNER_FLAGS=PackageManager.GET_SIGNING_CERTIFICATES|PackageManager.GET_SIGNATURES;
    private PackageInfo installed()throws Exception{return context.getPackageManager().getPackageInfo(context.getPackageName(),SIGNER_FLAGS);}
    boolean automatic(){return prefs.getBoolean("automatic",true);}
    boolean installing(){return preparing.get();}
    boolean checking(){return checking.get();}
    void automatic(boolean enabled){prefs.edit().putBoolean("automatic",enabled).apply();UpdateJob.schedule(context);if(enabled)check(false,null);}
    void check(boolean force,Runnable done){
        if((!force&&(!automatic()||System.currentTimeMillis()-prefs.getLong("checked",0)<6*60*60*1000L))||installing()||!checking.compareAndSet(false,true)){if(done!=null)main.post(done);return;}
        worker.execute(()->{
            try{
                // A verified cached package remains installable if the connection is offline.
                if(ready==null&&apk.isFile())try{JSONObject cached=new JSONObject(prefs.getString("ready","{}"));verify(cached);ready=cached;}catch(Exception ignored){apk.delete();prefs.edit().remove("ready").apply();}
                state("Checking dualdash.technomation.asia…");
                byte[] bytes=fetch(UpdatePolicy.FEED,65536,null);
                JSONObject release=new JSONObject(new String(bytes,java.nio.charset.StandardCharsets.UTF_8));
                if(release.getInt("schemaVersion")!=1||!UpdatePolicy.PACKAGE.equals(release.getString("packageName")))throw new IOException("Unsupported release feed");
                PackageInfo current=installed();
                if(release.getLong("versionCode")<=current.getLongVersionCode()){
                    ready=null;apk.delete();prefs.edit().remove("ready").putLong("checked",System.currentTimeMillis()).apply();state("Up to date · "+version());return;
                }
                validate(release,current);
                if(ready==null||ready.getLong("versionCode")!=release.getLong("versionCode")||!ready.getString("sha256").equals(release.getString("sha256"))){
                    ready=null;File part=new File(folder,"download.apk");
                    state("Downloading "+release.getString("versionName")+"…");
                    try{fetch(release.getString("apkUrl"),release.getLong("size"),part);verifyFile(release,part,current);android.system.Os.rename(part.getAbsolutePath(),apk.getAbsolutePath());}
                    finally{part.delete();}
                }else verify(release);
                ready=release;prefs.edit().putString("ready",release.toString()).putLong("checked",System.currentTimeMillis()).apply();
                state("Version "+release.getString("versionName")+" downloaded and verified. Open Updates while parked to install.");
            }catch(Exception error){state((ready!=null?"Downloaded update is ready. ":"")+"Update check failed: "+safe(error));}
            finally{checking.set(false);main.post(()->{for(Runnable r:new ArrayList<>(listeners))r.run();if(done!=null)done.run();});}
        });
    }
    private byte[] fetch(String address,long maximum,File destination)throws Exception{
        URL url=new URL(address);if(!"https".equals(url.getProtocol())||!UpdatePolicy.HOST.equals(url.getHost()))throw new IOException("HTTPS host rejected");
        HttpURLConnection connection=(HttpURLConnection)url.openConnection();connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(10000);connection.setReadTimeout(15000);connection.setRequestProperty("Accept-Encoding","identity");connection.setRequestProperty("Cache-Control","no-cache");
        long deadline=SystemClock.elapsedRealtime()+120000;
        try{
            if(connection.getResponseCode()!=200)throw new IOException("HTTP "+connection.getResponseCode());
            if(connection.getContentLengthLong()>maximum)throw new IOException("Response exceeds size limit");
            ByteArrayOutputStream memory=destination==null?new ByteArrayOutputStream():null;
            try(InputStream in=connection.getInputStream();OutputStream out=destination==null?memory:new FileOutputStream(destination)){
                byte[] buffer=new byte[32768];long count=0;int n;
                while((n=in.read(buffer))!=-1){if(SystemClock.elapsedRealtime()>deadline)throw new IOException("Download timed out");count+=n;if(count>maximum)throw new IOException("Response exceeds size limit");out.write(buffer,0,n);}
                if(out instanceof FileOutputStream)((FileOutputStream)out).getFD().sync();
                if(destination!=null&&count!=maximum)throw new IOException("Incomplete APK download");
            }
            return memory==null?null:memory.toByteArray();
        }finally{connection.disconnect();}
    }
    private void validate(JSONObject r,PackageInfo current)throws Exception{
        if(r.getInt("schemaVersion")!=1)throw new IOException("Unknown release schema");
        UpdatePolicy.validate(r.getString("packageName"),r.getLong("versionCode"),r.getString("versionName"),r.getString("apkUrl"),r.getString("sha256"),r.getLong("size"),r.getInt("minSdk"),current.getLongVersionCode(),Build.VERSION.SDK_INT);
    }
    private void verify(JSONObject r)throws Exception{PackageInfo current=installed();validate(r,current);verifyFile(r,apk,current);}
    private void verifyFile(JSONObject r,File file,PackageInfo current)throws Exception{
        if(file.length()!=r.getLong("size")||!sha(file).equals(r.getString("sha256")))throw new IOException("APK checksum mismatch");
        PackageInfo archive=context.getPackageManager().getPackageArchiveInfo(file.getPath(),SIGNER_FLAGS);
        if(archive==null||!context.getPackageName().equals(archive.packageName)||archive.getLongVersionCode()!=r.getLong("versionCode")||!r.getString("versionName").equals(archive.versionName)||archive.applicationInfo==null||archive.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT)throw new IOException("APK metadata mismatch");
        if(!packageSigners(current,null).equals(packageSigners(archive,file)))throw new IOException("APK is not signed by the installed app's key");
    }
    private Set<String> packageSigners(PackageInfo info,File archive)throws Exception{
        Set<String> result=signers(info);
        if(!result.isEmpty())return result;
        // Some vendor PackageManagers omit SigningInfo. Request the legacy API
        // separately as well, rather than assuming combined flags are supported.
        PackageManager pm=context.getPackageManager();
        PackageInfo legacy=archive==null?pm.getPackageInfo(context.getPackageName(),PackageManager.GET_SIGNATURES):pm.getPackageArchiveInfo(archive.getPath(),PackageManager.GET_SIGNATURES);
        result=signers(legacy);
        if(!result.isEmpty())return result;
        if(archive==null){
            // Read the installed base APK if the vendor's installed-package query
            // stripped its certificate fields. Still require actual signer bytes.
            String source=context.getApplicationInfo().sourceDir;
            result=signers(pm.getPackageArchiveInfo(source,SIGNER_FLAGS));
            if(result.isEmpty())result=signers(pm.getPackageArchiveInfo(source,PackageManager.GET_SIGNATURES));
            if(!result.isEmpty())return result;
        }
        throw new IOException((archive==null?"Installed app":"Downloaded APK")+" certificate unavailable from Android (modern and legacy APIs). Install the official APK manually; signature validation was not bypassed.");
    }
    private static Set<String> signers(PackageInfo info)throws Exception{
        Set<String> result=new HashSet<>();if(info==null)return result;
        Signature[] certificates=info.signingInfo==null?null:info.signingInfo.getApkContentsSigners();
        if(certificates==null||certificates.length==0)certificates=info.signatures;
        if(certificates!=null)for(Signature s:certificates){
            if(s==null||s.toByteArray().length==0)throw new IOException("Invalid APK signer certificate");
            result.add(hex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray())));
        }
        return result;
    }
    private static String sha(File file)throws Exception{MessageDigest md=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}return hex(md.digest());}
    private static String hex(byte[] bytes){StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return s.toString();}
    private static String safe(Exception e){String s=e.getMessage();return s==null?e.getClass().getSimpleName():s;}
    interface InstallerHost {
        boolean allowed();
        void openInstaller(Intent intent);
    }
    void install(InstallerHost ui){
        if(ready==null||checking.get()||installing()||!ui.allowed()||!preparing.compareAndSet(false,true))return;
        final JSONObject release=ready;state("Rechecking package before installation…");
        worker.execute(()->{
            try{verify(release);main.post(()->{
                try{
                    if(!ui.allowed()){state("Installation disarmed; downloaded update retained.");return;}
                    ui.openInstaller(installerIntent());
                    state("Android installer opened. Confirm installation there. The download is retained if you cancel.");
                }catch(Exception e){state("Could not open Android installer: "+safe(e));}
                finally{preparing.set(false);}
            });}catch(Exception e){preparing.set(false);state("Installation rejected: "+safe(e));}
        });
    }
    static Intent installerIntent(){
        Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(UpdateApkProvider.URI,UpdateApkProvider.MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra(Intent.EXTRA_RETURN_RESULT,true);
        intent.setClipData(ClipData.newRawUri("DualPane update",UpdateApkProvider.URI));
        return intent;
    }
    void installerReturned(){
        state("Returned from Android installer. If you canceled, the verified download is still available to retry.");
    }
    void replaced(){ready=null;apk.delete();prefs.edit().remove("session").remove("token").remove("ready").remove("checked").apply();state("Updated successfully · "+version());UpdateJob.schedule(context);}
}
