package com.syu.launcher.dualpane;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.*;
import android.widget.*;
import java.util.*;
import dev.vehicledashboard.VehicleBatteryStatus;

/** Equal zones keep the track centered regardless of side content. */
final class LauncherStatusBar extends LinearLayout {
    static int heightPx(Context c){return Math.round((Math.round(34*c.getResources().getDisplayMetrics().density)+10)*1.35f);}
    private final TextView weather,location,title,date;
    private final WeatherIcon weatherIcon;
    private final TextClock clock;
    private final ConnectionIcons icons;
    private final TextView batteryPercent;
    private final StatusBatteryIcon batteryIcon;
    private final VehicleBatteryStatus batterySource;
    private final VehicleBatteryStatus.Listener batteryListener=this::batteryChanged;
    private final StatusBarData data;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ConnectivityManager connectivity;
    private boolean registered,timeRegistered;
    private Network active;
    private NetworkCapabilities caps;
    private final ConnectivityManager.NetworkCallback callback=new ConnectivityManager.NetworkCallback(){
        public void onAvailable(Network n){active=n;caps=null;refresh();}
        public void onLost(Network n){if(n.equals(active)){active=null;caps=null;refresh();}}
        public void onCapabilitiesChanged(Network n,NetworkCapabilities c){if(n.equals(active)){caps=c;refresh();}}
    };
    private final BroadcastReceiver timeReceiver=new BroadcastReceiver(){public void onReceive(Context c,Intent i){refresh();}};
    LauncherStatusBar(Context c){
        super(c);setTag("launcher-status-bar");setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);setBackgroundColor(Color.BLACK);setPadding(dp(18),0,dp(18),0);
        LinearLayout left=zone(HORIZONTAL,Gravity.CENTER_VERTICAL);
        weatherIcon=new WeatherIcon(c);weatherIcon.setTag("status-weather-icon");left.addView(weatherIcon,new LayoutParams(dp(32),dp(32)));
        weather=text(21,0xfff5cf72,"status-weather");weather.setText("—");LayoutParams wp=new LayoutParams(-2,-2);wp.leftMargin=dp(8);left.addView(weather,wp);
        location=text(16,0xffb9c3ca,"status-location");location.setText("Enable location");LayoutParams lp=new LayoutParams(0,-2,1);lp.leftMargin=dp(14);left.addView(location,lp);
        LinearLayout center=zone(HORIZONTAL,Gravity.CENTER);
        title=text(20,Color.WHITE,"status-track");title.setGravity(Gravity.CENTER);title.setText("Currently playing");center.addView(title,new LayoutParams(-1,-2));
        LinearLayout right=zone(HORIZONTAL,Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        date=text(18,0xffb9c3ca,"status-date");date.setGravity(Gravity.RIGHT);right.addView(date,new LayoutParams(0,-2,1));
        clock=new TextClock(c);clock.setTag("status-time");clock.setTextColor(Color.WHITE);clock.setTextSize(22);clock.setSingleLine(true);LayoutParams cp=new LayoutParams(-2,-2);cp.leftMargin=dp(12);right.addView(clock,cp);
        icons=new ConnectionIcons(c);LayoutParams ip=new LayoutParams(dp(58),dp(30));ip.leftMargin=dp(12);right.addView(icons,ip);
        batteryIcon=new StatusBatteryIcon(c);LayoutParams bp=new LayoutParams(dp(32),dp(24));bp.leftMargin=dp(12);right.addView(batteryIcon,bp);
        batteryPercent=text(20,Color.WHITE,"status-battery-percent");batteryPercent.setText("—");LayoutParams btp=new LayoutParams(-2,-2);btp.leftMargin=dp(6);right.addView(batteryPercent,btp);
        batterySource=VehicleBatteryStatus.get(c);
        connectivity=c.getSystemService(ConnectivityManager.class);
        data=new StatusBarData(c,(w,l,t,a,code)->{
            int separator=w.indexOf(" · ");String temperature=code<0?"—":separator<0?w:w.substring(0,separator);
            weather.setText(temperature);weather.setContentDescription(w);weatherIcon.condition(code);
            location.setText(l);String track=a.isEmpty()?t:t+" · "+a;
            if(!track.contentEquals(title.getText()))title.setText(track);
            title.setContentDescription(track);
        });
        left.setOnClickListener(v->weatherSettings());center.setOnClickListener(v->mediaSettings());
        left.setContentDescription("Weather and location settings");center.setContentDescription("Currently playing track; tap for media access");refresh();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void batteryChanged(Integer percent,int direction){
        batteryPercent.setText(percent==null?"—":percent+"%");batteryIcon.update(percent,direction);
        String description=percent==null?"Hybrid battery unavailable":"Hybrid battery "+percent+" percent, "+(direction>0?"charging (inferred)":direction<0?"discharging (inferred)":"idle or flow unknown");
        batteryIcon.setContentDescription(description);batteryPercent.setContentDescription(description);
    }
    private LinearLayout zone(int orientation,int gravity){LinearLayout v=new LinearLayout(getContext());v.setOrientation(orientation);v.setGravity(gravity);v.setPadding(dp(4),0,dp(4),0);addView(v,new LayoutParams(0,-1,1));return v;}
    private TextView text(int size,int color,String tag){TextView t=new TextView(getContext());t.setTag(tag);t.setTextSize(size);t.setTextColor(color);t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.END);return t;}
    private void weatherSettings(){
        new AlertDialog.Builder(getContext()).setTitle("Weather & location")
            .setMessage("Enable weather while the launcher is visible. Your approximate coordinates are sent to Open-Meteo for weather and Android’s location-name provider for the city. No location history is stored.\n\nWeather data: Open-Meteo.com (CC BY 4.0). Internet and device location services are required.")
            .setPositiveButton("Enable",(d,w)->{data.enableWeather(true);if(getContext() instanceof Activity&&getContext().checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED)((Activity)getContext()).requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION},804);})
            .setNeutralButton("Turn off",(d,w)->data.enableWeather(false)).setNegativeButton("Cancel",null).show();
    }
    private void mediaSettings(){
        new AlertDialog.Builder(getContext()).setTitle("Currently playing")
            .setMessage("Allow DualPane notification access to read active media-session titles from YouTube, Spotify and other players. Android grants broad notification access; this feature only reads media-session metadata, does not store notifications and never starts or pauses playback.")
            .setPositiveButton("Open access settings",(d,w)->{try{getContext().startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}catch(Exception e){Toast.makeText(getContext(),"Notification access settings unavailable",Toast.LENGTH_LONG).show();}}).setNegativeButton("Cancel",null).show();
    }
    private void refresh(){Locale l=getResources().getConfiguration().getLocales().get(0);clock.setFormat12Hour(DateFormat.getBestDateTimePattern(l,"hm"));clock.setFormat24Hour(DateFormat.getBestDateTimePattern(l,"Hm"));date.setText(DateFormat.format(DateFormat.getBestDateTimePattern(l,"EEEMMMd"),new Date()));icons.update(caps);}
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();IntentFilter f=new IntentFilter(Intent.ACTION_TIME_TICK);f.addAction(Intent.ACTION_TIME_CHANGED);f.addAction(Intent.ACTION_TIMEZONE_CHANGED);f.addAction(Intent.ACTION_LOCALE_CHANGED);
        getContext().registerReceiver(timeReceiver,f,Context.RECEIVER_NOT_EXPORTED);timeRegistered=true;
        try{if(connectivity!=null){active=connectivity.getActiveNetwork();caps=active==null?null:connectivity.getNetworkCapabilities(active);connectivity.registerDefaultNetworkCallback(callback,handler);registered=true;}}catch(SecurityException ignored){}
        batterySource.add(batteryListener);data.start();data.visible(getWindowVisibility()==VISIBLE);refresh();
    }
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(data!=null)data.visible(visibility==VISIBLE);}
    @Override protected void onDetachedFromWindow(){batterySource.remove(batteryListener);data.stop();if(timeRegistered){getContext().unregisterReceiver(timeReceiver);timeRegistered=false;}if(registered){connectivity.unregisterNetworkCallback(callback);registered=false;}handler.removeCallbacksAndMessages(null);super.onDetachedFromWindow();}
    /** Transport + validated internet; cellular bars are a symbol, not invented RSSI. */
    private static final class ConnectionIcons extends View {
        private final Paint p=new Paint(3);private int transport;private boolean online;
        ConnectionIcons(Context c){super(c);}
        void update(NetworkCapabilities c){transport=c==null?0:c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?1:c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?2:c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?3:4;online=c!=null&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);setContentDescription((transport==0?"Offline":transport==1?"Wi-Fi":transport==2?"Mobile":transport==3?"Ethernet":"Network")+(online?", internet available":", no verified internet"));invalidate();}
        protected void onDraw(Canvas c){super.onDraw(c);c.save();c.scale(getWidth()/58f,getHeight()/30f);p.setStrokeWidth(2);p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);p.setColor(transport==0?0xff626b72:0xffb9c3ca);
            if(transport==1){c.drawArc(2,3,26,27,225,90,false,p);c.drawArc(7,10,21,24,225,90,false,p);c.drawCircle(14,22,1,p);}
            else if(transport==2){for(int i=0;i<4;i++)c.drawLine(5+i*5,23,5+i*5,20-i*5,p);}
            else{c.drawRoundRect(4,7,24,21,2,2,p);c.drawLine(14,21,14,25,p);c.drawLine(9,25,19,25,p);if(transport==0)c.drawLine(3,4,25,26,p);}
            p.setColor(online?0xff7fe295:0xff626b72);c.drawCircle(44,15,9,p);c.drawOval(40,6,48,24,p);c.drawLine(35,15,53,15,p);if(!online)c.drawLine(36,7,52,23,p);c.restore();
        }
    }
}
