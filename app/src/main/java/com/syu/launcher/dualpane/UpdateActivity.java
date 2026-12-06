package com.syu.launcher.dualpane;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

/** A visible, explicitly armed parked session; arming never survives pause/recreation. */
public final class UpdateActivity extends Activity implements UpdateManager.InstallerHost {
    private UpdateManager updates;private TextView status,details;private Button install;private CheckBox parked,autoInstall;
    private boolean resumed,attempted;
    private final Runnable listener=this::refresh;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);updates=UpdateManager.get(this);getWindow().setStatusBarColor(0xff000000);getWindow().setNavigationBarColor(0xff000000);
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(32,20,32,24);box.setBackgroundColor(0xff000000);
        TextView title=label("DualDash updates",26);box.addView(title);box.addView(label("Installed "+updates.version()+"  ·  Stable channel  ·  HTTPS + signature verification",14));
        status=label(updates.status,18);status.setPadding(0,18,0,12);box.addView(status);details=label("",14);box.addView(details);
        CheckBox download=new CheckBox(this);download.setText("Automatically check and download updates (uses available network, including mobile data)");download.setTextColor(0xffeeeeee);download.setChecked(updates.automatic());download.setOnCheckedChangeListener((v,on)->updates.automatic(on));box.addView(download);
        Button check=new Button(this);check.setText("Check for update now");check.setOnClickListener(v->{attempted=false;updates.check(true,null);});box.addView(check);
        parked=new CheckBox(this);parked.setText("I am safely parked. Updating restarts the launcher and may interrupt apps.");parked.setTextColor(0xffeeeeee);parked.setOnCheckedChangeListener((v,on)->{attempted=false;refresh();});box.addView(parked);
        autoInstall=new CheckBox(this);autoInstall.setText("Open Android installer when ready while this screen stays open");autoInstall.setTextColor(0xff8dd9bc);autoInstall.setOnCheckedChangeListener((v,on)->{attempted=false;refresh();});box.addView(autoInstall);
        install=new Button(this);install.setText("Download & install update");install.setOnClickListener(v->downloadAndInstall());box.addView(install);
        Button permission=new Button(this);permission.setText("Allow this app to install updates");permission.setOnClickListener(v->{try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}catch(Exception e){status.setText("Open Android Settings → Special app access → Install unknown apps → DualPane.");}});box.addView(permission);
        box.addView(label("This opens Android’s standard APK installer. Confirm or cancel there; Android may ask you to allow this source. Leaving this screen disarms automatic opening. The download stays available if you cancel. No vehicle data is uploaded.",13));
        Button back=new Button(this);back.setText("Back to launcher");back.setOnClickListener(v->finish());box.addView(back);
        ScrollView scroll=new ScrollView(this);scroll.addView(box);setContentView(scroll);
    }
    private TextView label(String text,int size){TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(0xffeeeeee);return t;}
    public boolean allowed(){return resumed&&!isFinishing()&&!isDestroyed()&&parked.isChecked();}
    private void downloadAndInstall(){
        if(!allowed()||updates.checking()||updates.installing())return;
        if(updates.ready!=null){begin();return;}
        // This explicit action arms only the current parked foreground session.
        // Completion is delivered through refresh; onPause disarms it.
        attempted=false;autoInstall.setChecked(true);updates.check(true,null);refresh();
    }
    private void begin(){if(!allowed())return;attempted=true;updates.install(this);}
    private void refresh(){
        if(status==null||install==null)return;status.setText(updates.status);
        details.setText(updates.ready==null?"":"Available "+updates.ready.optString("versionName")+"\n"+updates.ready.optString("releaseNotes",""));
        install.setText(updates.ready!=null?"Install downloaded update":"Download & install update");
        install.setEnabled(!updates.installing()&&!updates.checking()&&parked.isChecked());
        if(!attempted&&allowed()&&autoInstall.isChecked()&&updates.ready!=null&&!updates.checking()&&!updates.installing())begin();
    }
    public void openInstaller(Intent intent){startActivityForResult(intent,701);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==701)updates.installerReturned();}
    @Override protected void onResume(){super.onResume();resumed=true;updates.listen(listener);updates.check(false,null);}
    @Override protected void onPause(){resumed=false;updates.unlisten(listener);autoInstall.setChecked(false);parked.setChecked(false);super.onPause();}
}
