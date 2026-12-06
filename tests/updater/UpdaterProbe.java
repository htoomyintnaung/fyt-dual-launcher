package com.syu.launcher.dualpane;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.lang.reflect.*;
import java.security.MessageDigest;

public final class UpdaterProbe extends Instrumentation {
    private StringBuilder report=new StringBuilder();
    private boolean installMode;
    private boolean previewMode;
    private boolean intentMode;
    private void pass(String s){report.append("PASS ").append(s).append('\n');}
    @Override public void onCreate(Bundle args){super.onCreate(args);installMode="install".equals(args.getString("mode"));previewMode="preview".equals(args.getString("mode"));intentMode="intent".equals(args.getString("mode"));start();}
    @Override public void onStart(){
        try{
            Context context=getTargetContext();
            Activity launcher=startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if(previewMode){UpdateActivity preview=(UpdateActivity)startActivitySync(new Intent(context,UpdateActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(1500);Bundle r=new Bundle();r.putString("stream","Update preview ready\n");sendStatus(1,r);Thread.sleep(30000);finish(Activity.RESULT_OK,r);return;}
            Thread.sleep(1200);UpdateManager manager=UpdateManager.get(context);
            manager.check(true,null);long end=SystemClock.elapsedRealtime()+60000;
            while(manager.checking()&&SystemClock.elapsedRealtime()<end)Thread.sleep(100);
            if(manager.ready==null){Thread.sleep(1000);manager.check(true,null);while(manager.checking()&&SystemClock.elapsedRealtime()<end)Thread.sleep(100);}
            if(manager.ready==null)throw new AssertionError(manager.status);
            pass("HTTPS release download and full APK validation: "+manager.ready.optString("versionName"));
            Method verify=UpdateManager.class.getDeclaredMethod("verify",JSONObject.class);verify.setAccessible(true);verify.invoke(manager,manager.ready);
            pass("Matching package/version/signature/checksum accepted");
            Method signers=UpdateManager.class.getDeclaredMethod("signers",PackageInfo.class);signers.setAccessible(true);
            PackageInfo modern=context.getPackageManager().getPackageInfo(context.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
            PackageInfo legacy=context.getPackageManager().getPackageInfo(context.getPackageName(),PackageManager.GET_SIGNATURES);
            legacy.signingInfo=null;
            if(!signers.invoke(null,modern).equals(signers.invoke(null,legacy)))throw new AssertionError("Legacy signer differs");
            if(!((java.util.Set<?>)signers.invoke(null,new PackageInfo())).isEmpty())throw new AssertionError("Missing certificate accepted");
            Method packageSigners=UpdateManager.class.getDeclaredMethod("packageSigners",PackageInfo.class,File.class);packageSigners.setAccessible(true);
            if(!signers.invoke(null,modern).equals(packageSigners.invoke(manager,new PackageInfo(),null)))throw new AssertionError("Installed legacy requery failed");
            File pending=new File(context.getFilesDir(),"updates/pending.apk");
            if(!signers.invoke(null,modern).equals(packageSigners.invoke(manager,new PackageInfo(),pending)))throw new AssertionError("Archive legacy requery failed");
            File empty=new File(context.getCacheDir(),"unsigned.apk");new FileOutputStream(empty).close();
            rejected(packageSigners,manager,new Object[]{new PackageInfo(),empty},"certificate unavailable");empty.delete();
            pass("Absent SigningInfo: legacy certificates match; installed/archive retry paths work; missing certificates fail closed");
            JSONObject corrupt=new JSONObject(manager.ready.toString());corrupt.put("sha256",new String(new char[64]).replace('\0','0'));
            rejected(verify,manager,new Object[]{corrupt},"checksum");
            JSONObject version=new JSONObject(manager.ready.toString());version.put("versionCode",999);
            rejected(verify,manager,new Object[]{version},"metadata");
            File wrong=new File(context.getCacheDir(),"wrong-signer.apk");
            try(InputStream in=getContext().getAssets().open("wrong-signer.apk");OutputStream out=new FileOutputStream(wrong)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
            MessageDigest hash=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(wrong)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)hash.update(b,0,n);}
            StringBuilder hex=new StringBuilder();for(byte b:hash.digest())hex.append(String.format("%02x",b&255));
            JSONObject wrongMeta=new JSONObject(manager.ready.toString());wrongMeta.put("sha256",hex.toString());wrongMeta.put("size",wrong.length());
            PackageInfo wrongInfo=context.getPackageManager().getPackageArchiveInfo(wrong.getPath(),0);
            wrongMeta.put("versionCode",wrongInfo.getLongVersionCode());wrongMeta.put("versionName",wrongInfo.versionName);
            Method verifyFile=UpdateManager.class.getDeclaredMethod("verifyFile",JSONObject.class,File.class,PackageInfo.class);verifyFile.setAccessible(true);
            rejected(verifyFile,manager,new Object[]{wrongMeta,wrong,context.getPackageManager().getPackageInfo(context.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES)},"signed");wrong.delete();
            pass("Different signing key rejected even with valid checksum and matching package/version");
            Intent installer=UpdateManager.installerIntent();
            if(!Intent.ACTION_VIEW.equals(installer.getAction())||!UpdateApkProvider.URI.equals(installer.getData())||!UpdateApkProvider.MIME.equals(installer.getType())||installer.getFlags()!=Intent.FLAG_GRANT_READ_URI_PERMISSION||!UpdateApkProvider.URI.equals(installer.getClipData().getItemAt(0).getUri()))throw new AssertionError("Incorrect installer intent");
            ProviderInfo provider=context.getPackageManager().getProviderInfo(new ComponentName(context,UpdateApkProvider.class),0);
            if(provider.exported||!provider.grantUriPermissions)throw new AssertionError("Unsafe provider export");
            try(InputStream in=context.getContentResolver().openInputStream(installer.getData())){if(in.read()!=80||in.read()!=75)throw new AssertionError("Not an APK ZIP");}
            try{context.getContentResolver().openFileDescriptor(installer.getData(),"rw");throw new AssertionError("Writable APK provider");}catch(FileNotFoundException expected){}
            try{context.getContentResolver().openInputStream(android.net.Uri.parse("content://com.syu.launcher.dualpane.update-apk/../other.apk"));throw new AssertionError("Path traversal allowed");}catch(FileNotFoundException expected){}
            pass("ACTION_VIEW APK intent has read-only content URI grant; provider is private, read-only and exact-path scoped");
            UpdateActivity ui=(UpdateActivity)startActivitySync(new Intent(context,UpdateActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Field parked=UpdateActivity.class.getDeclaredField("parked");parked.setAccessible(true);Field auto=UpdateActivity.class.getDeclaredField("autoInstall");auto.setAccessible(true);
            runOnMainSync(()->((CheckBox)parkedGet(parked,ui)).setChecked(true));
            if(intentMode){
                Field installButton=UpdateActivity.class.getDeclaredField("install");installButton.setAccessible(true);
                // Exercise the explicit action from an empty cache, not just a
                // pre-downloaded APK. It must download, verify and open the UI.
                pending.delete();manager.prefs.edit().remove("ready").commit();manager.ready=null;
                runOnMainSync(()->{
                    ((CheckBox)parkedGet(parked,ui)).setChecked(false);
                    ((CheckBox)parkedGet(parked,ui)).setChecked(true);
                    Button button=(Button)parkedGet(installButton,ui);
                    if(!button.isEnabled()||!"Download & install update".contentEquals(button.getText()))throw new AssertionError("Download action unavailable without cached APK");
                    button.performClick();
                });
                long deadline=SystemClock.elapsedRealtime()+60000;String foreground="";
                while(SystemClock.elapsedRealtime()<deadline){
                    Thread.sleep(200);android.view.accessibility.AccessibilityNodeInfo node=getUiAutomation().getRootInActiveWindow();
                    if(node!=null){foreground=String.valueOf(node.getPackageName());node.recycle();if(foreground.contains("packageinstaller"))break;}
                }
                if(!foreground.contains("packageinstaller"))throw new AssertionError("Installer not foreground: "+foreground+" / "+manager.status);
                pass("Download & install button: empty cache -> HTTPS download -> verification -> real Android installer via intent: "+foreground);
                getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
                Thread.sleep(1500);waitForIdleSync();
                if(manager.ready==null||manager.installing()||manager.prefs.contains("session")||((CheckBox)parked.get(ui)).isChecked())throw new AssertionError("Cancel did not retain retryable download and disarm");
                pass("Cancel retains download, disarms parked state and leaves no app-created install session");
            }
            if(installMode){
                runOnMainSync(()->((CheckBox)parkedGet(auto,ui)).setChecked(true));
                Bundle stage=new Bundle();stage.putString("stream",report+"Installer opening armed; confirm installation in Android UI.\n");sendStatus(1,stage);
                long deadline=SystemClock.elapsedRealtime()+120000;
                while(SystemClock.elapsedRealtime()<deadline)Thread.sleep(200);
                throw new AssertionError("Installation did not replace process: "+manager.status);
            }
            // Leaving a parked session must disarm it, without starting an install.
            runOnMainSync(()->ui.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)));
            Thread.sleep(1000);
            if(((CheckBox)parked.get(ui)).isChecked()||((CheckBox)auto.get(ui)).isChecked()||manager.installing())throw new AssertionError("Parked session did not disarm");
            pass("Leaving Updates disarms parked + auto-install state; no background installation");
            Bundle result=new Bundle();result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);
        }catch(Throwable e){Bundle result=new Bundle();result.putString("stream",report+"FAIL "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}
    }
    private static Object parkedGet(Field f,Object instance){try{return f.get(instance);}catch(Exception e){throw new RuntimeException(e);}}
    private void rejected(Method method,Object owner,Object[] args,String word)throws Exception{
        try{method.invoke(owner,args);throw new AssertionError("Invalid update accepted");}catch(InvocationTargetException e){if(e.getCause().getMessage()==null||!e.getCause().getMessage().contains(word))throw e;pass("Rejected "+word+" mismatch");}
    }
}
